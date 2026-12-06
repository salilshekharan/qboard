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

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.view.animation.OvershootInterpolator;

/**
 * Qboard's on/off switch: the thumb glides across with a little overshoot,
 * stretches while it is held, and the track fades into the theme's accent.
 */
final class QSwitch extends View {
    private final QUi mUi;
    private final Paint mTrack = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mThumb = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF mRect = new RectF();
    private boolean mChecked;
    private float mPos;      // 0 = off, 1 = on (may overshoot slightly)
    private float mStretch;  // 0..1 while pressed
    private ValueAnimator mAnim, mStretchAnim;

    QSwitch(QUi ui) {
        super(ui.ctx);
        mUi = ui;
        mThumb.setColor(0xFFFFFFFF);
        mThumb.setShadowLayer(ui.dp(2), 0, ui.dp(1), 0x40000000);
        setLayerType(LAYER_TYPE_SOFTWARE, null);  // for the thumb's soft shadow
    }

    boolean isChecked() {
        return mChecked;
    }

    void setChecked(boolean checked, boolean animate) {
        if (checked == mChecked && mAnim == null) {
            if (!animate) { mPos = checked ? 1f : 0f; invalidate(); }
            return;
        }
        mChecked = checked;
        if (mAnim != null) mAnim.cancel();
        float target = checked ? 1f : 0f;
        if (!animate) {
            mPos = target;
            invalidate();
            return;
        }
        mAnim = ValueAnimator.ofFloat(mPos, target);
        mAnim.setDuration(300);
        mAnim.setInterpolator(new OvershootInterpolator(1.8f));
        mAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            public void onAnimationUpdate(ValueAnimator a) {
                mPos = (Float) a.getAnimatedValue();
                invalidate();
            }
        });
        mAnim.start();
    }

    /** Called by the row while a finger is down on it. */
    void setHeld(boolean held) {
        if (mStretchAnim != null) mStretchAnim.cancel();
        mStretchAnim = ValueAnimator.ofFloat(mStretch, held ? 1f : 0f);
        mStretchAnim.setDuration(held ? 120 : 220);
        mStretchAnim.setInterpolator(QUi.DECEL);
        mStretchAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            public void onAnimationUpdate(ValueAnimator a) {
                mStretch = (Float) a.getAnimatedValue();
                invalidate();
            }
        });
        mStretchAnim.start();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(mUi.dp(56), mUi.dp(36));
    }

    @Override
    protected void onDraw(Canvas c) {
        float pad = mUi.dp(2);
        float w = getWidth() - 2 * pad, h = getHeight() - 2 * pad - mUi.dp(2);
        float left = pad, top = pad + mUi.dp(1);
        float p = Math.max(0f, Math.min(1f, mPos));
        int off = mUi.dark ? QUi.alpha(mUi.text, 0x3D) : QUi.alpha(mUi.text, 0x2B);
        mTrack.setColor(QUi.mix(off, mUi.accent, p));
        mTrack.setAlpha(Math.round((isEnabled() ? 1f : 0.45f) * android.graphics.Color.alpha(mTrack.getColor())));
        mRect.set(left, top, left + w, top + h);
        c.drawRoundRect(mRect, h / 2f, h / 2f, mTrack);

        float inset = mUi.dp(3);
        float th = h - 2 * inset;
        float tw = th + mStretch * mUi.dp(6);
        float travel = w - 2 * inset - tw;
        float tx = left + inset + travel * mPos;
        tx = Math.max(left + inset - mUi.dp(1), Math.min(left + w - inset - tw + mUi.dp(1), tx));
        mThumb.setAlpha(isEnabled() ? 255 : 200);
        mRect.set(tx, top + inset, tx + tw, top + inset + th);
        c.drawRoundRect(mRect, th / 2f, th / 2f, mThumb);
    }
}
