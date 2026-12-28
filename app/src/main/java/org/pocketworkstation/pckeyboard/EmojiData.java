/*
 * Copyright (C) 2026 Qboard contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not
 * use this file except in compliance with the License. You may obtain a copy of
 * the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the
 * License for the specific language governing permissions and limitations under
 * the License.
 */

package org.pocketworkstation.pckeyboard;

import android.content.Context;
import android.graphics.Paint;
import android.os.Build;
import android.util.Log;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

/**
 * The emoji the panel can show, read from assets/emoji.txt (built by
 * tools/emoji/build_emoji.py) and limited to what this device can draw.
 */
public final class EmojiData {
    private static final String TAG = "Qboard/Emoji";
    private static final String ASSET = "emoji.txt";
    /** Without Paint.hasGlyph (before Android 6) only emoji this old are offered. */
    private static final float MAX_VERSION_WITHOUT_GLYPH_CHECK = 1.0f;

    public static final class Emoji {
        public final String text;
        public final String name;
        /** Lower-case name and keywords, for search. */
        final String search;
        /** Five skin-tone variants, light to dark, or null. */
        public final String[] tones;

        Emoji(String text, String name, String keywords, String[] tones) {
            this.text = text;
            this.name = name;
            this.search = (name + " " + keywords).toLowerCase(Locale.ROOT);
            this.tones = tones;
        }
    }

    public static final class Category {
        public final String name;
        public final List<Emoji> emoji = new ArrayList<Emoji>();

        Category(String name) {
            this.name = name;
        }
    }

    private static EmojiData sInstance;

    public final List<Category> categories = new ArrayList<Category>();
    private final HashMap<String, Emoji> mByText = new HashMap<String, Emoji>();

    /** Loads on first use (about 2,000 lines); later calls return the same data. */
    public static synchronized EmojiData get(Context context) {
        if (sInstance == null) sInstance = new EmojiData(context.getApplicationContext());
        return sInstance;
    }

    /** Reads the list on a background thread so the panel opens at once. */
    public static void preload(final Context context) {
        new Thread("emoji-load") {
            @Override
            public void run() {
                get(context);
            }
        }.start();
    }

    private EmojiData(Context context) {
        final boolean canCheck = Build.VERSION.SDK_INT >= 23;
        final Paint paint = new Paint();
        BufferedReader in = null;
        try {
            in = new BufferedReader(new InputStreamReader(context.getAssets().open(ASSET), "UTF-8"));
            Category cat = null;
            String line;
            while ((line = in.readLine()) != null) {
                if (line.length() == 0) continue;
                if (line.charAt(0) == '=') {
                    cat = new Category(line.substring(1));
                    categories.add(cat);
                    continue;
                }
                String[] f = line.split("\t", -1);
                if (cat == null || f.length < 4) continue;
                if (canCheck ? !paint.hasGlyph(f[0])
                        : Float.parseFloat(f[3]) > MAX_VERSION_WITHOUT_GLYPH_CHECK) {
                    continue;
                }
                String[] tones = null;
                if (f.length > 4 && f[4].length() > 0) {
                    tones = f[4].split(" ");
                    if (tones.length != 5 || (canCheck && !paint.hasGlyph(tones[0]))) tones = null;
                }
                Emoji e = new Emoji(f[0], f[1], f[2], tones);
                cat.emoji.add(e);
                mByText.put(e.text, e);
                if (tones != null) for (String t : tones) mByText.put(t, e);
            }
        } catch (IOException e) {
            Log.w(TAG, "Can't read " + ASSET, e);
        } catch (NumberFormatException e) {
            Log.w(TAG, "Bad line in " + ASSET, e);
        } finally {
            if (in != null) try { in.close(); } catch (IOException ignored) { }
        }
        for (int i = categories.size() - 1; i >= 0; i--) {
            if (categories.get(i).emoji.isEmpty()) categories.remove(i);
        }
    }

    /** The entry for an emoji or one of its skin-tone variants, or null. */
    public Emoji find(String text) {
        return mByText.get(text);
    }

    /**
     * Emoji whose name or keywords contain a word starting with every word of
     * the query. Best matches first: the name starts with the query, then a
     * word of the name does, then a keyword does.
     */
    public List<Emoji> search(String query, int limit) {
        final ArrayList<Emoji> out = new ArrayList<Emoji>();
        final String[] words = query.toLowerCase(Locale.ROOT).trim().split("\\s+");
        if (words.length == 0 || words[0].length() == 0) return out;
        final HashMap<Emoji, Integer> rank = new HashMap<Emoji, Integer>();
        for (Category c : categories) {
            for (Emoji e : c.emoji) {
                int worst = 0;
                for (String w : words) {
                    int r = matchRank(e, w);
                    if (r < 0) { worst = -1; break; }
                    worst = Math.max(worst, r);
                }
                if (worst >= 0) {
                    rank.put(e, worst);
                    out.add(e);
                }
            }
        }
        // The sort is stable, so equal ranks keep the standard emoji order.
        Collections.sort(out, new Comparator<Emoji>() {
            public int compare(Emoji a, Emoji b) {
                return rank.get(a) - rank.get(b);
            }
        });
        return out.size() > limit ? new ArrayList<Emoji>(out.subList(0, limit)) : out;
    }

    /** 0 name starts with it, 1 a name word does, 2 a keyword does, -1 no match. */
    private static int matchRank(Emoji e, String w) {
        final String s = e.search;
        final int nameLen = e.name.length();
        int best = -1;
        int i = s.indexOf(w);
        while (i >= 0) {
            if (i == 0) return 0;
            char before = s.charAt(i - 1);
            if (before == ' ' || before == '-' || before == ':' || before == '“' || before == '(') {
                int r = i < nameLen ? 1 : 2;
                if (best < 0 || r < best) best = r;
                if (best == 1) break;
            }
            i = s.indexOf(w, i + 1);
        }
        return best;
    }
}
