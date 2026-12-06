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

import android.graphics.Color;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * A Qboard keyboard theme, loaded from a small JSON file (see themes/README.md).
 *
 * <pre>
 * {
 *   "format": "qboard-theme", "version": 1,
 *   "name": "Midnight", "author": "...", "license": "CC0-1.0",
 *   "colors": { "background": "#0F172A", "key": "#1E293B", "keyText": "#F1F5F9", ... },
 *   "shape":  { "keyRadius": 6, "keyGap": 3, "shadow": true }
 * }
 * </pre>
 */
public class QTheme {
    public static final String FORMAT = "qboard-theme";
    public static final int MAX_FILE_BYTES = 64 * 1024;

    public String id;          // "builtin:light", "asset:midnight.json", "file:x.json"
    public String name;
    public String author = "";
    public String license = "";

    public int background;
    public int key;
    public int keyPressed;
    public int functionKey;
    public int functionKeyPressed;
    public int keyText;
    public int keyHint;
    public int accent;
    public int keyShadow;
    public int popup;

    public float keyRadiusDp = 5f;
    public float keyGapDp = 2.5f;
    public boolean shadow = true;

    /** Legacy layout id for the built-in Qboard themes, or -1 for theme-engine themes. */
    public int builtinLayout = -1;

    public static class InvalidThemeException extends Exception {
        public InvalidThemeException(String msg) { super(msg); }
    }

    /** Parse and validate a theme. Throws with a user-readable message on error. */
    public static QTheme parse(String json, String id) throws InvalidThemeException {
        if (json == null || json.length() > MAX_FILE_BYTES) {
            throw new InvalidThemeException("Theme file is empty or too large");
        }
        try {
            JSONObject o = new JSONObject(json);
            String format = o.optString("format", "");
            if (!FORMAT.equals(format)) {
                throw new InvalidThemeException("Not a Qboard theme (\"format\" must be \"" + FORMAT + "\")");
            }
            if (o.optInt("version", 1) > 1) {
                throw new InvalidThemeException("This theme needs a newer version of Qboard");
            }
            QTheme t = new QTheme();
            t.id = id;
            t.name = o.optString("name", "").trim();
            if (t.name.length() == 0) throw new InvalidThemeException("Theme has no \"name\"");
            if (t.name.length() > 40) t.name = t.name.substring(0, 40);
            t.author = o.optString("author", "").trim();
            t.license = o.optString("license", "").trim();

            JSONObject c = o.optJSONObject("colors");
            if (c == null) throw new InvalidThemeException("Theme has no \"colors\"");
            t.background = color(c, "background", null);
            t.key = color(c, "key", null);
            t.keyText = color(c, "keyText", null);
            boolean dark = luminance(t.key) < 0.5;
            t.keyPressed = color(c, "keyPressed", shift(t.key, dark ? 0.12f : -0.12f));
            t.functionKey = color(c, "functionKey", shift(t.key, dark ? -0.08f : -0.15f));
            t.functionKeyPressed = color(c, "functionKeyPressed", t.key);
            t.keyHint = color(c, "keyHint", (t.keyText & 0x00FFFFFF) | 0x99000000);
            t.accent = color(c, "accent", 0xFFFF9F0A);
            t.keyShadow = color(c, "keyShadow", dark ? 0x99000000 : 0x55000000);
            t.popup = color(c, "popup", t.key);

            JSONObject s = o.optJSONObject("shape");
            if (s != null) {
                t.keyRadiusDp = clamp((float) s.optDouble("keyRadius", t.keyRadiusDp), 0f, 24f);
                t.keyGapDp = clamp((float) s.optDouble("keyGap", t.keyGapDp), 0f, 8f);
                t.shadow = s.optBoolean("shadow", t.shadow);
            }
            return t;
        } catch (JSONException e) {
            throw new InvalidThemeException("Theme file is not valid JSON");
        }
    }

    private static int color(JSONObject c, String name, Integer def) throws InvalidThemeException {
        String v = c.optString(name, null);
        if (v == null || v.length() == 0) {
            if (def == null) throw new InvalidThemeException("Missing colour \"" + name + "\"");
            return def;
        }
        try {
            if (!v.startsWith("#") || (v.length() != 7 && v.length() != 9)) throw new IllegalArgumentException();
            return Color.parseColor(v);
        } catch (IllegalArgumentException e) {
            throw new InvalidThemeException("Colour \"" + name + "\" must look like #RRGGBB or #AARRGGBB");
        }
    }

    private static float clamp(float v, float lo, float hi) {
        if (Float.isNaN(v)) return lo;
        return Math.max(lo, Math.min(hi, v));
    }

    static double luminance(int c) {
        return (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)) / 255.0;
    }

    /** Lighten (amount > 0) or darken (amount < 0) a colour. */
    static int shift(int c, float amount) {
        int r = Color.red(c), g = Color.green(c), b = Color.blue(c);
        if (amount >= 0) {
            r += (int) ((255 - r) * amount); g += (int) ((255 - g) * amount); b += (int) ((255 - b) * amount);
        } else {
            r = (int) (r * (1 + amount)); g = (int) (g * (1 + amount)); b = (int) (b * (1 + amount));
        }
        return Color.argb(Color.alpha(c), r, g, b);
    }

    /** Readable text colour on top of the given colour. */
    public static int contrastOn(int c) {
        return luminance(c) > 0.6 ? 0xFF1C1C1E : 0xFFFFFFFF;
    }

    public boolean isDark() {
        return luminance(background) < 0.5;
    }

    /** The built-in Qboard Light / Dark themes, described for previews. */
    public static QTheme builtinLight() {
        QTheme t = new QTheme();
        t.id = "builtin:light"; t.name = "Qboard Light"; t.author = "Qboard"; t.builtinLayout = 8;
        t.background = 0xFFD1D3D9; t.key = 0xFFFFFFFF; t.keyPressed = 0xFFABB0BA;
        t.functionKey = 0xFFABB0BA; t.functionKeyPressed = 0xFFFFFFFF;
        t.keyText = 0xFF000000; t.keyHint = 0xFF8A8A8E; t.accent = 0xFF0A84FF;
        t.keyShadow = 0xFF898A8D; t.popup = 0xFFFFFFFF;
        return t;
    }

    public static QTheme builtinDark() {
        QTheme t = new QTheme();
        t.id = "builtin:dark"; t.name = "Qboard Dark"; t.author = "Qboard"; t.builtinLayout = 9;
        t.background = 0xFF262628; t.key = 0xFF6B6B6E; t.keyPressed = 0xFF46464A;
        t.functionKey = 0xFF46464A; t.functionKeyPressed = 0xFF6B6B6E;
        t.keyText = 0xFFFFFFFF; t.keyHint = 0xFFA5A5AA; t.accent = 0xFF0A84FF;
        t.keyShadow = 0xB3000000; t.popup = 0xFF6B6B6E;
        return t;
    }
}
