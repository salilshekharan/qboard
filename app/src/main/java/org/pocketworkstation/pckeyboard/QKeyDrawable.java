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

import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.StateListDrawable;

/**
 * Key face for theme-engine themes: a rounded rectangle with gaps around it, an
 * optional 1dp bottom shadow and an optional outline (used for caps lock).
 * Reports padding so labels are laid out like the built-in Qboard themes.
 */
public class QKeyDrawable extends Drawable {
    private final Paint mFace = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mShadow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF mRect = new RectF();
    private final float mRadius, mInsetH, mInsetTop, mInsetBottom, mShadowOffset;
    private final int mPadH, mPadV;
    private final boolean mHasShadow, mHasStroke;

    public QKeyDrawable(Resources res, QTheme t, int face, boolean shadow, int strokeColor) {
        float d = res.getDisplayMetrics().density;
        mRadius = t.keyRadiusDp * d;
        mInsetH = t.keyGapDp * d;
        mInsetTop = (t.keyGapDp + 1f) * d;
        mInsetBottom = (t.keyGapDp + 2f) * d;
        mShadowOffset = 1f * d;
        mPadH = Math.round(6 * d);
        mPadV = Math.round(5 * d);
        mFace.setColor(face);
        mHasShadow = shadow && t.shadow && (face >>> 24) != 0;
        mShadow.setColor(t.keyShadow);
        mHasStroke = strokeColor != 0;
        mStroke.setStyle(Paint.Style.STROKE);
        mStroke.setStrokeWidth(2f * d);
        mStroke.setColor(strokeColor);
    }

    @Override
    public void draw(Canvas canvas) {
        Rect b = getBounds();
        float l = b.left + mInsetH, r = b.right - mInsetH;
        float top = b.top + mInsetTop, bottom = b.bottom - mInsetBottom;
        if (r <= l || bottom <= top) return;
        if (mHasShadow) {
            mRect.set(l, top + mShadowOffset, r, bottom + mShadowOffset);
            canvas.drawRoundRect(mRect, mRadius, mRadius, mShadow);
        }
        mRect.set(l, top, r, bottom);
        canvas.drawRoundRect(mRect, mRadius, mRadius, mFace);
        if (mHasStroke) {
            float inset = mStroke.getStrokeWidth() / 2f;
            mRect.inset(inset, inset);
            canvas.drawRoundRect(mRect, mRadius, mRadius, mStroke);
        }
    }

    @Override
    public boolean getPadding(Rect padding) {
        padding.set(Math.round(mInsetH) + mPadH, Math.round(mInsetTop) + mPadV,
                Math.round(mInsetH) + mPadH, Math.round(mInsetBottom) + mPadV);
        return true;
    }

    @Override public void setAlpha(int alpha) { mFace.setAlpha(alpha); }
    @Override public void setColorFilter(ColorFilter cf) { mFace.setColorFilter(cf); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }

    /** Key background state list matching the built-in Qboard themes. */
    public static StateListDrawable keyBackground(Resources res, QTheme t) {
        int fnState = R.attr.state_function_key;
        StateListDrawable s = new StateListDrawable();
        Drawable key = new QKeyDrawable(res, t, t.key, true, 0);
        Drawable keyPressed = new QKeyDrawable(res, t, t.keyPressed, true, 0);
        Drawable fn = new QKeyDrawable(res, t, t.functionKey, true, 0);
        Drawable fnPressed = new QKeyDrawable(res, t, t.functionKeyPressed, true, 0);
        Drawable locked = new QKeyDrawable(res, t, t.key, true, t.accent);
        Drawable on = new QKeyDrawable(res, t, QTheme.shift(t.functionKey, t.isDark() ? 0.25f : 0.35f), true, 0);
        // Locked (caps lock / sticky modifier locked).
        s.addState(new int[] { android.R.attr.state_active, android.R.attr.state_pressed }, fnPressed);
        s.addState(new int[] { android.R.attr.state_active }, locked);
        // Toggle keys (Shift, Ctrl, Alt, Fn ...).
        s.addState(new int[] { android.R.attr.state_checkable, android.R.attr.state_checked,
                android.R.attr.state_pressed }, fn);
        s.addState(new int[] { android.R.attr.state_checkable, android.R.attr.state_pressed }, fnPressed);
        s.addState(new int[] { android.R.attr.state_checkable, android.R.attr.state_checked }, on);
        s.addState(new int[] { android.R.attr.state_checkable }, fn);
        // Function keys (Delete, Return, Tab, arrows, ?123 ...).
        s.addState(new int[] { fnState, android.R.attr.state_pressed }, fnPressed);
        s.addState(new int[] { fnState }, fn);
        // Empty background keys.
        s.addState(new int[] { android.R.attr.state_empty, android.R.attr.state_pressed }, keyPressed);
        s.addState(new int[] { android.R.attr.state_empty }, new QKeyDrawable(res, t, 0, false, 0));
        // Letter keys.
        s.addState(new int[] { android.R.attr.state_pressed }, keyPressed);
        s.addState(new int[] {}, key);
        return s;
    }

    /** Long-press popup keys: transparent, accent face when selected. */
    public static StateListDrawable popupKeyBackground(Resources res, QTheme t) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[] { android.R.attr.state_pressed },
                new QKeyDrawable(res, t, t.accent, false, 0));
        s.addState(new int[] {}, new QKeyDrawable(res, t, 0, false, 0));
        return s;
    }
}
