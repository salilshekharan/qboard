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
import android.view.MotionEvent;
import android.view.View;

/**
 * Qboard's slider: a thick rounded track that fills with the accent colour and
 * a thumb that grows while it is being dragged. Reports a 0..1 fraction.
 */
final class QSlider extends View {
    interface Listener {
        /** Called for every movement while dragging. */
        void onSlide(float fraction);
        /** Called when the finger lifts. */
        void onRelease(float fraction);
    }

    private final QUi mUi;
    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mThumb = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF mRect = new RectF();
    private Listener mListener;
    private float mFraction;
    private float mGrow;
    private ValueAnimator mGrowAnim;
    private boolean mDragging;

    QSlider(QUi ui) {
        super(ui.ctx);
        mUi = ui;
        mThumb.setColor(0xFFFFFFFF);
        mThumb.setShadowLayer(ui.dp(3), 0, ui.dp(1), 0x50000000);
        setLayerType(LAYER_TYPE_SOFTWARE, null);
    }

    void setListener(Listener l) {
        mListener = l;
    }

    void setFraction(float f) {
        mFraction = Math.max(0f, Math.min(1f, f));
        invalidate();
    }

    float getFraction() {
        return mFraction;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), mUi.dp(40));
    }

    private float edge() {
        return mUi.dp(14);
    }

    @Override
    protected void onDraw(Canvas c) {
        float cy = getHeight() / 2f;
        float l = edge(), r = getWidth() - edge();
        float th = mUi.dp(6) + mGrow * mUi.dp(2);
        float x = l + (r - l) * mFraction;
        float dim = isEnabled() ? 1f : 0.4f;

        mPaint.setColor(mUi.faint);
        mRect.set(l - th / 2f, cy - th / 2f, r + th / 2f, cy + th / 2f);
        c.drawRoundRect(mRect, th / 2f, th / 2f, mPaint);

        mPaint.setColor(mUi.accent);
        mPaint.setAlpha(Math.round(255 * dim));
        mRect.set(l - th / 2f, cy - th / 2f, x, cy + th / 2f);
        c.drawRoundRect(mRect, th / 2f, th / 2f, mPaint);

        if (mGrow > 0f) {
            mPaint.setColor(mUi.accent);
            mPaint.setAlpha(Math.round(40 * mGrow));
            c.drawCircle(x, cy, mUi.dp(11) + mGrow * mUi.dp(8), mPaint);
        }
        mThumb.setAlpha(isEnabled() ? 255 : 190);
        c.drawCircle(x, cy, mUi.dp(10) + mGrow * mUi.dp(2), mThumb);
        mPaint.setColor(mUi.accent);
        mPaint.setAlpha(Math.round(255 * dim));
        c.drawCircle(x, cy, mUi.dp(4) + mGrow * mUi.dp(1.5f), mPaint);
    }

    private float mDownX, mDownY;

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (!isEnabled()) return false;
        float slop = android.view.ViewConfiguration.get(getContext()).getScaledTouchSlop();
        switch (e.getActionMasked()) {
        case MotionEvent.ACTION_DOWN:
            mDownX = e.getX();
            mDownY = e.getY();
            mDragging = false;
            return true;
        case MotionEvent.ACTION_MOVE:
            // Only take over once the finger clearly moves sideways, so the
            // page can still be scrolled by dragging across a slider.
            if (!mDragging) {
                float dx = Math.abs(e.getX() - mDownX), dy = Math.abs(e.getY() - mDownY);
                if (dx > slop && dx > dy) {
                    mDragging = true;
                    getParent().requestDisallowInterceptTouchEvent(true);
                    grow(true);
                }
            }
            if (mDragging) move(e.getX());
            return true;
        case MotionEvent.ACTION_UP:
            if (!mDragging) {
                move(e.getX());   // a tap jumps straight to that point
            }
            mDragging = false;
            grow(false);
            if (mListener != null) mListener.onRelease(mFraction);
            return true;
        case MotionEvent.ACTION_CANCEL:
            if (mDragging) {
                mDragging = false;
                grow(false);
                if (mListener != null) mListener.onRelease(mFraction);
            }
            return true;
        }
        return super.onTouchEvent(e);
    }

    private void move(float x) {
        float l = edge(), r = getWidth() - edge();
        float f = r > l ? (x - l) / (r - l) : 0f;
        f = Math.max(0f, Math.min(1f, f));
        if (f == mFraction) return;
        mFraction = f;
        invalidate();
        if (mListener != null) mListener.onSlide(f);
    }

    private void grow(boolean on) {
        if (mGrowAnim != null) mGrowAnim.cancel();
        mGrowAnim = ValueAnimator.ofFloat(mGrow, on ? 1f : 0f);
        mGrowAnim.setDuration(on ? 140 : 260);
        mGrowAnim.setInterpolator(QUi.DECEL);
        mGrowAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            public void onAnimationUpdate(ValueAnimator a) {
                mGrow = (Float) a.getAnimatedValue();
                invalidate();
            }
        });
        mGrowAnim.start();
    }
}
