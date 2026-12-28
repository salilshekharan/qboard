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
import android.content.SharedPreferences;
import android.preference.PreferenceManager;
import android.text.TextUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What the emoji panel remembers, on this device only: how often and how
 * recently each emoji was used, favourites, and the skin tone last chosen
 * for an emoji.
 */
public final class EmojiStore {
    private static final String PREF_USAGE = "emoji_usage";
    private static final String PREF_FAVOURITES = "emoji_favourites";
    private static final String PREF_TONES = "emoji_tones";
    /** The Q Bar's earlier emoji strip kept its recent list here. */
    private static final String PREF_OLD_RECENT = "qbar_recent_emoji";
    private static final int MAX_TRACKED = 120;
    /** A use counts half as much after this long. */
    private static final double HALF_LIFE_MS = 10 * 24 * 3600 * 1000.0;

    private static final class Use {
        float count;
        long last;
    }

    private final SharedPreferences mPrefs;
    private final HashMap<String, Use> mUsage = new HashMap<String, Use>();
    private final ArrayList<String> mFavourites = new ArrayList<String>();
    private final HashMap<String, String> mTones = new HashMap<String, String>();

    public EmojiStore(Context context) {
        mPrefs = PreferenceManager.getDefaultSharedPreferences(context);
        for (String line : mPrefs.getString(PREF_USAGE, "").split("\n")) {
            String[] f = line.split("\t");
            if (f.length != 3) continue;
            try {
                Use u = new Use();
                u.count = Float.parseFloat(f[1]);
                u.last = Long.parseLong(f[2]);
                mUsage.put(f[0], u);
            } catch (NumberFormatException ignored) { }
        }
        if (mUsage.isEmpty() && mPrefs.contains(PREF_OLD_RECENT)) {
            long t = System.currentTimeMillis();
            for (String e : mPrefs.getString(PREF_OLD_RECENT, "").split("\n")) {
                if (e.length() == 0) continue;
                Use u = new Use();
                u.count = 1;
                u.last = t--;
                mUsage.put(e, u);
            }
        }
        for (String e : mPrefs.getString(PREF_FAVOURITES, "").split("\n")) {
            if (e.length() > 0) mFavourites.add(e);
        }
        for (String line : mPrefs.getString(PREF_TONES, "").split("\n")) {
            String[] f = line.split("\t");
            if (f.length == 2) mTones.put(f[0], f[1]);
        }
    }

    public void recordUse(String emoji) {
        final long now = System.currentTimeMillis();
        Use u = mUsage.get(emoji);
        if (u == null) {
            u = new Use();
            mUsage.put(emoji, u);
        }
        u.count = (float) (u.count * decay(now - u.last) + 1);
        u.last = now;
        if (mUsage.size() > MAX_TRACKED) {
            List<String> ranked = ranked(now);
            for (int i = MAX_TRACKED; i < ranked.size(); i++) mUsage.remove(ranked.get(i));
        }
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Use> e : mUsage.entrySet()) {
            sb.append(e.getKey()).append('\t').append(e.getValue().count).append('\t')
                    .append(e.getValue().last).append('\n');
        }
        mPrefs.edit().putString(PREF_USAGE, sb.toString()).apply();
    }

    /** Used emoji, the most used and most recent first. */
    public List<String> frequent(int limit) {
        List<String> all = ranked(System.currentTimeMillis());
        return all.size() > limit ? new ArrayList<String>(all.subList(0, limit)) : all;
    }

    private List<String> ranked(final long now) {
        ArrayList<String> out = new ArrayList<String>(mUsage.keySet());
        Collections.sort(out, new Comparator<String>() {
            public int compare(String a, String b) {
                int c = Double.compare(score(mUsage.get(b), now), score(mUsage.get(a), now));
                return c != 0 ? c : a.compareTo(b);
            }
        });
        return out;
    }

    private static double decay(long age) {
        return Math.pow(0.5, Math.max(0, age) / HALF_LIFE_MS);
    }

    /** Use count faded by age, so last week's favourite gives way to today's. */
    private static double score(Use u, long now) {
        return u.count * decay(now - u.last);
    }

    public List<String> favourites() {
        return new ArrayList<String>(mFavourites);
    }

    public boolean isFavourite(String emoji) {
        return mFavourites.contains(emoji);
    }

    /** Returns true if the emoji is a favourite after the call. */
    public boolean toggleFavourite(String emoji) {
        boolean added = !mFavourites.remove(emoji);
        if (added) mFavourites.add(0, emoji);
        mPrefs.edit().putString(PREF_FAVOURITES, TextUtils.join("\n", mFavourites)).apply();
        return added;
    }

    /** The form of this emoji to show: the skin tone chosen last time, else itself. */
    public String preferred(EmojiData.Emoji e) {
        String t = e.tones == null ? null : mTones.get(e.text);
        return t != null ? t : e.text;
    }

    public void setPreferred(EmojiData.Emoji e, String variant) {
        if (variant.equals(e.text)) mTones.remove(e.text); else mTones.put(e.text, variant);
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> t : mTones.entrySet()) {
            sb.append(t.getKey()).append('\t').append(t.getValue()).append('\n');
        }
        mPrefs.edit().putString(PREF_TONES, sb.toString()).apply();
    }
}
