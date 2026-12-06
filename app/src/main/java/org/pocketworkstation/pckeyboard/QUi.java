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

import android.animation.TimeInterpolator;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.preference.PreferenceManager;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.TextView;

/**
 * Qboard's in-app design system: colours derived from the active keyboard
 * theme, type sizes, shapes, icons and motion. Every settings screen is built
 * from this so the app always matches the keyboard the user picked.
 */
final class QUi {
    /** Standard "emphasized" easing: fast out, gentle settle. */
    static final TimeInterpolator EASE = new PathInterpolator(0.2f, 0f, 0f, 1f);
    static final TimeInterpolator DECEL = new DecelerateInterpolator(1.6f);
    static final TimeInterpolator SPRING = new OvershootInterpolator(1.6f);

    static final int BRAND_BLUE = 0xFF0A84FF;

    final Context ctx;
    final float d;
    final float fontScale;
    final boolean dark;
    /** Page background, card surface, raised surface (sheets, top bar). */
    final int page, card, raised;
    final int text, subtle, faint, hairline;
    final int accent, onAccent, accentSoft;
    final int danger = 0xFFFF453A;
    /** The keyboard theme the palette came from (never null). */
    final QTheme theme;

    private QUi(Context ctx, QTheme t) {
        this.ctx = ctx;
        this.theme = t;
        d = ctx.getResources().getDisplayMetrics().density;
        // Respect the system font size, but keep huge settings from breaking layouts.
        fontScale = Math.max(0.85f, Math.min(1.3f, ctx.getResources().getConfiguration().fontScale));
        dark = t.isDark();
        if (dark) {
            page = mix(t.background, 0xFF000000, 0.42f);
            card = mix(t.background, 0xFFFFFFFF, 0.06f);
            raised = mix(t.background, 0xFFFFFFFF, 0.11f);
            text = 0xFFF5F5F7;
        } else {
            page = mix(t.background, 0xFFFFFFFF, 0.60f);
            card = mix(t.background, 0xFFFFFFFF, 0.97f);
            raised = 0xFFFFFFFF;
            text = 0xFF111114;
        }
        subtle = alpha(text, dark ? 0xA3 : 0x99);
        faint = alpha(text, dark ? 0x24 : 0x1A);
        hairline = alpha(text, dark ? 0x1C : 0x14);
        int a = t.accent | 0xFF000000;
        // An accent that vanishes against the cards is no accent at all.
        double gap = Math.abs(QTheme.luminance(a) - QTheme.luminance(card));
        if (gap < 0.22) a = QTheme.shift(a, dark ? 0.45f : -0.40f);
        accent = a;
        onAccent = QTheme.contrastOn(a);
        accentSoft = alpha(a, dark ? 0x33 : 0x24);
    }

    static QUi from(Context ctx) {
        return new QUi(ctx, activeTheme(ctx));
    }

    /** The theme drawing the keyboard, or a neutral stand-in for the classic themes. */
    static QTheme activeTheme(Context ctx) {
        SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(ctx);
        String layout = sp.getString(KeyboardSwitcher.PREF_KEYBOARD_LAYOUT, "0");
        QTheme t = null;
        if ("8".equals(layout)) t = QTheme.builtinLight();
        else if ("9".equals(layout)) t = QTheme.builtinDark();
        else if (Integer.toString(ThemeManager.CUSTOM_LAYOUT_ID).equals(layout)) {
            t = ThemeManager.loadSelected(ctx);
        }
        if (t == null) {
            boolean night = (ctx.getResources().getConfiguration().uiMode
                    & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
            t = night ? QTheme.builtinDark() : QTheme.builtinLight();
        }
        return t;
    }

    /** Changes whenever the screens need to be redrawn with new colours. */
    String signature() {
        return theme.id + "/" + Integer.toHexString(page) + "/" + Integer.toHexString(accent);
    }

    // ---- units and colour maths ----

    int dp(float v) {
        return Math.round(v * d);
    }

    static int alpha(int color, int a) {
        return (color & 0x00FFFFFF) | (a << 24);
    }

    static int mix(int a, int b, float t) {
        float s = 1f - t;
        return Color.argb(
                Math.round(Color.alpha(a) * s + Color.alpha(b) * t),
                Math.round(Color.red(a) * s + Color.red(b) * t),
                Math.round(Color.green(a) * s + Color.green(b) * t),
                Math.round(Color.blue(a) * s + Color.blue(b) * t));
    }

    // ---- type ----

    static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    static final Typeface BLACK = Typeface.create("sans-serif-black", Typeface.NORMAL);

    TextView label(CharSequence s, float size, int color) {
        TextView tv = new TextView(ctx);
        tv.setText(s);
        size(tv, size);
        tv.setTextColor(color);
        tv.setIncludeFontPadding(false);
        return tv;
    }

    /** Text size in "capped sp": follows the system font size within sane limits. */
    void size(TextView tv, float size) {
        tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * d * fontScale);
    }

    float px(float size) {
        return size * d * fontScale;
    }

    // ---- shapes ----

    GradientDrawable round(int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusDp * d);
        return g;
    }

    /** Touch feedback clipped to a rounded rectangle, over an optional fill. */
    Drawable ripple(int fill, float radiusDp) {
        GradientDrawable mask = round(0xFFFFFFFF, radiusDp);
        Drawable content = fill != 0 ? round(fill, radiusDp) : null;
        return new RippleDrawable(ColorStateList.valueOf(alpha(text, dark ? 0x30 : 0x1F)), content, mask);
    }

    Drawable rippleRect() {
        return new RippleDrawable(ColorStateList.valueOf(alpha(text, dark ? 0x30 : 0x1F)),
                null, new ColorDrawable(0xFFFFFFFF));
    }

    // ---- motion ----

    /** Slide-and-fade a view in, the way every list on these screens arrives. */
    void enter(View v, int index) {
        v.setAlpha(0f);
        v.setTranslationY(dp(22));
        v.animate().alpha(1f).translationY(0f)
                .setStartDelay(60 + Math.min(index, 12) * 38L)
                .setDuration(420).setInterpolator(EASE).start();
    }

    /** Make a view shrink slightly while touched and spring back on release. */
    static void pressable(final View v, final float scale) {
        v.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View view, MotionEvent e) {
                switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    view.animate().scaleX(scale).scaleY(scale).setDuration(110)
                            .setInterpolator(DECEL).start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    view.animate().scaleX(1f).scaleY(1f).setDuration(320)
                            .setInterpolator(SPRING).start();
                    break;
                }
                return false;
            }
        });
    }

    // ---- icons ----

    /** 24x24 icon paths (Material Design icons, Apache 2.0). */
    static final String IC_BACK = "M20,11H7.83l5.59,-5.59L12,4l-8,8 8,8 1.41,-1.41L7.83,13H20v-2z";
    static final String IC_CHEVRON = "M10,6L8.59,7.41 13.17,12l-4.58,4.59L10,18l6,-6z";
    static final String IC_CHECK = "M9,16.17L4.83,12l-1.42,1.41L9,19 21,7l-1.41,-1.41z";
    static final String IC_ADD = "M19,13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z";
    static final String IC_OPEN = "M19,19H5V5h7V3H5c-1.11,0 -2,0.9 -2,2v14c0,1.1 0.89,2 2,2h14c1.1,0 2,-0.9 2,-2v-7h-2v7zM14,3v2h3.59l-9.83,9.83 1.41,1.41L19,6.41V10h2V3h-7z";
    static final String IC_PALETTE = "M12,3c-4.97,0 -9,4.03 -9,9s4.03,9 9,9c0.83,0 1.5,-0.67 1.5,-1.5 0,-0.39 -0.15,-0.74 -0.39,-1.01 -0.23,-0.26 -0.38,-0.61 -0.38,-0.99 0,-0.83 0.67,-1.5 1.5,-1.5H16c2.76,0 5,-2.24 5,-5 0,-4.42 -4.03,-8 -9,-8zM6.5,12C5.67,12 5,11.33 5,10.5S5.67,9 6.5,9 8,9.67 8,10.5 7.33,12 6.5,12zM9.5,8C8.67,8 8,7.33 8,6.5S8.67,5 9.5,5s1.5,0.67 1.5,1.5S10.33,8 9.5,8zM14.5,8c-0.83,0 -1.5,-0.67 -1.5,-1.5S13.67,5 14.5,5s1.5,0.67 1.5,1.5S15.33,8 14.5,8zM17.5,12c-0.83,0 -1.5,-0.67 -1.5,-1.5S16.67,9 17.5,9s1.5,0.67 1.5,1.5 -0.67,1.5 -1.5,1.5z";
    static final String IC_KEYBOARD = "M20,5H4c-1.1,0 -1.99,0.9 -1.99,2L2,17c0,1.1 0.9,2 2,2h16c1.1,0 2,-0.9 2,-2V7c0,-1.1 -0.9,-2 -2,-2zM11,8h2v2h-2V8zM11,11h2v2h-2v-2zM8,8h2v2H8V8zM8,11h2v2H8v-2zM7,13H5v-2h2v2zM7,10H5V8h2v2zM16,17H8v-2h8v2zM16,13h-2v-2h2v2zM16,10h-2V8h2v2zM19,13h-2v-2h2v2zM19,10h-2V8h2v2z";
    static final String IC_TEXT = "M2.5,4v3h5v12h3V7h5V4h-13zM21.5,9h-9v3h3v7h3v-7h3V9z";
    static final String IC_VIBRATION = "M0,15h2V9H0v6zM3,17h2V7H3v10zM22,9v6h2V9h-2zM19,17h2V7h-2v10zM16.5,3h-9C6.67,3 6,3.67 6,4.5v15c0,0.83 0.67,1.5 1.5,1.5h9c0.83,0 1.5,-0.67 1.5,-1.5v-15c0,-0.83 -0.67,-1.5 -1.5,-1.5zM16,19H8V5h8v14z";
    static final String IC_GESTURE = "M10,9h4V6h3l-5,-5 -5,5h3v3zM9,10H6V7l-5,5 5,5v-3h3v-4zM23,12l-5,-5v3h-3v4h3v3l5,-5zM14,15h-4v3H7l5,5 5,-5h-3v-3z";
    static final String IC_LANGUAGE = "M11.99,2C6.47,2 2,6.48 2,12s4.47,10 9.99,10C17.52,22 22,17.52 22,12S17.52,2 11.99,2zM18.92,8h-2.95c-0.32,-1.25 -0.78,-2.45 -1.38,-3.56 1.84,0.63 3.37,1.91 4.33,3.56zM12,4.04c0.83,1.2 1.48,2.53 1.91,3.96h-3.82c0.43,-1.43 1.08,-2.76 1.91,-3.96zM4.26,14C4.1,13.36 4,12.69 4,12s0.1,-1.36 0.26,-2h3.38c-0.08,0.66 -0.14,1.32 -0.14,2 0,0.68 0.06,1.34 0.14,2H4.26zM5.08,16h2.95c0.32,1.25 0.78,2.45 1.38,3.56 -1.84,-0.63 -3.37,-1.9 -4.33,-3.56zM8.03,8H5.08c0.96,-1.66 2.49,-2.93 4.33,-3.56C8.81,5.55 8.35,6.75 8.03,8zM12,19.96c-0.83,-1.2 -1.48,-2.53 -1.91,-3.96h3.82c-0.43,1.43 -1.08,2.76 -1.91,3.96zM14.34,14H9.66c-0.09,-0.66 -0.16,-1.32 -0.16,-2 0,-0.68 0.07,-1.35 0.16,-2h4.68c0.09,0.65 0.16,1.32 0.16,2 0,0.68 -0.07,1.34 -0.16,2zM14.59,19.56c0.6,-1.11 1.06,-2.31 1.38,-3.56h2.95c-0.96,1.65 -2.49,2.93 -4.33,3.56zM16.36,14c0.08,-0.66 0.14,-1.32 0.14,-2 0,-0.68 -0.06,-1.34 -0.14,-2h3.38c0.16,0.64 0.26,1.31 0.26,2s-0.1,1.36 -0.26,2h-3.38z";
    static final String IC_TUNE = "M3,17v2h6v-2H3zM3,5v2h10V5H3zM13,21v-2h8v-2h-8v-2h-2v6h2zM7,9v2H3v2h4v2h2V9H7zM21,13v-2H11v2h10zM15,9h2V7h4V5h-4V3h-2v6z";
    static final String IC_INFO = "M12,2C6.48,2 2,6.48 2,12s4.48,10 10,10 10,-4.48 10,-10S17.52,2 12,2zM13,17h-2v-6h2v6zM13,9h-2V7h2v2z";
    static final String IC_SHIELD = "M12,1L3,5v6c0,5.55 3.84,10.74 9,12 5.16,-1.26 9,-6.45 9,-11V5l-9,-4z";
    static final String IC_BOLT = "M7,2v11h3v9l7,-12h-4l4,-8z";
    static final String IC_CODE = "M9.4,16.6L4.8,12l4.6,-4.6L8,6l-6,6 6,6 1.4,-1.4zM14.6,16.6l4.6,-4.6 -4.6,-4.6L16,6l6,6 -6,6 -1.4,-1.4z";
    static final String IC_DELETE = "M6,19c0,1.1 0.9,2 2,2h8c1.1,0 2,-0.9 2,-2V7H6v12zM19,4h-3.5l-1,-1h-5l-1,1H5v2h14V4z";

    Drawable icon(String pathData, int color) {
        return new Icon(pathData, color);
    }

    /** A tinted vector icon drawn from 24x24 path data, scaled to its bounds. */
    static final class Icon extends Drawable {
        private final Path mSource;
        private final Path mScaled = new Path();
        private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Matrix mMatrix = new Matrix();

        Icon(String pathData, int color) {
            Path p;
            try {
                p = androidx.core.graphics.PathParser.createPathFromPathData(pathData);
            } catch (RuntimeException e) {
                p = new Path();
            }
            mSource = p;
            mPaint.setColor(color);
        }

        void setColor(int color) {
            mPaint.setColor(color);
            invalidateSelf();
        }

        @Override
        protected void onBoundsChange(Rect b) {
            mMatrix.reset();
            mMatrix.setScale(b.width() / 24f, b.height() / 24f);
            mMatrix.postTranslate(b.left, b.top);
            mSource.transform(mMatrix, mScaled);
        }

        @Override public void draw(Canvas canvas) { canvas.drawPath(mScaled, mPaint); }
        @Override public void setAlpha(int alpha) { mPaint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { mPaint.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        @Override public int getIntrinsicWidth() { return -1; }
        @Override public int getIntrinsicHeight() { return -1; }
    }
}
