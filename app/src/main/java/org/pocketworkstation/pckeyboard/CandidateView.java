/*
 * Copyright (C) 2008 The Android Open Source Project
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

// Modified for Qboard (2026); see NOTICE.
package org.pocketworkstation.pckeyboard;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Paint.Align;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Build;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup.LayoutParams;
import android.widget.PopupWindow;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The word suggestions in the Q Bar.
 *
 * A few short words share the bar in equal slots, like a modern phone
 * keyboard; longer lists scroll sideways. The word that the space bar will
 * insert sits in a tinted pill, and the word under the finger is highlighted.
 */
public class CandidateView extends View {

    private static final int NONE = -1;
    private static final int MAX_SUGGESTIONS = 32;
    /** Up to this many words are laid out in equal slots when they fit. */
    private static final int MAX_SLOTS = 3;

    private LatinIME mService;
    private final ArrayList<CharSequence> mSuggestions = new ArrayList<CharSequence>();
    private boolean mShowingCompletions;
    private boolean mTypedWordValid;
    private boolean mHaveMinimalSuggestion;

    // A prompt takes over the bar: "add this word" after the user keeps a
    // word Qboard doesn't know, or "remove this word" after a long press.
    private static final int PROMPT_NONE = 0;
    private static final int PROMPT_ADD = 1;
    private static final int PROMPT_REMOVE = 2;
    private static final int COLOR_DANGER = 0xFFE5484D;
    private int mPrompt = PROMPT_NONE;
    private boolean mPromptDone;        // showing the confirmation tick
    private boolean mPromptOwnsList;    // the word list was replaced for the prompt
    private boolean mPromptPressed;
    private String mPromptWord = "";
    private float mPromptSplit;
    private float mFx = 1f;
    private ValueAnimator mFxAnim;
    private boolean mSwallowGesture;
    private boolean mTypedAddable;
    private final Paint mStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint mEllipsizePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);

    private final TextView mPreviewText;
    private final PopupWindow mPreviewPopup;
    private int mCurrentWordIndex = NONE;

    private final int[] mWordWidth = new int[MAX_SUGGESTIONS];
    private final int[] mWordX = new int[MAX_SUGGESTIONS];
    private int mTotalWidth;
    private int mLaidOutWidth = -1;
    private int mPrimaryIndex = NONE;

    private int mColorNormal;
    private int mColorRecommended;
    private int mColorOther;
    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mShape = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF mRect = new RectF();
    private final float mDensity;
    private final int mMinTouchableWidth;
    private final int mWordPadding;

    private int mPressedIndex = NONE;
    private boolean mScrolled;
    private final GestureDetector mGestureDetector;

    public CandidateView(Context context, AttributeSet attrs) {
        super(context, attrs);
        Resources res = context.getResources();
        mDensity = res.getDisplayMetrics().density;

        LayoutInflater inflate =
            (LayoutInflater) context.getSystemService(Context.LAYOUT_INFLATER_SERVICE);
        mPreviewPopup = new PopupWindow(context);
        mPreviewText = (TextView) inflate.inflate(R.layout.candidate_preview, null);
        mPreviewPopup.setWindowLayoutMode(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        mPreviewPopup.setContentView(mPreviewText);
        mPreviewPopup.setBackgroundDrawable(null);
        mPreviewPopup.setAnimationStyle(R.style.KeyPreviewAnimation);
        // Enable clipping for Android P, keep disabled for older versions.
        mPreviewPopup.setClippingEnabled(Build.VERSION.SDK_INT >= 28);

        mColorNormal = res.getColor(R.color.candidate_normal);
        mColorRecommended = res.getColor(R.color.candidate_recommended);
        mColorOther = res.getColor(R.color.candidate_other);
        mStroke.setStyle(Paint.Style.STROKE);
        mStroke.setStrokeCap(Paint.Cap.ROUND);

        // Sized in dp, not sp: the bar has a fixed height, so the text must not
        // outgrow it when the system font is set large. The user's own
        // "suggestion text size" setting still scales it.
        mPaint.setTextSize(17.5f * mDensity * LatinIME.sKeyboardSettings.candidateScalePref);
        mPaint.setTextAlign(Align.CENTER);
        mMinTouchableWidth = (int) res.getDimension(R.dimen.candidate_min_touchable_width);
        mWordPadding = Math.round(14 * mDensity);

        mGestureDetector = new GestureDetector(context, new StripGestureListener(mMinTouchableWidth));
        setWillNotDraw(false);
        setHorizontalScrollBarEnabled(false);
        setVerticalScrollBarEnabled(false);
    }

    private class StripGestureListener extends GestureDetector.SimpleOnGestureListener {
        private final int mTouchSlopSquare;

        StripGestureListener(int touchSlop) {
            // Slightly reluctant to scroll to be able to easily choose the suggestion
            mTouchSlopSquare = touchSlop * touchSlop;
        }

        @Override
        public void onLongPress(MotionEvent me) {
            if (mPrompt == PROMPT_NONE && !mScrolled && !mShowingCompletions) {
                onWordLongPress(wordAt((int) me.getX()));
            }
        }

        @Override
        public boolean onDown(MotionEvent e) {
            mScrolled = false;
            return false;
        }

        @Override
        public boolean onScroll(MotionEvent e1, MotionEvent e2, float distanceX, float distanceY) {
            if (e1 == null || e2 == null) return false;
            if (!mScrolled) {
                final int deltaX = (int) (e2.getX() - e1.getX());
                final int deltaY = (int) (e2.getY() - e1.getY());
                if (deltaX * deltaX + deltaY * deltaY < mTouchSlopSquare) return true;
                mScrolled = true;
                mPressedIndex = NONE;
            }
            int max = Math.max(0, mTotalWidth - getWidth());
            int scrollX = Math.max(0, Math.min(max, getScrollX() + (int) distanceX));
            scrollTo(scrollX, getScrollY());
            hidePreview();
            invalidate();
            return true;
        }
    }

    /** A connection back to the service to communicate with the text field. */
    public void setService(LatinIME listener) {
        mService = listener;
    }

    @Override
    public int computeHorizontalScrollRange() {
        return mTotalWidth;
    }

    // ---- layout ----

    private boolean isPrimary(int i, int count) {
        if (!mHaveMinimalSuggestion || mPrompt != PROMPT_NONE) return false;
        return (i == 1 && !mTypedWordValid) || (i == 0 && mTypedWordValid);
    }

    /** Work out where each word goes for the current width. */
    private void layoutWords() {
        final int count = mSuggestions.size();
        final int width = getWidth();
        mLaidOutWidth = width;
        mPrimaryIndex = NONE;
        int total = 0;
        for (int i = 0; i < count; i++) {
            CharSequence s = mSuggestions.get(i);
            if (s == null) {
                mWordWidth[i] = 0;
                continue;
            }
            boolean primary = isPrimary(i, count);
            if (primary) mPrimaryIndex = i;
            mPaint.setTypeface(primary ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            int w = (int) mPaint.measureText(s, 0, s.length()) + 2 * mWordPadding;
            if (i == 0 && mTypedAddable) w += Math.round(14 * mDensity);
            mWordWidth[i] = Math.max(mMinTouchableWidth, w);
            total += mWordWidth[i];
        }
        mPaint.setTypeface(Typeface.DEFAULT);
        if (count > 0 && width > 0 && total <= width) {
            if (count <= MAX_SLOTS && fitsInSlots(count, width / count)) {
                // Equal slots: each word gets the same generous tap target.
                for (int i = 0; i < count; i++) mWordWidth[i] = width / count;
            } else {
                // Share the spare room so the words fill the bar.
                int extra = (width - total) / count;
                for (int i = 0; i < count; i++) mWordWidth[i] += extra;
            }
        }
        int x = 0;
        for (int i = 0; i < count; i++) {
            mWordX[i] = x;
            x += mWordWidth[i];
        }
        mTotalWidth = x;
        if (mService != null) mService.onAutoCompletionStateChanged(mPrimaryIndex != NONE);
    }

    private boolean fitsInSlots(int count, int slot) {
        for (int i = 0; i < count; i++) {
            if (mWordWidth[i] > slot) return false;
        }
        return true;
    }

    /** Index of the word at view coordinate x, or NONE. */
    private int wordAt(int x) {
        int sx = x + getScrollX();
        for (int i = 0; i < mSuggestions.size(); i++) {
            if (mWordWidth[i] > 0 && sx >= mWordX[i] && sx < mWordX[i] + mWordWidth[i]) return i;
        }
        return NONE;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        layoutWords();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (mLaidOutWidth != getWidth()) layoutWords();
        if (mPrompt != PROMPT_NONE) {
            drawPrompt(canvas);
            return;
        }
        final int count = mSuggestions.size();
        final int height = getHeight();
        final Paint paint = mPaint;
        Paint.FontMetrics fm = paint.getFontMetrics();
        final float baseline = height / 2f - (fm.ascent + fm.descent) / 2f;
        final float pillH = Math.min(height - 10 * mDensity, 32 * mDensity);
        final float pillTop = (height - pillH) / 2f;
        final float pillInset = 5 * mDensity;

        for (int i = 0; i < count; i++) {
            CharSequence suggestion = mSuggestions.get(i);
            if (suggestion == null) continue;
            final int x = mWordX[i];
            final int w = mWordWidth[i];
            final boolean primary = i == mPrimaryIndex;
            final boolean pressed = i == mPressedIndex && !mScrolled;

            if (primary || pressed) {
                int tint = primary ? mColorRecommended : mColorNormal;
                int alpha = pressed ? (primary ? 0x55 : 0x2E) : 0x2B;
                mShape.setColor((tint & 0x00FFFFFF) | (alpha << 24));
                mRect.set(x + pillInset, pillTop, x + w - pillInset, pillTop + pillH);
                canvas.drawRoundRect(mRect, pillH / 2f, pillH / 2f, mShape);
            }

            if (primary) {
                paint.setTypeface(Typeface.DEFAULT_BOLD);
                paint.setColor(mColorRecommended);
            } else {
                paint.setTypeface(Typeface.DEFAULT);
                paint.setColor(mColorOther);
            }
            canvas.drawText(suggestion, 0, suggestion.length(), x + w / 2f, baseline, paint);
            if (i == 0 && mTypedAddable && !mShowingCompletions) {
                // A small "+" says: tap to keep this word, then add it.
                float tw = paint.measureText(suggestion, 0, suggestion.length());
                float size = paint.getTextSize();
                float mark = ADD_MARK_DP * mDensity;
                drawAddMark(canvas, Math.min(x + w - 4 * mDensity - mark / 2f,
                        x + w / 2f + tw / 2f + 4 * mDensity + mark / 2f),
                        baseline - size * 0.62f, mark, 255);
            }

            // A hairline between plain neighbours; pills speak for themselves.
            boolean nextTinted = i + 1 == mPrimaryIndex || (i + 1 == mPressedIndex && !mScrolled);
            if (i < count - 1 && !primary && !pressed && !nextTinted) {
                mShape.setColor((mColorNormal & 0x00FFFFFF) | 0x24000000);
                float lineH = height * 0.36f;
                canvas.drawRect(x + w - mDensity / 2f, (height - lineH) / 2f,
                        x + w + mDensity / 2f, (height + lineH) / 2f, mShape);
            }
        }
        paint.setTypeface(Typeface.DEFAULT);
    }

    /** QYN: follow the keyboard theme (Q Bar). */
    public void setThemeColors(int normal, int recommended, int other) {
        mColorNormal = normal;
        mColorRecommended = recommended;
        mColorOther = (other & 0x00FFFFFF) | 0xD0000000;
        invalidate();
    }

    public void setSuggestions(List<CharSequence> suggestions, boolean completions,
            boolean typedWordValid, boolean haveMinimalSuggestion) {
        clear();
        if (suggestions != null) {
            int insertCount = Math.min(suggestions.size(), MAX_SUGGESTIONS);
            for (CharSequence suggestion : suggestions) {
                mSuggestions.add(suggestion);
                if (--insertCount == 0)
                    break;
            }
        }
        mShowingCompletions = completions;
        mTypedWordValid = typedWordValid;
        mHaveMinimalSuggestion = haveMinimalSuggestion;
        scrollTo(0, getScrollY());
        layoutWords();
        invalidate();
    }

    /** True while a prompt or its confirmation has the bar. */
    public boolean isShowingAddToDictionaryHint() {
        return mPrompt != PROMPT_NONE;
    }

    /** Offer to keep the word the user just chose to leave uncorrected. */
    public void showAddToDictionaryHint(CharSequence word) {
        showAddToDictionaryHint(word, false);
    }

    /**
     * The "+ Add" offer for a word or address (typed, picked or copied).
     * expires: put it away by itself if the user doesn't answer.
     */
    public void showAddToDictionaryHint(CharSequence word, boolean expires) {
        ArrayList<CharSequence> suggestions = new ArrayList<CharSequence>();
        suggestions.add(word);
        suggestions.add(getContext().getString(R.string.q_word_add));
        setSuggestions(suggestions, false, false, false);
        beginPrompt(PROMPT_ADD, word, true);
        if (expires) postDelayed(mPromptTimeout, PROMPT_TIMEOUT_MS);
    }

    /**
     * Put any prompt away. Returns true only if it was the unanswered "add
     * this word" offer, which the caller treats as "the user changed their mind".
     */
    public boolean dismissAddToDictionaryHint() {
        if (mPrompt == PROMPT_NONE) return false;
        boolean offer = mPrompt == PROMPT_ADD && !mPromptDone && mPromptOwnsList;
        if (mPromptOwnsList) {
            clear();
        } else {
            cancelPrompt();
        }
        return offer;
    }

    // ---- "add this word" / "remove this word" prompts ----

    /** Tells the bar that the typed word (first in the list) can be kept with a tap. */
    public void setTypedWordAddable(boolean addable) {
        if (mTypedAddable != addable) {
            mTypedAddable = addable;
            layoutWords();   // the "+" needs a little room
            invalidate();
        }
    }

    private void beginPrompt(int kind, CharSequence word, boolean ownsList) {
        removeCallbacks(mPromptTimeout);
        removeCallbacks(mPromptRelease);
        mPrompt = kind;
        mPromptDone = false;
        mPromptOwnsList = ownsList;
        mPromptPressed = false;
        mPromptWord = word.toString();
        mPressedIndex = NONE;
        hidePreview();
        animateFx(200);
        if (kind == PROMPT_REMOVE) postDelayed(mPromptTimeout, PROMPT_TIMEOUT_MS);
        invalidate();
    }

    /** The user confirmed: show the tick, then hand the bar back. */
    private void finishPrompt() {
        removeCallbacks(mPromptTimeout);
        mPromptDone = true;
        mPromptPressed = false;
        animateFx(420);
        postDelayed(mPromptRelease, 1100);
        invalidate();
    }

    /** Drop the prompt without doing anything; the words come back. */
    private void cancelPrompt() {
        removeCallbacks(mPromptTimeout);
        removeCallbacks(mPromptRelease);
        if (mFxAnim != null) mFxAnim.cancel();
        mPrompt = PROMPT_NONE;
        mPromptDone = false;
        mPromptPressed = false;
        invalidate();
    }

    /** How long an unanswered offer stays (remove, or an add that expires). */
    private static final long PROMPT_TIMEOUT_MS = 6000;

    private final Runnable mPromptTimeout = new Runnable() {
        public void run() {
            if (mPrompt == PROMPT_NONE || mPromptDone) return;
            if (mPromptOwnsList) {
                clear();
                if (mService != null) mService.onStripReleased();
            } else {
                cancelPrompt();
            }
        }
    };

    private final Runnable mPromptRelease = new Runnable() {
        public void run() {
            if (mPrompt == PROMPT_NONE) return;
            if (mPromptOwnsList) {
                clear();
            } else {
                cancelPrompt();
            }
            if (mService != null) mService.onStripReleased();
        }
    };

    private void animateFx(long duration) {
        if (mFxAnim != null) mFxAnim.cancel();
        if (!isShown()) {
            mFx = 1f;
            return;
        }
        mFx = 0f;
        mFxAnim = ValueAnimator.ofFloat(0f, 1f);
        mFxAnim.setDuration(duration);
        mFxAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            public void onAnimationUpdate(ValueAnimator a) {
                mFx = (Float) a.getAnimatedValue();
                invalidate();
            }
        });
        mFxAnim.start();
    }

    private CharSequence fit(CharSequence text, float max) {
        if (mPaint.measureText(text, 0, text.length()) <= max) return text;
        mEllipsizePaint.set(mPaint);
        return TextUtils.ellipsize(text, mEllipsizePaint, Math.max(max, 1f), TextUtils.TruncateAt.END);
    }

    private static int withAlpha(int color, float alpha) {
        int a = Math.max(0, Math.min(255, Math.round(alpha)));
        return (color & 0x00FFFFFF) | (a << 24);
    }

    /** Size of the "+" that marks a word Qboard can keep. */
    private static final float ADD_MARK_DP = 9f;

    /**
     * The "+" for keeping a word, in the theme's accent (blue by default).
     * Every add-word view draws it through here, so it looks the same and
     * changes in one place.
     */
    private void drawAddMark(Canvas canvas, float cx, float cy, float size, float alpha) {
        final float r = size / 2f;
        mStroke.setColor(withAlpha(mColorRecommended, alpha));
        mStroke.setStrokeWidth(Math.max(1.5f * mDensity, size * 0.2f));
        canvas.drawLine(cx - r, cy, cx + r, cy, mStroke);
        canvas.drawLine(cx, cy - r, cx, cy + r, mStroke);
    }

    private static int contrastOn(int color) {
        int r = (color >> 16) & 0xFF, g = (color >> 8) & 0xFF, b = color & 0xFF;
        return (r * 299 + g * 587 + b * 114) / 1000 > 160 ? 0xFF111111 : 0xFFFFFFFF;
    }

    private void drawPrompt(Canvas canvas) {
        final int w = getWidth(), h = getHeight();
        final Paint p = mPaint;
        final boolean add = mPrompt == PROMPT_ADD;
        final int accent = add ? mColorRecommended : COLOR_DANGER;
        final Resources res = getContext().getResources();
        final String quoted = "\u201C" + mPromptWord + "\u201D";
        final float pillH = Math.min(h - 10 * mDensity, 32 * mDensity);
        final float pillTop = (h - pillH) / 2f;
        final float t = mFx;

        p.setTypeface(Typeface.DEFAULT_BOLD);
        Paint.FontMetrics fm = p.getFontMetrics();
        final float baseline = h / 2f - (fm.ascent + fm.descent) / 2f;

        if (mPromptDone) {
            // One pill in the middle: a tick that draws itself, then the word.
            final float icon = 15 * mDensity, gap = 8 * mDensity, inner = 16 * mDensity;
            CharSequence text = fit(res.getString(add ? R.string.q_word_added
                    : R.string.q_word_removed, quoted), w - 2 * inner - icon - gap - 16 * mDensity);
            final float tw = p.measureText(text, 0, text.length());
            final float pw = tw + icon + gap + 2 * inner;
            // Spring: overshoot a little, then settle.
            final float s = t < 1f ? (float) (1 - Math.pow(1 - t, 3) * Math.cos(t * Math.PI * 1.5)) : 1f;
            final float scale = 0.86f + 0.14f * s;
            final float fade = Math.min(1f, t * 4f);
            canvas.save();
            canvas.scale(scale, scale, w / 2f, h / 2f);
            final float left = (w - pw) / 2f;
            mRect.set(left, pillTop, left + pw, pillTop + pillH);
            final int fg;
            if (add) {
                mShape.setColor(withAlpha(accent, 255 * fade));
                fg = contrastOn(accent);
            } else {
                mShape.setColor(withAlpha(mColorNormal, 0x2E * fade));
                fg = mColorNormal;
            }
            canvas.drawRoundRect(mRect, pillH / 2f, pillH / 2f, mShape);

            // Tick, drawn in two strokes as the animation runs.
            final float ix = left + inner, iy = h / 2f - icon / 2f;
            final float x0 = ix + icon * 0.04f, y0 = iy + icon * 0.54f;
            final float x1 = ix + icon * 0.38f, y1 = iy + icon * 0.86f;
            final float x2 = ix + icon * 0.98f, y2 = iy + icon * 0.18f;
            final float tick = Math.max(0f, Math.min(1f, (t - 0.12f) / 0.55f));
            mStroke.setColor(withAlpha(fg, 255 * fade));
            mStroke.setStrokeWidth(2.2f * mDensity);
            final float a = Math.min(1f, tick / 0.4f);
            canvas.drawLine(x0, y0, x0 + (x1 - x0) * a, y0 + (y1 - y0) * a, mStroke);
            if (tick > 0.4f) {
                final float b = (tick - 0.4f) / 0.6f;
                canvas.drawLine(x1, y1, x1 + (x2 - x1) * b, y1 + (y2 - y1) * b, mStroke);
            }
            p.setColor(withAlpha(fg, 255 * fade));
            canvas.drawText(text, 0, text.length(), left + inner + icon + gap + tw / 2f, baseline, p);
            canvas.restore();
        } else {
            // Left: the word (or Cancel). Right: the action, in a tinted pill
            // that rises into place.
            final float dy = (1 - t) * 8 * mDensity;
            final float split = Math.round(w * 0.34f);
            mPromptSplit = split;
            p.setTypeface(Typeface.DEFAULT);
            p.setColor(withAlpha(add ? mColorNormal : mColorOther, 255 * t));
            CharSequence leftText = fit(add ? mPromptWord : res.getString(R.string.q_cancel),
                    split - 16 * mDensity);
            canvas.drawText(leftText, 0, leftText.length(), split / 2f, baseline, p);

            mRect.set(split, pillTop + dy, w - 6 * mDensity, pillTop + pillH + dy);
            mShape.setColor(withAlpha(accent, (mPromptPressed ? 0x66 : 0x2E) * t));
            canvas.drawRoundRect(mRect, pillH / 2f, pillH / 2f, mShape);
            p.setTypeface(Typeface.DEFAULT_BOLD);
            p.setColor(withAlpha(accent, 255 * t));
            if (add) {
                // The same "+" the typed word wears, then the label.
                final float mark = ADD_MARK_DP * mDensity, gap = 8 * mDensity;
                CharSequence label = fit(res.getString(R.string.q_word_add),
                        mRect.width() - 24 * mDensity - mark - gap);
                final float lw = p.measureText(label, 0, label.length());
                final float start = mRect.centerX() - (mark + gap + lw) / 2f;
                drawAddMark(canvas, start + mark / 2f, h / 2f + dy, mark, 255 * t);
                canvas.drawText(label, 0, label.length(), start + mark + gap + lw / 2f,
                        baseline + dy, p);
            } else {
                CharSequence label = fit(res.getString(R.string.q_word_remove, quoted),
                        mRect.width() - 24 * mDensity);
                canvas.drawText(label, 0, label.length(), mRect.centerX(), baseline + dy, p);
            }
        }
        p.setTypeface(Typeface.DEFAULT);
    }

    private void onPromptTouch(MotionEvent me) {
        final boolean add = mPrompt == PROMPT_ADD;
        final boolean onAction = add || me.getX() >= mPromptSplit;
        switch (me.getAction()) {
        case MotionEvent.ACTION_DOWN:
        case MotionEvent.ACTION_MOVE:
            boolean pressed = !mPromptDone && onAction;
            if (pressed != mPromptPressed) {
                mPromptPressed = pressed;
                invalidate();
            }
            break;
        case MotionEvent.ACTION_UP:
            if (mPromptDone) break;
            if (!onAction) {
                cancelPrompt();
            } else if (add) {
                if (mService != null && mService.addWordToDictionary(mPromptWord)) {
                    finishPrompt();
                } else {
                    mPromptRelease.run();
                }
            } else {
                if (mService != null) mService.removeSuggestion(mPromptWord);
                finishPrompt();
            }
            break;
        case MotionEvent.ACTION_CANCEL:
            mPromptPressed = false;
            invalidate();
            break;
        }
    }

    /** Long press on a word: keep the one being typed, or offer to remove a suggestion. */
    private void onWordLongPress(int index) {
        if (mService == null || index < 0 || index >= mSuggestions.size()) return;
        CharSequence word = mSuggestions.get(index);
        if (word == null) return;
        int action = mService.suggestionLongPressAction(index, word);
        if (action == LatinIME.LONG_PRESS_NOTHING) return;
        performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
        mSwallowGesture = true;
        if (action == LatinIME.LONG_PRESS_ADD) {
            if (mService.addWordToDictionary(word.toString())) {
                beginPrompt(PROMPT_ADD, word, false);
                finishPrompt();
            }
        } else {
            beginPrompt(PROMPT_REMOVE, word, false);
        }
    }

    /* package */ List<CharSequence> getSuggestions() {
        return mSuggestions;
    }

    public void clear() {
        mSuggestions.clear();
        mPressedIndex = NONE;
        mPrimaryIndex = NONE;
        mTypedAddable = false;
        removeCallbacks(mPromptTimeout);
        removeCallbacks(mPromptRelease);
        if (mFxAnim != null) mFxAnim.cancel();
        mPrompt = PROMPT_NONE;
        mPromptDone = false;
        mPromptOwnsList = false;
        mPromptPressed = false;
        Arrays.fill(mWordWidth, 0);
        Arrays.fill(mWordX, 0);
        mTotalWidth = 0;
        invalidate();
    }

    @Override
    public boolean onTouchEvent(MotionEvent me) {
        // The gesture that opened a prompt must not also answer it.
        if (me.getAction() == MotionEvent.ACTION_DOWN) mSwallowGesture = false;
        if (mSwallowGesture) return true;
        if (mPrompt != PROMPT_NONE) {
            onPromptTouch(me);
            return true;
        }
        if (mGestureDetector.onTouchEvent(me)) {
            return true;
        }

        final int x = (int) me.getX();
        final int y = (int) me.getY();

        switch (me.getAction()) {
        case MotionEvent.ACTION_DOWN:
            mPressedIndex = wordAt(x);
            invalidate();
            break;
        case MotionEvent.ACTION_MOVE:
            if (!mScrolled) {
                int index = wordAt(x);
                if (index != mPressedIndex) {
                    mPressedIndex = index;
                    invalidate();
                }
                if (y <= 0 && index != NONE) {
                    // Flicked up off the bar: take the word straight away.
                    pick(index);
                    mPressedIndex = NONE;
                    mScrolled = true;   // swallow the rest of this gesture
                }
            }
            break;
        case MotionEvent.ACTION_UP:
            if (!mScrolled) {
                // Decide from where the finger lifted, not from what was last
                // drawn, so even the quickest tap picks the right word.
                int index = wordAt(x);
                if (index != NONE) pick(index);
            }
            mPressedIndex = NONE;
            hidePreview();
            invalidate();
            break;
        case MotionEvent.ACTION_CANCEL:
            mPressedIndex = NONE;
            hidePreview();
            invalidate();
            break;
        }
        return true;
    }

    private void pick(int index) {
        if (mService == null || index < 0 || index >= mSuggestions.size()) return;
        CharSequence word = mSuggestions.get(index);
        if (word == null) return;
        mService.pickSuggestionManually(index, word);
    }

    private void hidePreview() {
        mCurrentWordIndex = NONE;
        mPreviewPopup.dismiss();
    }

    private void showPreview(int wordIndex, String altText) {
        int oldWordIndex = mCurrentWordIndex;
        mCurrentWordIndex = wordIndex;
        // If index changed or changing text
        if (oldWordIndex != mCurrentWordIndex || altText != null) {
            if (wordIndex == NONE) {
                hidePreview();
            } else {
                CharSequence word = altText != null ? altText : mSuggestions.get(wordIndex);
                mPreviewText.setText(word);
                mPreviewText.measure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
                        MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
                int wordWidth = (int) (mPaint.measureText(word, 0, word.length()) + 2 * mWordPadding);
                final int popupWidth = wordWidth
                        + mPreviewText.getPaddingLeft() + mPreviewText.getPaddingRight();
                final int popupHeight = mPreviewText.getMeasuredHeight();
                int popupX = mWordX[wordIndex] - mPreviewText.getPaddingLeft() - getScrollX()
                        + (mWordWidth[wordIndex] - wordWidth) / 2;
                int popupY = -popupHeight;
                int[] offsetInWindow = new int[2];
                getLocationInWindow(offsetInWindow);
                popupX += offsetInWindow[0];
                if (mPreviewPopup.isShowing()) {
                    mPreviewPopup.update(popupX, popupY + offsetInWindow[1], popupWidth, popupHeight);
                } else {
                    mPreviewPopup.setWidth(popupWidth);
                    mPreviewPopup.setHeight(popupHeight);
                    mPreviewPopup.showAtLocation(this, Gravity.NO_GRAVITY, popupX,
                            popupY + offsetInWindow[1]);
                }
                mPreviewText.setVisibility(VISIBLE);
            }
        }
    }

    @Override
    public void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        removeCallbacks(mPromptTimeout);
        removeCallbacks(mPromptRelease);
        if (mFxAnim != null) mFxAnim.cancel();
        hidePreview();
    }
}
