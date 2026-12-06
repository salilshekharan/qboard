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
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;

import java.util.ArrayList;
import java.util.List;

/**
 * QYN "Q Bar": the always-available strip above the keys.
 *
 * Left: the Q button, which flips between word suggestions and the toolbar.
 * Right: either the {@link CandidateView} (suggestions while typing) or a
 * context-aware toolbar (settings, autocorrect, paste, media controls, quick
 * text chips, ...). Colours follow the current keyboard theme.
 */
public class QBarView extends LinearLayout {

    /** Receives toolbar actions. */
    public interface Host {
        void onQBarAction(String id);
    }

    /** One toolbar entry: an icon button or a text chip. */
    public static class Item {
        final String id;
        final int iconRes;       // 0 for a text chip
        final String label;      // chip text, or accessibility label for icons
        final boolean active;    // highlighted with the accent colour

        public Item(String id, int iconRes, String label, boolean active) {
            this.id = id;
            this.iconRes = iconRes;
            this.label = label;
            this.active = active;
        }

        String signature() {
            return id + "|" + iconRes + "|" + label + "|" + active;
        }
    }

    private Host mHost;
    private QButton mQButton;
    private FrameLayout mContent;
    private CandidateView mCandidates;
    private HorizontalScrollView mToolbarScroll;
    private LinearLayout mToolbar;
    private HorizontalScrollView mEmojiScroll;
    private LinearLayout mEmojiRow;
    private boolean mShowingToolbar;
    private boolean mShowingEmoji;
    private boolean mEnabled = true;
    private String mItemsSignature = "";
    private List<Item> mItems = new ArrayList<Item>();

    private int mBg = 0xFFD1D3D9;
    private int mFg = 0xFF000000;
    private int mAccent = 0xFFFF9F0A;

    public QBarView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setOrientation(HORIZONTAL);
    }

    @Override
    protected void onFinishInflate() {
        super.onFinishInflate();
        mContent = (FrameLayout) findViewById(R.id.qbar_content);
        mCandidates = (CandidateView) findViewById(R.id.candidates);

        mQButton = new QButton(getContext());
        mQButton.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                toggle();
            }
        });
        addView(mQButton, 0, new LayoutParams(dp(48), LayoutParams.MATCH_PARENT));

        mToolbarScroll = new HorizontalScrollView(getContext());
        mToolbarScroll.setHorizontalScrollBarEnabled(false);
        mToolbarScroll.setFillViewport(true);
        mToolbar = new LinearLayout(getContext());
        mToolbar.setOrientation(HORIZONTAL);
        mToolbar.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        mToolbarScroll.addView(mToolbar, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.MATCH_PARENT));
        mToolbarScroll.setVisibility(GONE);
        mContent.addView(mToolbarScroll, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        mEmojiScroll = new HorizontalScrollView(getContext());
        mEmojiScroll.setHorizontalScrollBarEnabled(false);
        mEmojiRow = new LinearLayout(getContext());
        mEmojiRow.setOrientation(HORIZONTAL);
        mEmojiRow.setGravity(Gravity.CENTER_VERTICAL);
        mEmojiScroll.addView(mEmojiRow, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.MATCH_PARENT));
        mEmojiScroll.setVisibility(GONE);
        mContent.addView(mEmojiScroll, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        applyColors();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        // The IME framework adds the candidates view with WRAP_CONTENT height; pin the
        // bar to the strip height so child views can't grow it to fill the window.
        int h = getResources().getDimensionPixelSize(R.dimen.candidate_strip_height);
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
    }

    public void setHost(Host host) {
        mHost = host;
    }

    public CandidateView getCandidateView() {
        return mCandidates;
    }

    /** When disabled the bar behaves like the classic suggestion strip. */
    public void setQBarEnabled(boolean enabled) {
        mEnabled = enabled;
        mQButton.setVisibility(enabled ? VISIBLE : GONE);
        if (!enabled) showSuggestions();
    }

    public boolean isQBarEnabled() {
        return mEnabled;
    }

    public boolean isShowingToolbar() {
        return mShowingToolbar;
    }

    public void showToolbar() {
        if (!mEnabled) return;
        mShowingToolbar = true;
        mShowingEmoji = false;
        mToolbarScroll.setVisibility(VISIBLE);
        mEmojiScroll.setVisibility(GONE);
        mCandidates.setVisibility(INVISIBLE);
        mQButton.invalidate();
    }

    public void showSuggestions() {
        mShowingToolbar = false;
        mShowingEmoji = false;
        mToolbarScroll.setVisibility(GONE);
        mEmojiScroll.setVisibility(GONE);
        mCandidates.setVisibility(VISIBLE);
        mQButton.invalidate();
    }

    /** Scrolling emoji strip (recent first). Taps send "emoji:<text>"; the back chip returns. */
    public void showEmoji(List<String> emojis) {
        if (!mEnabled) return;
        mEmojiRow.removeAllViews();
        ItemView back = new ItemView(getContext(), new Item("emoji_back", 0, "‹", false));
        back.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                showToolbar();
            }
        });
        mEmojiRow.addView(back, new LayoutParams(dp(44), LayoutParams.MATCH_PARENT));
        for (final String e : emojis) {
            EmojiView v = new EmojiView(getContext(), e);
            v.setOnClickListener(new OnClickListener() {
                public void onClick(View view) {
                    if (mHost != null) mHost.onQBarAction("emoji:" + e);
                }
            });
            mEmojiRow.addView(v, new LayoutParams(dp(44), LayoutParams.MATCH_PARENT));
        }
        mShowingToolbar = true;
        mShowingEmoji = true;
        mEmojiScroll.scrollTo(0, 0);
        mEmojiScroll.setVisibility(VISIBLE);
        mToolbarScroll.setVisibility(GONE);
        mCandidates.setVisibility(INVISIBLE);
        mQButton.invalidate();
    }

    public boolean isShowingEmoji() {
        return mShowingEmoji;
    }

    public void toggle() {
        if (mShowingToolbar) showSuggestions(); else showToolbar();
    }

    public void setItems(List<Item> items) {
        StringBuilder sig = new StringBuilder();
        for (Item it : items) sig.append(it.signature()).append(';');
        if (sig.toString().equals(mItemsSignature)) return;
        mItemsSignature = sig.toString();
        mItems = new ArrayList<Item>(items);
        rebuildToolbar();
    }

    /** Theme colours: bar background, foreground (icons/text) and accent. */
    public void setColors(int bg, int fg, int accent) {
        if (bg == mBg && fg == mFg && accent == mAccent) return;
        mBg = bg;
        mFg = fg;
        mAccent = accent;
        applyColors();
        rebuildToolbar();
    }

    private void applyColors() {
        setBackgroundColor(mBg);
        if (mCandidates != null) {
            mCandidates.setThemeColors(mFg, mAccent, mFg);
        }
        if (mQButton != null) mQButton.invalidate();
    }

    private void rebuildToolbar() {
        if (mToolbar == null) return;
        mToolbar.removeAllViews();
        for (final Item it : mItems) {
            ItemView v = new ItemView(getContext(), it);
            v.setOnClickListener(new OnClickListener() {
                public void onClick(View view) {
                    if (mHost != null) mHost.onQBarAction(it.id);
                }
            });
            LayoutParams lp = new LayoutParams(v.desiredWidth(), LayoutParams.MATCH_PARENT);
            mToolbar.addView(v, lp);
        }
    }

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    /** Readable text colour on top of the given background. */
    private static int contrastOn(int color) {
        double l = (0.299 * Color.red(color) + 0.587 * Color.green(color)
                + 0.114 * Color.blue(color)) / 255.0;
        return l > 0.6 ? 0xFF1C1C1E : 0xFFFFFFFF;
    }

    /** The round "Q" button. Filled with the accent colour while the toolbar shows. */
    private class QButton extends View {
        private final Paint mCircle = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mText = new Paint(Paint.ANTI_ALIAS_FLAG);

        QButton(Context context) {
            super(context);
            mText.setTextAlign(Paint.Align.CENTER);
            mText.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
            setContentDescription("Q Bar");
            setClickable(true);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            float r = Math.min(w, h) * 0.36f;
            int fill = mShowingToolbar ? mAccent : withAlpha(mFg, 0x1F);
            mCircle.setColor(fill);
            canvas.drawCircle(w / 2f, h / 2f, r, mCircle);
            mText.setColor(mShowingToolbar ? contrastOn(mAccent) : mFg);
            mText.setTextSize(r * 1.25f);
            Paint.FontMetrics fm = mText.getFontMetrics();
            canvas.drawText("Q", w / 2f, h / 2f - (fm.ascent + fm.descent) / 2f, mText);
        }
    }

    /** One emoji in the emoji strip. */
    private class EmojiView extends View {
        private final String mEmoji;
        private final Paint mText = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mPill = new Paint(Paint.ANTI_ALIAS_FLAG);

        EmojiView(Context context, String emoji) {
            super(context);
            mEmoji = emoji;
            mText.setTextAlign(Paint.Align.CENTER);
            mText.setTextSize(dp(24));
            setContentDescription(emoji);
            setClickable(true);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            if (isPressed()) {
                mPill.setColor(withAlpha(mFg, 0x33));
                canvas.drawCircle(w / 2f, h / 2f, Math.min(w, h) * 0.45f, mPill);
            }
            Paint.FontMetrics fm = mText.getFontMetrics();
            canvas.drawText(mEmoji, w / 2f, h / 2f - (fm.ascent + fm.descent) / 2f, mText);
        }

        @Override
        protected void drawableStateChanged() {
            super.drawableStateChanged();
            invalidate();
        }
    }

    /** Toolbar button: icon or text chip, highlighted when active. */
    private class ItemView extends View {
        private final Item mItem;
        private final Drawable mIcon;
        private final Paint mPill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mText = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF mRect = new RectF();

        ItemView(Context context, Item item) {
            super(context);
            mItem = item;
            mIcon = item.iconRes != 0
                    ? context.getResources().getDrawable(item.iconRes).mutate() : null;
            mText.setTextAlign(Paint.Align.CENTER);
            mText.setTextSize(dp(15));
            mText.setTypeface(Typeface.DEFAULT_BOLD);
            setContentDescription(item.label);
            setClickable(true);
        }

        int desiredWidth() {
            if (mIcon != null) return dp(46);
            return Math.round(mText.measureText(mItem.label) + dp(28));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            int fg = mItem.active ? mAccent : mFg;
            boolean pressed = isPressed();
            if (mIcon != null) {
                if (mItem.active || pressed) {
                    mPill.setColor(withAlpha(mItem.active ? mAccent : mFg, pressed ? 0x40 : 0x26));
                    float r = Math.min(w, h) * 0.40f;
                    canvas.drawCircle(w / 2f, h / 2f, r, mPill);
                }
                int s = dp(22);
                int l = Math.round((w - s) / 2f), t = Math.round((h - s) / 2f);
                mIcon.setBounds(l, t, l + s, t + s);
                mIcon.setColorFilter(new PorterDuffColorFilter(fg, PorterDuff.Mode.SRC_IN));
                mIcon.draw(canvas);
            } else {
                float ph = Math.min(h - dp(12), dp(32));
                mRect.set(dp(4), (h - ph) / 2f, w - dp(4), (h + ph) / 2f);
                mPill.setColor(withAlpha(mFg, pressed ? 0x33 : 0x1A));
                canvas.drawRoundRect(mRect, ph / 2f, ph / 2f, mPill);
                mText.setColor(fg);
                Paint.FontMetrics fm = mText.getFontMetrics();
                canvas.drawText(mItem.label, w / 2f, h / 2f - (fm.ascent + fm.descent) / 2f, mText);
            }
        }

        @Override
        protected void drawableStateChanged() {
            super.drawableStateChanged();
            invalidate();
        }
    }
}
