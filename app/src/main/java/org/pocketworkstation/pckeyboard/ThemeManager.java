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
import android.net.Uri;
import android.preference.PreferenceManager;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Finds, loads, imports and selects Qboard themes.
 *
 * Sources: the built-in Qboard Light/Dark, community themes bundled from the
 * repository's themes/ folder (assets/themes/*.json), and themes the user
 * imported from a file (stored in the app's private files/themes/ folder).
 */
public class ThemeManager {
    private static final String TAG = "Qboard/Themes";
    public static final String PREF_CUSTOM_THEME = "custom_theme_id";
    /** Layout id of the theme-engine ("custom") keyboard theme. */
    public static final int CUSTOM_LAYOUT_ID = 10;

    private static final String ASSET_DIR = "themes";
    private static final String FILE_DIR = "themes";

    public static List<QTheme> listAll(Context ctx) {
        ArrayList<QTheme> out = new ArrayList<QTheme>();
        out.add(QTheme.builtinLight());
        out.add(QTheme.builtinDark());
        out.addAll(listBundled(ctx));
        out.addAll(listImported(ctx));
        return out;
    }

    public static List<QTheme> listBundled(Context ctx) {
        ArrayList<QTheme> out = new ArrayList<QTheme>();
        try {
            String[] names = ctx.getAssets().list(ASSET_DIR);
            if (names == null) return out;
            Arrays.sort(names);
            for (String n : names) {
                if (!n.endsWith(".json")) continue;
                QTheme t = load(ctx, "asset:" + n);
                if (t != null) out.add(t);
            }
        } catch (IOException e) {
            Log.w(TAG, "Can't list bundled themes", e);
        }
        return out;
    }

    public static List<QTheme> listImported(Context ctx) {
        ArrayList<QTheme> out = new ArrayList<QTheme>();
        File[] files = importDir(ctx).listFiles();
        if (files == null) return out;
        Arrays.sort(files);
        for (File f : files) {
            if (!f.getName().endsWith(".json")) continue;
            QTheme t = load(ctx, "file:" + f.getName());
            if (t != null) out.add(t);
        }
        return out;
    }

    /** Load a theme by id, or null if it is missing or invalid. */
    public static QTheme load(Context ctx, String id) {
        if (id == null) return null;
        if (id.equals("builtin:light")) return QTheme.builtinLight();
        if (id.equals("builtin:dark")) return QTheme.builtinDark();
        try {
            String json;
            if (id.startsWith("asset:")) {
                json = readAll(ctx.getAssets().open(ASSET_DIR + "/" + safeName(id.substring(6))));
            } else if (id.startsWith("file:")) {
                json = readAll(new FileInputStream(new File(importDir(ctx), safeName(id.substring(5)))));
            } else {
                return null;
            }
            return QTheme.parse(json, id);
        } catch (IOException e) {
            Log.w(TAG, "Can't read theme " + id);
        } catch (QTheme.InvalidThemeException e) {
            Log.w(TAG, "Invalid theme " + id + ": " + e.getMessage());
        }
        return null;
    }

    /** The theme the "Custom" keyboard theme should draw with. */
    public static QTheme loadSelected(Context ctx) {
        SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(ctx);
        QTheme t = load(ctx, sp.getString(PREF_CUSTOM_THEME, null));
        if (t == null || t.builtinLayout >= 0) {
            List<QTheme> bundled = listBundled(ctx);
            if (!bundled.isEmpty()) t = bundled.get(0);
        }
        return t;
    }

    /** Make a theme the active keyboard theme. */
    public static void select(Context ctx, QTheme t) {
        SharedPreferences.Editor e = PreferenceManager.getDefaultSharedPreferences(ctx).edit();
        if (t.builtinLayout >= 0) {
            e.putString(KeyboardSwitcher.PREF_KEYBOARD_LAYOUT, Integer.toString(t.builtinLayout));
        } else {
            e.putString(PREF_CUSTOM_THEME, t.id);
            e.putString(KeyboardSwitcher.PREF_KEYBOARD_LAYOUT, Integer.toString(CUSTOM_LAYOUT_ID));
        }
        e.apply();
    }

    /** True if this theme is the one currently drawing the keyboard. */
    public static boolean isActive(Context ctx, QTheme t) {
        SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(ctx);
        String layout = sp.getString(KeyboardSwitcher.PREF_KEYBOARD_LAYOUT, "0");
        if (t.builtinLayout >= 0) return layout.equals(Integer.toString(t.builtinLayout));
        if (!layout.equals(Integer.toString(CUSTOM_LAYOUT_ID))) return false;
        QTheme sel = loadSelected(ctx);
        return sel != null && t.id.equals(sel.id);
    }

    /**
     * Validate and copy a theme file chosen by the user. Returns the imported
     * theme; throws InvalidThemeException with a readable message on failure.
     */
    public static QTheme importFrom(Context ctx, Uri uri) throws QTheme.InvalidThemeException {
        String json;
        try {
            InputStream in = ctx.getContentResolver().openInputStream(uri);
            if (in == null) throw new QTheme.InvalidThemeException("Can't open the file");
            json = readAll(in);
        } catch (IOException e) {
            throw new QTheme.InvalidThemeException("Can't read the file");
        }
        QTheme t = QTheme.parse(json, null);
        String base = t.name.toLowerCase().replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
        if (base.length() == 0) base = "theme";
        File dir = importDir(ctx);
        File f = new File(dir, base + ".json");
        for (int i = 2; f.exists(); i++) f = new File(dir, base + "_" + i + ".json");
        try {
            FileOutputStream out = new FileOutputStream(f);
            out.write(json.getBytes("UTF-8"));
            out.close();
        } catch (IOException e) {
            throw new QTheme.InvalidThemeException("Can't save the theme");
        }
        t.id = "file:" + f.getName();
        return t;
    }

    public static boolean isImported(QTheme t) {
        return t.id != null && t.id.startsWith("file:");
    }

    public static void delete(Context ctx, QTheme t) {
        if (!isImported(t)) return;
        new File(importDir(ctx), safeName(t.id.substring(5))).delete();
    }

    private static File importDir(Context ctx) {
        File d = new File(ctx.getFilesDir(), FILE_DIR);
        if (!d.exists()) d.mkdirs();
        return d;
    }

    /** Strip any path components so ids can't escape the themes folder. */
    private static String safeName(String n) {
        return new File(n).getName();
    }

    private static String readAll(InputStream in) throws IOException {
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n, total = 0;
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > QTheme.MAX_FILE_BYTES) throw new IOException("too large");
                bos.write(buf, 0, n);
            }
            return bos.toString("UTF-8");
        } finally {
            in.close();
        }
    }
}
