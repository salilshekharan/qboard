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
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

/**
 * Miniature keyboard drawn from a {@link QTheme}: Q Bar on top, then three
 * letter rows and a bottom row, using the theme's colours, radius, gap and shadow.
 */
public class ThemePreviewView extends View {
    private static final String[] ROWS = { "qwertyuiop", "asdfghjkl", "zxcvbnm" };

    private QTheme mTheme;
    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF mRect = new RectF();
    private Typeface mFont;

    public ThemePreviewView(Context context) {
        super(context);
        mText.setTextAlign(Paint.Align.CENTER);
        try {
            mFont = Typeface.createFromAsset(context.getAssets(), "fonts/Gugi-Regular.ttf");
        } catch (RuntimeException e) {
            mFont = Typeface.DEFAULT;
        }
    }

    public void setTheme(QTheme t) {
        mTheme = t;
        invalidate();
    }

    private String mDemoText;
    private char mDemoKey;

    /** Show text being "typed" in the Q Bar and light up the key for {@code key}. */
    public void setDemo(String typed, char key) {
        mDemoText = typed;
        mDemoKey = key;
        invalidate();
    }

    public void releaseDemoKey() {
        mDemoKey = 0;
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        setMeasuredDimension(w, Math.round(w * 0.52f));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        QTheme t = mTheme;
        if (t == null) return;
        float w = getWidth(), h = getHeight();
        float d = getResources().getDisplayMetrics().density;
        float corner = 12 * d;

        // Keyboard background (rounded card).
        mPaint.setColor(t.background);
        mRect.set(0, 0, w, h);
        canvas.drawRoundRect(mRect, corner, corner, mPaint);

        // Q Bar.
        float barH = h * 0.17f;
        float qr = barH * 0.32f;
        mPaint.setColor(t.accent);
        canvas.drawCircle(barH * 0.6f, barH * 0.55f, qr, mPaint);
        mText.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        mText.setTextSize(qr * 1.25f);
        mText.setColor(QTheme.contrastOn(t.accent));
        drawCentered(canvas, "Q", barH * 0.6f, barH * 0.55f);
        if (mDemoText != null && mDemoText.length() > 0) {
            // The word being typed, with a blinking-cursor-free, calm look.
            mText.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            mText.setTextSize(barH * 0.52f);
            mText.setColor(t.keyText);
            mText.setTextAlign(Paint.Align.LEFT);
            Paint.FontMetrics fm = mText.getFontMetrics();
            canvas.drawText(mDemoText, barH * 1.35f, barH * 0.55f - (fm.ascent + fm.descent) / 2f, mText);
            float tw = mText.measureText(mDemoText);
            mPaint.setColor(t.accent);
            mRect.set(barH * 1.35f + tw + 2 * d, barH * 0.26f, barH * 1.35f + tw + 4 * d, barH * 0.84f);
            canvas.drawRoundRect(mRect, d, d, mPaint);
            mText.setTextAlign(Paint.Align.CENTER);
        } else {
            mPaint.setColor((t.keyText & 0x00FFFFFF) | 0x66000000);
            for (int i = 0; i < 5; i++) {
                canvas.drawCircle(barH * 1.6f + i * barH * 0.9f, barH * 0.55f, qr * 0.42f, mPaint);
            }
        }

        // Keys.
        float top = barH;
        float rowH = (h - top - 4 * d) / 4f;
        float scale = Math.min(1f, rowH / (48 * d));   // shrink radius/gap with the preview
        float gap = Math.max(1f, t.keyGapDp * d * scale);
        float radius = t.keyRadiusDp * d * scale;
        float colW = (w - 2 * gap) / 10f;
        mText.setTypeface(mFont);
        mText.setTextSize(rowH * 0.42f);

        for (int r = 0; r < 3; r++) {
            String row = ROWS[r];
            float y = top + r * rowH;
            float x0 = gap + (10 - row.length()) * colW / 2f;
            if (r == 2) {
                drawKey(canvas, gap, y, gap + colW * 1.5f, y + rowH, gap, radius, t.functionKey, "⇧", t);
                drawKey(canvas, w - gap - colW * 1.5f, y, w - gap, y + rowH, gap, radius, t.functionKey, "⌫", t);
            }
            for (int i = 0; i < row.length(); i++) {
                float x = x0 + i * colW;
                boolean down = mDemoKey == row.charAt(i);
                drawKey(canvas, x, y, x + colW, y + rowH, gap, radius, down ? t.accent : t.key,
                        String.valueOf(row.charAt(i)), t);
            }
        }
        float y = top + 3 * rowH;
        drawKey(canvas, gap, y, gap + colW * 1.5f, y + rowH, gap, radius, t.functionKey, "123", t);
        drawKey(canvas, gap + colW * 1.5f, y, w - gap - colW * 1.5f, y + rowH, gap, radius,
                mDemoKey == ' ' ? t.keyPressed : t.key, "", t);
        drawKey(canvas, w - gap - colW * 1.5f, y, w - gap, y + rowH, gap, radius, t.functionKey, "↵", t);
    }

    private void drawKey(Canvas c, float l, float t, float r, float b, float gap, float radius,
            int face, String label, QTheme th) {
        float d = getResources().getDisplayMetrics().density;
        float il = l + gap / 2f, ir = r - gap / 2f, it = t + gap / 2f, ib = b - gap / 2f;
        if (th.shadow) {
            mPaint.setColor(th.keyShadow);
            mRect.set(il, it + d, ir, ib + d);
            c.drawRoundRect(mRect, radius, radius, mPaint);
        }
        mPaint.setColor(face);
        mRect.set(il, it, ir, ib);
        c.drawRoundRect(mRect, radius, radius, mPaint);
        if (label.length() > 0) {
            mText.setColor(face == th.accent ? QTheme.contrastOn(th.accent) : th.keyText);
            drawCentered(c, label, (il + ir) / 2f, (it + ib) / 2f);
        }
    }

    private void drawCentered(Canvas c, String s, float cx, float cy) {
        Paint.FontMetrics fm = mText.getFontMetrics();
        c.drawText(s, cx, cy - (fm.ascent + fm.descent) / 2f, mText);
    }
}
