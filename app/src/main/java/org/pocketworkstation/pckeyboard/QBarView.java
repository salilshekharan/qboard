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
 * Left: the Q island. At rest it is the round Q button, which flips between
 * word suggestions and the toolbar; a ring around it fills with typing speed.
 * For a moment it stretches into a capsule to say something: the app and
 * kind of field, charging, a copy, caps lock. Touch and hold it for a glance
 * at the time, battery and words typed today.
 * Right: the {@link CandidateView} (suggestions while typing), a
 * context-aware toolbar (settings, autocorrect, paste, media controls, quick
 * text chips, ...) or, with the emoji panel open, the emoji search field.
 * Colours follow the current keyboard theme.
 */
public class QBarView extends LinearLayout {

    /** Receives toolbar actions. */
    public interface Host {
        void onQBarAction(String id);
        /** The Q island was held: show the glance. */
        void onQBarLongPress();
    }

    /** Something the island says for a moment. */
    public static class Notice {
        String title;
        String sub;
        /** One of these draws at the left: an app icon, an emoji, a 24dp vector path, a battery. */
        android.graphics.Bitmap bitmap;
        String emoji;
        String path;
        float battery = -1f;        // 0..1, or -1 for none
        boolean charging;
        long millis = 2600;

        public Notice(String title, String sub) {
            this.title = title;
            this.sub = sub;
        }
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
    private View mQSlot;
    private final Island mIsland = new Island();
    private FrameLayout mContent;
    private CandidateView mCandidates;
    private HorizontalScrollView mToolbarScroll;
    private LinearLayout mToolbar;
    private SearchField mSearchField;
    private boolean mShowingToolbar;
    private boolean mShowingEmoji;
    private boolean mEnabled = true;
    private String mItemsSignature = "";
    private List<Item> mItems = new ArrayList<Item>();
    /** Toolbar item id that draws as moving sound bars (music is playing). */
    public static final String ITEM_EQUALIZER = "equalizer";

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

        // The island draws over this slot (see dispatchDraw), and beyond it when it speaks.
        mQSlot = new View(getContext());
        mQSlot.setContentDescription("Q Bar");
        addView(mQSlot, 0, new LayoutParams(dp(48), LayoutParams.MATCH_PARENT));
        setWillNotDraw(false);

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

        mSearchField = new SearchField(getContext());
        mSearchField.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                if (mHost != null) mHost.onQBarAction("emoji_search");
            }
        });
        mSearchField.setVisibility(GONE);
        mContent.addView(mSearchField, new FrameLayout.LayoutParams(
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
        mQSlot.setVisibility(enabled ? VISIBLE : GONE);
        if (!enabled) {
            mIsland.collapse(false);
            showSuggestions();
        }
        invalidate();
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
        swapTo(mToolbarScroll);
        mIsland.setOn(true);
    }

    public void showSuggestions() {
        mShowingToolbar = false;
        mShowingEmoji = false;
        swapTo(mCandidates);
        mIsland.setOn(false);
        // Suggestions always win the space: the island never covers them.
        mIsland.collapse(true);
    }

    /** Bring one of the bar's three faces forward with a quick rise-and-fade. */
    private void swapTo(View in) {
        View[] faces = { mCandidates, mToolbarScroll, mSearchField };
        for (View v : faces) {
            if (v == in || v == null) continue;
            v.animate().cancel();
            v.setAlpha(1f);
            v.setTranslationY(0f);
            v.setVisibility(v == mCandidates ? INVISIBLE : GONE);
        }
        boolean wasVisible = in.getVisibility() == VISIBLE;
        in.animate().cancel();
        in.setVisibility(VISIBLE);
        if (!wasVisible && isShown()) {
            in.setAlpha(0f);
            in.setTranslationY(dp(6));
            in.animate().alpha(1f).translationY(0f).setDuration(160)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator(1.5f)).start();
        } else {
            in.setAlpha(1f);
            in.setTranslationY(0f);
        }
    }

    /** Let the toolbar buttons arrive one after another (when the user opens it). */
    private void cascadeToolbar() {
        int n = Math.min(mToolbar.getChildCount(), 12);
        for (int i = 0; i < n; i++) {
            View v = mToolbar.getChildAt(i);
            v.animate().cancel();
            v.setAlpha(0f);
            v.setTranslationX(-dp(12));
            v.animate().alpha(1f).translationX(0f).setStartDelay(i * 22L).setDuration(200)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator(1.5f)).start();
        }
    }

    /**
     * With the emoji panel open the bar is its search field: a hint to tap, or
     * the text being searched for while the panel's small keyboard is up.
     */
    public void showEmojiSearch(boolean searching, String query) {
        if (!mEnabled) return;
        mSearchField.set(searching, query);
        if (mShowingEmoji) return;
        mShowingToolbar = true;
        mShowingEmoji = true;
        swapTo(mSearchField);
        mIsland.setOn(true);
    }

    public boolean isShowingEmoji() {
        return mShowingEmoji;
    }

    public void toggle() {
        if (mShowingEmoji) {
            // Q closes the emoji panel and brings the keys back.
            if (mHost != null) mHost.onQBarAction("emoji_close");
        } else if (mShowingToolbar) {
            showSuggestions();
        } else {
            showToolbar();
            cascadeToolbar();
        }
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
        if (mSearchField != null) mSearchField.invalidate();
        invalidate();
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
            // Icons share any spare width evenly; chips keep the width of their text.
            v.setMinimumWidth(v.desiredWidth());
            LayoutParams lp = it.iconRes != 0 || ITEM_EQUALIZER.equals(it.id)
                    ? new LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
                    : new LayoutParams(v.desiredWidth(), LayoutParams.MATCH_PARENT);
            mToolbar.addView(v, lp);
        }
        invalidate();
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

    // ---- the island ----

    /** Say something for a moment. Never over suggestions: they keep the space. */
    public void announce(Notice n) {
        if (!mEnabled || n == null || !mShowingToolbar || !isShown()) return;
        mIsland.show(n);
    }

    /** A key was typed: a ripple, and the ring around Q follows the typing speed. */
    public void keyPulse() {
        if (mEnabled && isShown()) mIsland.pulse();
    }

    /** Words per minute over the last few seconds of typing. */
    public int typingSpeed() {
        return mIsland.speed(android.os.SystemClock.uptimeMillis());
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        super.dispatchDraw(canvas);
        if (mEnabled) mIsland.draw(canvas);
    }

    private boolean mIslandTouch;
    private boolean mIslandHeld;
    private final Runnable mIslandLongPress = new Runnable() {
        public void run() {
            if (!mIslandTouch) return;
            mIslandHeld = true;
            mIsland.pressed = false;
            if (mHost != null) mHost.onQBarLongPress();
        }
    };

    @Override
    public boolean onInterceptTouchEvent(android.view.MotionEvent ev) {
        return mEnabled && ev.getActionMasked() == android.view.MotionEvent.ACTION_DOWN
                && ev.getX() < mIsland.right();
    }

    @Override
    public boolean onTouchEvent(android.view.MotionEvent ev) {
        if (!mEnabled) return super.onTouchEvent(ev);
        switch (ev.getActionMasked()) {
        case android.view.MotionEvent.ACTION_DOWN:
            if (ev.getX() >= mIsland.right()) return false;
            mIslandTouch = true;
            mIslandHeld = false;
            mIsland.pressed = true;
            postDelayed(mIslandLongPress, 420);
            invalidate();
            return true;
        case android.view.MotionEvent.ACTION_MOVE:
            if (mIslandTouch && (ev.getX() > mIsland.right() + dp(16) || ev.getY() < -dp(24)
                    || ev.getY() > getHeight() + dp(24))) {
                endIslandTouch();
            }
            return true;
        case android.view.MotionEvent.ACTION_UP:
            if (mIslandTouch && !mIslandHeld) {
                if (mIsland.isExpanded()) mIsland.collapse(true); else toggle();
            }
            endIslandTouch();
            return true;
        case android.view.MotionEvent.ACTION_CANCEL:
            endIslandTouch();
            return true;
        }
        return super.onTouchEvent(ev);
    }

    private void endIslandTouch() {
        removeCallbacks(mIslandLongPress);
        mIslandTouch = false;
        mIsland.pressed = false;
        invalidate();
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    /**
     * The Q button and what it turns into. Drawn by the bar itself, over its
     * children, so it can stretch across them.
     */
    private final class Island {
        private static final int SPEED_WINDOW_MS = 5000;
        private static final int PULSE_MS = 320;
        private static final float FULL_RING_WPM = 90f;

        private final Paint mFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mLine = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mText = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mBitmap = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
        private final RectF mRect = new RectF();
        private final RectF mArc = new RectF();

        boolean pressed;
        private float mOn;              // 0 = suggestions showing, 1 = toolbar showing
        private boolean mOnTarget;
        private android.animation.ValueAnimator mOnAnim;

        private float mExpand;          // 0 = the round button, 1 = the capsule
        private android.animation.ValueAnimator mExpandAnim;
        private Notice mNotice;
        private String mTitle = "", mSub = "";
        private float mWidth;
        private QUi.Icon mIcon;

        private final long[] mKeyTimes = new long[32];
        private int mKeyNext;
        private float mSpeedShown;
        private long mPulseStart;

        private final Runnable mCollapse = new Runnable() {
            public void run() {
                collapse(true);
            }
        };

        Island() {
            mLine.setStyle(Paint.Style.STROKE);
            mLine.setStrokeCap(Paint.Cap.ROUND);
        }

        boolean isExpanded() {
            return mNotice != null && mExpand > 0.5f;
        }

        /** Right edge of what a touch on the island should hit. */
        float right() {
            float slot = mQSlot != null ? mQSlot.getWidth() : 0;
            return isExpanded() ? Math.max(slot, restLeft() + mWidth + dp(6)) : slot;
        }

        private float restRadius() {
            return Math.min(mQSlot.getWidth(), getHeight()) * 0.36f;
        }

        private float restLeft() {
            return mQSlot.getWidth() / 2f - restRadius();
        }

        private void redraw() {
            invalidate(0, 0, Math.round(Math.max(mQSlot.getWidth() + dp(12), restLeft() + mWidth * 1.1f + dp(8))),
                    getHeight());
        }

        /** Fill with the accent colour (toolbar open) or fade back out. */
        void setOn(boolean on) {
            if (on == mOnTarget && mOnAnim == null) {
                redraw();
                return;
            }
            mOnTarget = on;
            if (mOnAnim != null) mOnAnim.cancel();
            if (!isShown()) {
                mOn = on ? 1f : 0f;
                mOnAnim = null;
                redraw();
                return;
            }
            mOnAnim = android.animation.ValueAnimator.ofFloat(mOn, on ? 1f : 0f);
            mOnAnim.setDuration(200);
            mOnAnim.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
                public void onAnimationUpdate(android.animation.ValueAnimator a) {
                    mOn = (Float) a.getAnimatedValue();
                    redraw();
                }
            });
            mOnAnim.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(android.animation.Animator a) {
                    if (mOnAnim == a) mOnAnim = null;
                }
            });
            mOnAnim.start();
        }

        void show(Notice n) {
            mNotice = n;
            mIcon = n.path != null ? new QUi.Icon(n.path, 0xFFFFFFFF) : null;
            measure();
            removeCallbacks(mCollapse);
            postDelayed(mCollapse, n.millis);
            animateTo(1f, 460, new android.view.animation.OvershootInterpolator(1.4f));
        }

        void collapse(boolean animate) {
            removeCallbacks(mCollapse);
            if (mNotice == null && mExpand == 0f) return;
            if (animate && isShown()) {
                animateTo(0f, 260, QUi.EASE);
            } else {
                if (mExpandAnim != null) mExpandAnim.cancel();
                setExpand(0f);
                mNotice = null;
            }
        }

        private void animateTo(final float to, long ms, android.animation.TimeInterpolator curve) {
            if (mExpandAnim != null) mExpandAnim.cancel();
            mExpandAnim = android.animation.ValueAnimator.ofFloat(mExpand, to);
            mExpandAnim.setDuration(ms);
            mExpandAnim.setInterpolator(curve);
            mExpandAnim.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
                public void onAnimationUpdate(android.animation.ValueAnimator a) {
                    setExpand((Float) a.getAnimatedValue());
                }
            });
            mExpandAnim.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(android.animation.Animator a) {
                    if (mExpandAnim != a) return;
                    mExpandAnim = null;
                    if (to == 0f) mNotice = null;
                }
            });
            mExpandAnim.start();
        }

        private void setExpand(float e) {
            mExpand = e;
            // What is behind steps back while the island speaks.
            if (mContent != null) mContent.setAlpha(1f - 0.88f * Math.max(0f, Math.min(1f, e)));
            redraw();
        }

        /** Fit the words into the bar: shorten the detail first, then the title. */
        private void measure() {
            float fixed = dp(7) + dp(22) + dp(8) + dp(15);
            float max = getWidth() - 2 * restLeft();
            float room = max - fixed;
            mText.setTypeface(QUi.MEDIUM);
            mText.setTextSize(dp(13.5f));
            mTitle = mNotice.title == null ? "" : mNotice.title;
            mSub = mNotice.sub == null ? "" : mNotice.sub;
            float gap = mSub.length() > 0 && mTitle.length() > 0 ? dp(7) : 0;
            float tw = mText.measureText(mTitle);
            mText.setTypeface(Typeface.DEFAULT);
            mText.setTextSize(dp(13));
            float sw = mText.measureText(mSub);
            if (tw + gap + sw > room) {
                float subRoom = room - tw - gap;
                if (subRoom > dp(48)) {
                    mSub = android.text.TextUtils.ellipsize(mSub, new android.text.TextPaint(mText),
                            subRoom, android.text.TextUtils.TruncateAt.END).toString();
                    sw = mText.measureText(mSub);
                } else {
                    mSub = "";
                    sw = gap = 0;
                    mText.setTypeface(QUi.MEDIUM);
                    mText.setTextSize(dp(13.5f));
                    mTitle = android.text.TextUtils.ellipsize(mTitle, new android.text.TextPaint(mText),
                            room, android.text.TextUtils.TruncateAt.END).toString();
                    tw = mText.measureText(mTitle);
                }
            }
            mWidth = Math.min(max, fixed + tw + gap + sw);
        }

        void pulse() {
            long now = android.os.SystemClock.uptimeMillis();
            mKeyTimes[mKeyNext] = now;
            mKeyNext = (mKeyNext + 1) % mKeyTimes.length;
            mPulseStart = now;
            redraw();
        }

        /** Words per minute, counting five keys as a word. */
        int speed(long now) {
            int keys = 0;
            long first = now;
            for (long t : mKeyTimes) {
                if (t > 0 && now - t <= SPEED_WINDOW_MS) {
                    keys++;
                    first = Math.min(first, t);
                }
            }
            if (keys < 4) return 0;
            // Measure over the time actually spent typing, at least two seconds.
            float seconds = Math.max(2000, now - first) / 1000f;
            return Math.round(keys / 5f * 60f / seconds);
        }

        private int islandColor() {
            return QTheme.luminance(mBg) < 0.5
                    ? QUi.mix(mBg | 0xFF000000, 0xFFFFFFFF, 0.2f) : 0xFF17171B;
        }

        void draw(Canvas canvas) {
            float slot = mQSlot.getWidth(), h = getHeight();
            if (slot == 0 || h == 0) return;
            final long now = android.os.SystemClock.uptimeMillis();
            float cx = slot / 2f, cy = h / 2f;
            float e = Math.max(0f, mExpand);
            float ec = Math.min(1f, e);
            float swell = (float) Math.sin(Math.PI * mOn) * 0.07f;
            float r = Math.min(slot, h) * (0.36f + swell) * (pressed ? 0.93f : 1f);
            boolean again = false;

            if (ec < 1f) {
                // A ripple for each key.
                float t = (now - mPulseStart) / (float) PULSE_MS;
                if (mPulseStart > 0 && t < 1f) {
                    mLine.setStrokeWidth(dp(1.5f));
                    mLine.setColor(withAlpha(mAccent, Math.round(0x70 * (1f - t) * (1f - ec))));
                    canvas.drawCircle(cx, cy, r + dp(1.5f) + dp(6) * t, mLine);
                    again = true;
                }
                // The ring fills with typing speed and drains when typing stops.
                float target = Math.min(1f, speed(now) / FULL_RING_WPM);
                mSpeedShown += (target - mSpeedShown) * 0.22f;
                if (Math.abs(target - mSpeedShown) < 0.004f) mSpeedShown = target;
                if (mSpeedShown > 0.004f) {
                    mLine.setStrokeWidth(dp(2.2f));
                    mLine.setColor(withAlpha(mAccent, Math.round(255 * (1f - ec))));
                    float rr = r + dp(2.6f);
                    mArc.set(cx - rr, cy - rr, cx + rr, cy + rr);
                    canvas.drawArc(mArc, -90f, 360f * mSpeedShown, false, mLine);
                }
                if (target > 0f || mSpeedShown > 0f) again = true;
            }

            float capH = lerp(2 * r, Math.min(h - dp(8), dp(34)), ec);
            float w = lerp(2 * r, mWidth, e);
            float left = cx - r;
            mRect.set(left, cy - capH / 2f, left + w, cy + capH / 2f);
            int rest = QUi.mix(withAlpha(mFg, 0x1F), mAccent, mOn);
            mFill.setColor(QUi.mix(rest, islandColor(), ec));
            canvas.drawRoundRect(mRect, capH / 2f, capH / 2f, mFill);
            if (ec > 0f) {
                mLine.setStrokeWidth(dp(1f));
                mLine.setColor(withAlpha(mAccent, Math.round(0x8C * ec)));
                canvas.drawRoundRect(mRect, capH / 2f, capH / 2f, mLine);
            }

            if (ec < 0.5f) {
                mText.setTextAlign(Paint.Align.CENTER);
                mText.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
                int color = QUi.mix(mFg, contrastOn(mAccent), mOn);
                mText.setColor(withAlpha(color, Math.round(255 * (1f - ec * 2f))));
                mText.setTextSize(r * 1.25f);
                Paint.FontMetrics fm = mText.getFontMetrics();
                canvas.drawText("Q", cx, cy - (fm.ascent + fm.descent) / 2f, mText);
            }
            if (ec > 0.35f && mNotice != null) {
                int a = Math.round(255 * Math.min(1f, (ec - 0.35f) / 0.5f));
                canvas.save();
                canvas.clipRect(mRect);
                float x = left + dp(7);
                if (drawNoticeIcon(canvas, x, cy, dp(22), a, now)) again = true;
                x += dp(22) + dp(8);
                mText.setTextAlign(Paint.Align.LEFT);
                mText.setTypeface(QUi.MEDIUM);
                mText.setTextSize(dp(13.5f));
                mText.setColor(withAlpha(0xFFFFFFFF, a));
                Paint.FontMetrics fm = mText.getFontMetrics();
                float base = cy - (fm.ascent + fm.descent) / 2f;
                canvas.drawText(mTitle, x, base, mText);
                if (mSub.length() > 0) {
                    x += mText.measureText(mTitle) + (mTitle.length() > 0 ? dp(7) : 0);
                    mText.setTypeface(Typeface.DEFAULT);
                    mText.setTextSize(dp(13));
                    mText.setColor(withAlpha(0xFFFFFFFF, a * 0xB8 / 255));
                    canvas.drawText(mSub, x, base, mText);
                }
                canvas.restore();
            }
            if (again) postInvalidateDelayed(16, 0, 0, Math.round(right() + dp(16)), getHeight());
        }

        /** Returns true while the icon is moving and wants another frame. */
        private boolean drawNoticeIcon(Canvas canvas, float x, float cy, float size, int a, long now) {
            Notice n = mNotice;
            if (n.battery >= 0f) {
                float bw = size, bh = size * 0.5f, top = cy - bh / 2f;
                mLine.setStrokeWidth(dp(1.3f));
                mLine.setColor(withAlpha(0xFFFFFFFF, a * 0xB0 / 255));
                mArc.set(x, top, x + bw - dp(2.5f), top + bh);
                canvas.drawRoundRect(mArc, dp(3), dp(3), mLine);
                mFill.setColor(withAlpha(0xFFFFFFFF, a * 0xB0 / 255));
                mArc.set(x + bw - dp(1.8f), cy - bh * 0.2f, x + bw, cy + bh * 0.2f);
                canvas.drawRoundRect(mArc, dp(1), dp(1), mFill);
                float level = n.battery;
                if (n.charging) {
                    // The charge runs up from empty to the real level, again and again.
                    float t = (now % 1600) / 1600f;
                    level *= Math.min(1f, t * 1.5f);
                }
                float inner = bw - dp(2.5f) - dp(3.4f);
                mFill.setColor(withAlpha(n.battery <= 0.2f && !n.charging ? 0xFFFF453A : 0xFF34C759, a));
                mArc.set(x + dp(1.7f), top + dp(1.7f), x + dp(1.7f) + Math.max(dp(1.5f), inner * level),
                        top + bh - dp(1.7f));
                canvas.drawRoundRect(mArc, dp(1.6f), dp(1.6f), mFill);
                return n.charging;
            }
            if (n.bitmap != null) {
                mBitmap.setAlpha(a);
                mArc.set(x, cy - size / 2f, x + size, cy + size / 2f);
                canvas.drawBitmap(n.bitmap, null, mArc, mBitmap);
            } else if (n.emoji != null) {
                mText.setTextAlign(Paint.Align.CENTER);
                mText.setTypeface(Typeface.DEFAULT);
                mText.setTextSize(size * 0.8f);
                mText.setColor(withAlpha(0xFFFFFFFF, a));
                Paint.FontMetrics fm = mText.getFontMetrics();
                canvas.drawText(n.emoji, x + size / 2f, cy - (fm.ascent + fm.descent) / 2f, mText);
            } else if (mIcon != null) {
                float s = size * 0.86f;
                mIcon.setColor(withAlpha(0xFFFFFFFF, a));
                mIcon.setBounds(Math.round(x + (size - s) / 2f), Math.round(cy - s / 2f),
                        Math.round(x + (size + s) / 2f), Math.round(cy + s / 2f));
                mIcon.draw(canvas);
            }
            return false;
        }
    }

    /** The emoji search field: a hint to tap, or what is being searched for. */
    private class SearchField extends View {
        private static final String ICON = "M15.5,14h-0.79l-0.28,-0.27C15.41,12.59 16,11.11 16,9.5 16,5.91 13.09,3 9.5,3S3,5.91 3,9.5 5.91,16 9.5,16c1.61,0 3.09,-0.59 4.23,-1.57l0.27,0.28v0.79l5,4.99L20.49,19l-4.99,-5zM9.5,14C7.01,14 5,11.99 5,9.5S7.01,5 9.5,5 14,7.01 14,9.5 11.99,14 9.5,14z";
        private final Paint mPill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mText = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF mRect = new RectF();
        private final QUi.Icon mIcon = new QUi.Icon(ICON, 0);
        private boolean mSearching;
        private String mQuery = "";

        SearchField(Context context) {
            super(context);
            mText.setTextSize(dp(15));
            setContentDescription("Search emoji");
            setClickable(true);
        }

        void set(boolean searching, String query) {
            mSearching = searching;
            mQuery = query == null ? "" : query;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            float ph = Math.min(h - dp(10), dp(34));
            mRect.set(dp(2), (h - ph) / 2f, w - dp(10), (h + ph) / 2f);
            mPill.setColor(withAlpha(mFg, isPressed() ? 0x2E : 0x1A));
            canvas.drawRoundRect(mRect, ph / 2f, ph / 2f, mPill);
            if (mSearching) {
                mPill.setStyle(Paint.Style.STROKE);
                mPill.setStrokeWidth(dp(1.5f));
                mPill.setColor(mAccent);
                canvas.drawRoundRect(mRect, ph / 2f, ph / 2f, mPill);
                mPill.setStyle(Paint.Style.FILL);
            }
            int s = dp(19);
            int ix = Math.round(mRect.left + dp(11)), iy = Math.round((h - s) / 2f);
            mIcon.setColor(withAlpha(mFg, 0x99));
            mIcon.setBounds(ix, iy, ix + s, iy + s);
            mIcon.draw(canvas);
            float x = ix + s + dp(8);
            Paint.FontMetrics fm = mText.getFontMetrics();
            float base = h / 2f - (fm.ascent + fm.descent) / 2f;
            boolean hint = mQuery.length() == 0;
            mText.setColor(hint ? withAlpha(mFg, 0x8C) : mFg);
            String text = hint ? (mSearching ? "Type a word: happy, heart, pizza" : "Search emoji") : mQuery;
            canvas.drawText(text, x, base, mText);
            if (mSearching) {
                // A caret that blinks, as in any text field.
                if (android.os.SystemClock.uptimeMillis() % 1000 < 550) {
                    float cx = hint ? x - dp(1.5f) : x + mText.measureText(mQuery) + dp(2);
                    mPill.setColor(mAccent);
                    canvas.drawRect(cx, h / 2f - dp(9), cx + dp(1.7f), h / 2f + dp(9), mPill);
                }
                postInvalidateDelayed(120);
            }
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
            if (ITEM_EQUALIZER.equals(mItem.id)) return dp(34);
            if (mIcon != null) return dp(46);
            return Math.round(mText.measureText(mItem.label) + dp(28));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            int fg = mItem.active ? mAccent : mFg;
            boolean pressed = isPressed();
            if (ITEM_EQUALIZER.equals(mItem.id)) {
                // Sound bars that move while music plays.
                long now = android.os.SystemClock.uptimeMillis();
                float bw = dp(3), gap = dp(2.5f), max = dp(16);
                float x = w / 2f - (4 * bw + 3 * gap) / 2f;
                mPill.setColor(mAccent);
                for (int i = 0; i < 4; i++) {
                    double phase = now / (210.0 + 47 * i) + i * 1.7;
                    float bh = max * (0.28f + 0.72f * (float) Math.abs(Math.sin(phase)));
                    mRect.set(x, h / 2f + max / 2f - bh, x + bw, h / 2f + max / 2f);
                    canvas.drawRoundRect(mRect, bw / 2f, bw / 2f, mPill);
                    x += bw + gap;
                }
                if (isShown()) postInvalidateDelayed(50);
            } else if (mIcon != null) {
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
