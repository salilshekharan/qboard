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
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.util.LruCache;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.OverScroller;

import java.util.ArrayList;
import java.util.List;

/**
 * The emoji panel, shown in place of the keys. One scrolling grid: favourites,
 * the emoji used most, then every category. The bar at the bottom jumps
 * between categories; search swaps the lower part for a small keyboard.
 * Touch and hold an emoji for its name, skin tones and the favourite star.
 */
public class EmojiPanelView extends View {

    public interface Host {
        void onEmojiPicked(String emoji);
        void onEmojiBackspace();
        void onEmojiClose();
        /** Search opened, closed, or its text changed. */
        void onEmojiSearchChanged(boolean searching, String query);
        /** A key or emoji was touched: click and vibrate as the keys do. */
        void onEmojiFeedback();
        void onEmojiNote(String emoji, String message);
    }

    /** Fills "Frequently used" until the user's own choices do. */
    private static final String[] POPULAR = {
        "\uD83D\uDE02", "\u2764\uFE0F", "\uD83E\uDD23", "\uD83D\uDC4D", "\uD83D\uDE2D",
        "\uD83D\uDE4F", "\uD83D\uDE18", "\uD83E\uDD70", "\uD83D\uDE0D", "\uD83D\uDE0A",
        "\uD83C\uDF89", "\uD83D\uDE01", "\uD83D\uDC95", "\uD83E\uDD7A", "\uD83D\uDE05",
        "\uD83D\uDD25", "\u263A\uFE0F", "\uD83E\uDD26", "\u2665\uFE0F", "\uD83E\uDD37",
        "\uD83D\uDE44", "\uD83D\uDE06", "\uD83E\uDD17", "\uD83D\uDE09", "\uD83C\uDF82",
        "\uD83E\uDD14", "\uD83D\uDC4F", "\uD83D\uDE42", "\uD83D\uDE33", "\uD83E\uDD73",
        "\uD83D\uDE0E", "\uD83D\uDC4C", "\uD83D\uDC9C", "\uD83D\uDE14", "\uD83D\uDCAA",
        "\u2728"
    };
    private static final String[][] CATEGORY_ICONS = {
        { "Smileys & Emotion", "\uD83D\uDE00" }, { "People & Body", "\uD83D\uDC4B" },
        { "Animals & Nature", "\uD83D\uDC3B" }, { "Food & Drink", "\uD83C\uDF54" },
        { "Travel & Places", "\uD83D\uDE97" }, { "Activities", "\u26BD" },
        { "Objects", "\uD83D\uDCA1" }, { "Symbols", "\uD83D\uDD23" }, { "Flags", "\uD83C\uDFC1" },
    };
    private static final String ICON_SEARCH = "M15.5,14h-0.79l-0.28,-0.27C15.41,12.59 16,11.11 16,9.5 16,5.91 13.09,3 9.5,3S3,5.91 3,9.5 5.91,16 9.5,16c1.61,0 3.09,-0.59 4.23,-1.57l0.27,0.28v0.79l5,4.99L20.49,19l-4.99,-5zM9.5,14C7.01,14 5,11.99 5,9.5S7.01,5 9.5,5 14,7.01 14,9.5 11.99,14 9.5,14z";
    private static final String ICON_STAR = "M12,17.27L18.18,21l-1.64,-7.03L22,9.24l-7.19,-0.61L12,2 9.19,8.63 2,9.24l5.46,4.73L5.82,21z";
    private static final String ICON_STAR_OUTLINE = "M22,9.24l-7.19,-0.62L12,2 9.19,8.63 2,9.24l5.46,4.73L5.82,21 12,17.27 18.18,21l-1.63,-7.03L22,9.24zM12,15.4l-3.76,2.27 1,-4.28 -3.32,-2.88 4.38,-0.38L12,6.1l1.71,4.04 4.38,0.38 -3.32,2.88 1,4.28L12,15.4z";
    private static final String ICON_CLOCK = "M11.99,2C6.47,2 2,6.48 2,12s4.47,10 9.99,10C17.52,22 22,17.52 22,12S17.52,2 11.99,2zM12,20c-4.42,0 -8,-3.58 -8,-8s3.58,-8 8,-8 8,3.58 8,8 -3.58,8 -8,8zM12.5,7H11v6l5.25,3.15 0.75,-1.23 -4.5,-2.67z";
    private static final String ICON_BACKSPACE = "M22,3H7c-0.69,0 -1.23,0.35 -1.59,0.88L0,12l5.41,8.11c0.36,0.53 0.9,0.89 1.59,0.89h15c1.1,0 2,-0.9 2,-2V5c0,-1.1 -0.9,-2 -2,-2zM22,19H7.07L2.4,12l4.66,-7H22v14zM10.41,17L14,13.41 17.59,17 19,15.59 15.41,12 19,8.41 17.59,7 14,10.59 10.41,7 9,8.41 12.59,12 9,15.59z";
    private static final String ICON_BACK = "M20,11H7.83l5.59,-5.59L12,4l-8,8 8,8 1.41,-1.41L7.83,13H20v-2z";
    private static final String ICON_CLEAR = "M19,6.41L17.59,5 12,10.59 6.41,5 5,6.41 10.59,12 5,17.59 6.41,19 12,13.41 17.59,19 19,17.59 13.41,12z";

    private static final String[] KEY_ROWS = { "qwertyuiop", "asdfghjkl", "zxcvbnm" };
    private static final int KEY_DELETE = -1, KEY_BACK = -2, KEY_SPACE = ' ', KEY_CLEAR = -3;
    private static final int MAX_RESULTS = 240;
    private static final int POP_MS = 240;
    private static final int REPEAT_START_MS = 380, REPEAT_MS = 55;

    private static final int ZONE_NONE = 0, ZONE_GRID = 1, ZONE_BAR = 2, ZONE_KEYS = 3, ZONE_POPUP = 4;
    private static final int BAR_ABC = -1, BAR_DELETE = -2, BAR_NONE = -3;   // >= 0: a tab

    private static final class Section {
        final String title;
        final String icon;          // emoji, or null when vector is set
        final String vector;
        final ArrayList<String> items = new ArrayList<String>();
        int top;
        int rows;

        Section(String title, String icon, String vector) {
            this.title = title;
            this.icon = icon;
            this.vector = vector;
        }
    }

    private static final class Key {
        int code;
        String label;
        String vector;
        boolean function;
        final RectF rect = new RectF();
    }

    private Host mHost;
    private final EmojiData mData;
    private final EmojiStore mStore;
    private QTheme mTheme = QTheme.builtinLight();
    private Typeface mKeyFont = Typeface.DEFAULT;
    private Drawable mKeyFace, mKeyFacePressed, mFnFace, mFnFacePressed;
    private int mPanelHeight;

    private final ArrayList<Section> mSections = new ArrayList<Section>();
    private final ArrayList<Key> mKeys = new ArrayList<Key>();
    private boolean mSearching;
    private final StringBuilder mQuery = new StringBuilder();

    // Geometry, in pixels.
    private final float mDensity;
    private int mCols;
    private float mCell, mCellH, mSide, mHeaderH, mBarH, mKeysH;
    private int mContentH;
    private int mGlyphSize;

    private float mScroll;
    private final OverScroller mScroller;
    private VelocityTracker mVelocity;
    private final int mSlop, mMinFling, mMaxFling;

    private final LruCache<String, Bitmap> mGlyphs = new LruCache<String, Bitmap>(220);
    private final Paint mEmojiPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mBitmapPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final Paint mText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF mRect = new RectF();
    private final java.util.HashMap<String, QUi.Icon> mIcons = new java.util.HashMap<String, QUi.Icon>();

    // Touch state.
    private int mZone;
    private float mDownX, mDownY, mLastY;
    private boolean mDragging;
    private int mPressedSection = -1, mPressedItem = -1;
    private int mPressedBar = BAR_NONE;
    private Key mPressedKey;
    private boolean mRepeating;

    // The emoji that was just picked swells for a moment.
    private String mPopText;
    private long mPopStart;
    private float mIndicatorX = -1;

    // Long-press popup.
    private EmojiData.Emoji mPopupEmoji;
    private String[] mPopupOptions;     // [0] is the favourite star
    private final RectF mPopupRect = new RectF();
    private float mPopupCell, mPopupCaptionH;
    private int mPopupSelected = -1;
    private boolean mPopupSticky;

    public EmojiPanelView(Context context, EmojiStore store) {
        super(context);
        mData = EmojiData.get(context);
        mStore = store;
        mDensity = getResources().getDisplayMetrics().density;
        mScroller = new OverScroller(context);
        ViewConfiguration vc = ViewConfiguration.get(context);
        mSlop = vc.getScaledTouchSlop();
        mMinFling = vc.getScaledMinimumFlingVelocity();
        mMaxFling = vc.getScaledMaximumFlingVelocity();
        mEmojiPaint.setTextAlign(Paint.Align.CENTER);
        setTheme(mTheme, null);
    }

    public void setHost(Host host) {
        mHost = host;
    }

    public void setTheme(QTheme theme, Typeface keyFont) {
        mTheme = theme;
        mKeyFont = keyFont != null ? keyFont : Typeface.DEFAULT;
        mKeyFace = new QKeyDrawable(getResources(), theme, theme.key, true, 0);
        mKeyFacePressed = new QKeyDrawable(getResources(), theme, theme.keyPressed, true, 0);
        mFnFace = new QKeyDrawable(getResources(), theme, theme.functionKey, true, 0);
        mFnFacePressed = new QKeyDrawable(getResources(), theme, theme.functionKeyPressed, true, 0);
        mIcons.clear();
        invalidate();
    }

    /** The panel is exactly as tall as the keys it replaces. */
    public void setPanelHeight(int height) {
        if (height != mPanelHeight) {
            mPanelHeight = height;
            requestLayout();
        }
    }

    /** Fresh start each time the panel is shown: newest favourites and most-used first. */
    public void open() {
        mSearching = false;
        mQuery.setLength(0);
        closePopup();
        mScroller.forceFinished(true);
        mScroll = 0;
        mIndicatorX = -1;
        rebuild();
    }

    public boolean isSearching() {
        return mSearching;
    }

    public void startSearch() {
        if (mSearching) return;
        mSearching = true;
        mQuery.setLength(0);
        closePopup();
        mScroller.forceFinished(true);
        mScroll = 0;
        rebuild();
        notifySearch();
    }

    public void stopSearch() {
        if (!mSearching) return;
        mSearching = false;
        mQuery.setLength(0);
        mScroller.forceFinished(true);
        mScroll = 0;
        mIndicatorX = -1;
        rebuild();
        notifySearch();
    }

    /** Back closes the popup, then search. False when there is nothing left to close. */
    public boolean handleBack() {
        if (mPopupEmoji != null) {
            closePopup();
            return true;
        }
        if (mSearching) {
            stopSearch();
            return true;
        }
        return false;
    }

    private void notifySearch() {
        if (mHost != null) mHost.onEmojiSearchChanged(mSearching, mQuery.toString());
    }

    // ---- content ----

    private void rebuild() {
        mSections.clear();
        if (mSearching) {
            String q = mQuery.toString().trim();
            if (q.length() == 0) {
                Section s = new Section("Type to search, or pick one you use often", null, null);
                addFrequent(s, 4);
                mSections.add(s);
            } else {
                List<EmojiData.Emoji> found = mData.search(q, MAX_RESULTS);
                Section s = new Section(found.isEmpty() ? "No emoji for \u201C" + q + "\u201D"
                        : found.size() == 1 ? "1 emoji" : found.size() + " emoji", null, null);
                for (EmojiData.Emoji e : found) s.items.add(mStore.preferred(e));
                mSections.add(s);
            }
        } else {
            List<String> favourites = mStore.favourites();
            if (!favourites.isEmpty()) {
                Section s = new Section("Favourites", null, ICON_STAR);
                for (String f : favourites) if (drawable(f)) s.items.add(f);
                if (!s.items.isEmpty()) mSections.add(s);
            }
            Section frequent = new Section("Frequently used", null, ICON_CLOCK);
            addFrequent(frequent, 3);
            mSections.add(frequent);
            for (EmojiData.Category c : mData.categories) {
                Section s = new Section(c.name, iconFor(c), null);
                for (EmojiData.Emoji e : c.emoji) s.items.add(mStore.preferred(e));
                mSections.add(s);
            }
        }
        layoutContent();
        invalidate();
    }

    /** The user's most-used emoji, topped up with popular ones to fill whole rows. */
    private void addFrequent(Section s, int rows) {
        int want = Math.max(1, mCols) * rows;
        for (String e : mStore.frequent(want)) if (drawable(e)) s.items.add(e);
        for (String e : POPULAR) {
            if (s.items.size() >= want) break;
            if (!s.items.contains(e) && drawable(e)) s.items.add(e);
        }
    }

    private boolean drawable(String emoji) {
        return mData.find(emoji) != null;
    }

    private static String iconFor(EmojiData.Category c) {
        for (String[] pair : CATEGORY_ICONS) if (pair[0].equals(c.name)) return pair[1];
        return c.emoji.get(0).text;
    }

    // ---- layout ----

    private float dp(float v) {
        return v * mDensity;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        int h = mPanelHeight > 0 ? mPanelHeight : Math.round(dp(280));
        setMeasuredDimension(w, h);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        int oldCols = mCols;
        computeGrid();
        if (mCols != oldCols) rebuild(); else layoutContent();
    }

    private int usableHeight() {
        return getHeight() - getPaddingBottom();
    }

    private void computeGrid() {
        int w = getWidth();
        if (w == 0) return;
        mSide = dp(6);
        mCols = Math.max(6, Math.round((w - 2 * mSide) / dp(45)));
        mCell = (w - 2 * mSide) / mCols;
        mCellH = Math.min(mCell, dp(52));
        mHeaderH = dp(30);
        mBarH = dp(46);
        mKeysH = Math.min(dp(4 * 50), usableHeight() * 0.64f);
        int size = Math.round(mCellH * 0.72f);
        if (size != mGlyphSize) {
            mGlyphSize = size;
            mGlyphs.evictAll();
        }
        layoutKeys();
    }

    private void layoutContent() {
        if (mCols == 0) return;
        int y = 0;
        for (Section s : mSections) {
            s.top = y;
            s.rows = (s.items.size() + mCols - 1) / mCols;
            y += Math.round(mHeaderH + s.rows * mCellH);
        }
        mContentH = y + Math.round(dp(10));
        mScroll = clampScroll(mScroll);
    }

    private float gridBottom() {
        return usableHeight() - (mSearching ? mKeysH : mBarH);
    }

    private float clampScroll(float s) {
        return Math.max(0, Math.min(s, mContentH - gridBottom()));
    }

    private void layoutKeys() {
        mKeys.clear();
        int w = getWidth();
        float rowH = mKeysH / 4f;
        float top = usableHeight() - mKeysH;
        float keyW = w / 10f;
        for (int r = 0; r < KEY_ROWS.length; r++) {
            String row = KEY_ROWS[r];
            float x = (w - keyW * row.length()) / 2f;
            if (r == 2) x = keyW * 1.5f - keyW * 0.25f;
            for (int i = 0; i < row.length(); i++) {
                addKey(row.charAt(i), String.valueOf(row.charAt(i)), null, false,
                        x + i * keyW, top + r * rowH, keyW, rowH);
            }
            if (r == 2) {
                float dx = x + row.length() * keyW;
                addKey(KEY_DELETE, null, ICON_BACKSPACE, true, dx, top + r * rowH, w - dx, rowH);
            }
        }
        float y = top + 3 * rowH;
        addKey(KEY_BACK, null, ICON_BACK, true, 0, y, keyW * 2, rowH);
        addKey(KEY_SPACE, "space", null, false, keyW * 2, y, keyW * 6, rowH);
        addKey(KEY_CLEAR, null, ICON_CLEAR, true, keyW * 8, y, keyW * 2, rowH);
    }

    private void addKey(int code, String label, String vector, boolean function,
            float x, float y, float w, float h) {
        Key k = new Key();
        k.code = code;
        k.label = label;
        k.vector = vector;
        k.function = function;
        k.rect.set(x, y, x + w, y + h);
        mKeys.add(k);
    }

    // ---- drawing ----

    private Bitmap glyph(String emoji) {
        Bitmap b = mGlyphs.get(emoji);
        if (b != null) return b;
        int s = Math.max(8, mGlyphSize);
        b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        float size = s * 0.8f;
        mEmojiPaint.setTextSize(size);
        float width = mEmojiPaint.measureText(emoji);
        if (width > s) mEmojiPaint.setTextSize(size * s / width);
        Paint.FontMetrics fm = mEmojiPaint.getFontMetrics();
        c.drawText(emoji, s / 2f, s / 2f - (fm.ascent + fm.descent) / 2f, mEmojiPaint);
        mGlyphs.put(emoji, b);
        return b;
    }

    private void drawGlyph(Canvas canvas, String emoji, float cx, float cy, float size, int alpha) {
        Bitmap b = glyph(emoji);
        mRect.set(cx - size / 2f, cy - size / 2f, cx + size / 2f, cy + size / 2f);
        mBitmapPaint.setAlpha(alpha);
        canvas.drawBitmap(b, null, mRect, mBitmapPaint);
    }

    private void drawIcon(Canvas canvas, String path, float cx, float cy, float size, int color) {
        QUi.Icon icon = mIcons.get(path);
        if (icon == null) {
            icon = new QUi.Icon(path, color);
            mIcons.put(path, icon);
        }
        icon.setColor(color);
        icon.setBounds(Math.round(cx - size / 2f), Math.round(cy - size / 2f),
                Math.round(cx + size / 2f), Math.round(cy + size / 2f));
        icon.draw(canvas);
    }

    private void drawCentered(Canvas canvas, String s, float cx, float cy) {
        Paint.FontMetrics fm = mText.getFontMetrics();
        canvas.drawText(s, cx, cy - (fm.ascent + fm.descent) / 2f, mText);
    }

    private static int alpha(int color, int a) {
        return (color & 0x00FFFFFF) | (a << 24);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (mCols == 0) return;
        if (mScroller.computeScrollOffset()) {
            mScroll = clampScroll(mScroller.getCurrY());
            postInvalidateOnAnimation();
        }
        canvas.drawColor(mTheme.background);
        final float bottom = gridBottom();
        canvas.save();
        canvas.clipRect(0, 0, getWidth(), bottom);
        drawGrid(canvas, bottom);
        drawStickyHeader(canvas);
        canvas.restore();
        if (mSearching) drawKeys(canvas); else drawBar(canvas);
        if (mPopupEmoji != null) drawPopup(canvas);
    }

    private void drawGrid(Canvas canvas, float bottom) {
        final long now = android.os.SystemClock.uptimeMillis();
        boolean popping = mPopText != null && now - mPopStart < POP_MS;
        if (mPopText != null && !popping) mPopText = null;
        for (int si = 0; si < mSections.size(); si++) {
            Section s = mSections.get(si);
            float top = s.top - mScroll;
            float height = mHeaderH + s.rows * mCellH;
            if (top + height < 0) continue;
            if (top > bottom) break;
            drawHeaderText(canvas, s, top);
            int firstRow = Math.max(0, (int) ((-top - mHeaderH) / mCellH));
            int lastRow = Math.min(s.rows - 1, (int) ((bottom - top - mHeaderH) / mCellH));
            for (int row = firstRow; row <= lastRow; row++) {
                float cy = top + mHeaderH + row * mCellH + mCellH / 2f;
                for (int col = 0; col < mCols; col++) {
                    int i = row * mCols + col;
                    if (i >= s.items.size()) break;
                    float cx = mSide + col * mCell + mCell / 2f;
                    String e = s.items.get(i);
                    float size = mGlyphSize;
                    if (si == mPressedSection && i == mPressedItem) {
                        mFill.setColor(alpha(mTheme.keyText, 0x1F));
                        float r = Math.min(mCell, mCellH) * 0.47f;
                        mRect.set(cx - r, cy - r, cx + r, cy + r);
                        canvas.drawRoundRect(mRect, r * 0.42f, r * 0.42f, mFill);
                    }
                    if (popping && e.equals(mPopText)) {
                        float t = (now - mPopStart) / (float) POP_MS;
                        size *= 1f + 0.38f * (float) Math.sin(Math.PI * t);
                    }
                    drawGlyph(canvas, e, cx, cy, size, 255);
                }
            }
        }
        if (popping) postInvalidateOnAnimation();
    }

    private void drawHeaderText(Canvas canvas, Section s, float top) {
        mText.setTypeface(QUi.MEDIUM);
        mText.setTextAlign(Paint.Align.LEFT);
        mText.setTextSize(dp(12.5f));
        mText.setColor(mTheme.keyHint);
        Paint.FontMetrics fm = mText.getFontMetrics();
        canvas.drawText(s.title, mSide + dp(8), top + mHeaderH / 2f + dp(2) - (fm.ascent + fm.descent) / 2f, mText);
    }

    private int currentSection() {
        int cur = 0;
        for (int i = 0; i < mSections.size(); i++) {
            if (mSections.get(i).top <= mScroll + 1) cur = i;
        }
        return cur;
    }

    /** The current section's title stays at the top until the next one pushes it out. */
    private void drawStickyHeader(Canvas canvas) {
        if (mSections.isEmpty() || mScroll <= 0) return;
        int cur = currentSection();
        float y = 0;
        if (cur + 1 < mSections.size()) {
            y = Math.min(0, mSections.get(cur + 1).top - mScroll - mHeaderH);
        }
        mFill.setColor(mTheme.background | 0xFF000000);
        canvas.drawRect(0, y, getWidth(), y + mHeaderH, mFill);
        // A short fade under the title, so rows slide in beneath it softly.
        for (int i = 0; i < 6; i++) {
            mFill.setColor(alpha(mTheme.background, 0xD0 - i * 0x22));
            canvas.drawRect(0, y + mHeaderH + dp(i), getWidth(), y + mHeaderH + dp(i + 1), mFill);
        }
        drawHeaderText(canvas, mSections.get(cur), y);
    }

    // Bottom bar: ABC, search and one tab per section, backspace.

    private float barTop() {
        return usableHeight() - mBarH;
    }

    private float abcWidth() {
        return dp(58);
    }

    private float deleteWidth() {
        return dp(54);
    }

    private int tabCount() {
        return mSections.size() + 1;    // tab 0 is search
    }

    private float tabWidth() {
        return (getWidth() - abcWidth() - deleteWidth()) / tabCount();
    }

    private void drawBar(Canvas canvas) {
        final float top = barTop(), cy = top + mBarH / 2f;
        final float tabW = tabWidth();
        // Hairline between grid and bar.
        mFill.setColor(alpha(mTheme.keyText, 0x14));
        canvas.drawRect(0, top, getWidth(), top + Math.max(1, dp(0.75f)), mFill);

        drawBarKey(canvas, 0, top, abcWidth(), mPressedBar == BAR_ABC);
        mText.setTypeface(mKeyFont);
        mText.setTextAlign(Paint.Align.CENTER);
        mText.setTextSize(dp(14));
        mText.setColor(mTheme.keyText);
        drawCentered(canvas, "ABC", abcWidth() / 2f, cy - dp(1));

        float dx = getWidth() - deleteWidth();
        drawBarKey(canvas, dx, top, deleteWidth(), mPressedBar == BAR_DELETE);
        drawIcon(canvas, ICON_BACKSPACE, dx + deleteWidth() / 2f, cy - dp(1), dp(22), mTheme.keyText);

        // The highlight glides to the tab of the section in view.
        int active = currentSection() + 1;
        float target = abcWidth() + active * tabW;
        if (mIndicatorX < 0) mIndicatorX = target;
        if (Math.abs(target - mIndicatorX) > 0.5f) {
            mIndicatorX += (target - mIndicatorX) * 0.3f;
            postInvalidateOnAnimation();
        } else {
            mIndicatorX = target;
        }
        float pill = Math.min(tabW - dp(3), dp(36));
        float ph = Math.min(mBarH - dp(12), dp(34));
        mRect.set(mIndicatorX + (tabW - pill) / 2f, cy - ph / 2f, mIndicatorX + (tabW + pill) / 2f, cy + ph / 2f);
        mFill.setColor(alpha(mTheme.accent, mTheme.isDark() ? 0x55 : 0x33));
        canvas.drawRoundRect(mRect, dp(10), dp(10), mFill);

        float icon = Math.min(tabW * 0.72f, dp(22));
        for (int t = 0; t < tabCount(); t++) {
            float cx = abcWidth() + t * tabW + tabW / 2f;
            boolean on = t == active;
            boolean pressed = mPressedBar == t;
            int tint = on ? mTheme.accent : alpha(mTheme.keyText, pressed ? 0xFF : 0x99);
            if (t == 0) {
                drawIcon(canvas, ICON_SEARCH, cx, cy, icon, alpha(mTheme.keyText, pressed ? 0xFF : 0xB3));
                continue;
            }
            Section s = mSections.get(t - 1);
            if (s.vector != null) {
                drawIcon(canvas, s.vector, cx, cy, icon, tint);
            } else {
                drawGlyph(canvas, s.icon, cx, cy, icon * (on ? 1.12f : 1f), on || pressed ? 255 : 0x8C);
            }
        }
    }

    private void drawBarKey(Canvas canvas, float x, float top, float w, boolean pressed) {
        Drawable d = pressed ? mFnFacePressed : mFnFace;
        d.setBounds(Math.round(x + dp(2)), Math.round(top + dp(3)), Math.round(x + w - dp(2)),
                Math.round(top + mBarH - dp(1)));
        d.draw(canvas);
    }

    private void drawKeys(Canvas canvas) {
        mText.setTextAlign(Paint.Align.CENTER);
        for (Key k : mKeys) {
            boolean pressed = k == mPressedKey;
            Drawable d = k.function ? (pressed ? mFnFacePressed : mFnFace)
                    : (pressed ? mKeyFacePressed : mKeyFace);
            d.setBounds(Math.round(k.rect.left), Math.round(k.rect.top),
                    Math.round(k.rect.right), Math.round(k.rect.bottom));
            d.draw(canvas);
            float cx = k.rect.centerX(), cy = k.rect.centerY() - dp(1);
            if (k.vector != null) {
                drawIcon(canvas, k.vector, cx, cy, dp(22), mTheme.keyText);
            } else if (k.code == KEY_SPACE) {
                mText.setTypeface(QUi.MEDIUM);
                mText.setTextSize(dp(13));
                mText.setColor(mTheme.keyHint);
                drawCentered(canvas, "Search emoji", cx, cy);
            } else {
                mText.setTypeface(mKeyFont);
                mText.setTextSize(Math.min(k.rect.height() * 0.46f, dp(23)));
                mText.setColor(mTheme.keyText);
                drawCentered(canvas, k.label, cx, cy);
            }
        }
    }

    // ---- long-press popup ----

    private void openPopup(int section, int item) {
        String shown = mSections.get(section).items.get(item);
        EmojiData.Emoji e = mData.find(shown);
        if (e == null) return;
        mPopupEmoji = e;
        ArrayList<String> options = new ArrayList<String>();
        options.add(null);                       // the star
        options.add(e.text);
        if (e.tones != null) {
            for (String t : e.tones) options.add(t);
        }
        mPopupOptions = options.toArray(new String[0]);
        mPopupSelected = -1;
        mPopupSticky = false;

        mText.setTypeface(QUi.MEDIUM);
        mText.setTextSize(dp(12.5f));
        float captionW = mText.measureText(caption()) + dp(28);
        mPopupCaptionH = dp(28);
        mPopupCell = Math.min(dp(46), (getWidth() - dp(20)) / (float) Math.max(mPopupOptions.length, 1));
        float w = Math.min(getWidth() - dp(12), Math.max(mPopupCell * mPopupOptions.length + dp(12), captionW));
        float h = mPopupCaptionH + mPopupCell + dp(8);
        int col = item % mCols, row = item / mCols;
        float cx = mSide + col * mCell + mCell / 2f;
        float cellTop = mSections.get(section).top - mScroll + mHeaderH + row * mCellH;
        float left = Math.max(dp(6), Math.min(cx - w / 2f, getWidth() - dp(6) - w));
        float top = cellTop - h - dp(4);
        if (top < dp(4)) top = Math.min(cellTop + mCellH + dp(4), usableHeight() - h - dp(4));
        mPopupRect.set(left, top, left + w, top + h);
        invalidate();
    }

    private String caption() {
        String n = mPopupEmoji.name;
        return n.length() == 0 ? n : Character.toUpperCase(n.charAt(0)) + n.substring(1);
    }

    private void closePopup() {
        mPopupEmoji = null;
        mPopupOptions = null;
        mPopupSelected = -1;
        invalidate();
    }

    private float popupOptionsLeft() {
        return mPopupRect.centerX() - mPopupCell * mPopupOptions.length / 2f;
    }

    private void drawPopup(Canvas canvas) {
        // Dim what is behind, then a soft shadow and the panel.
        mFill.setColor(mTheme.isDark() ? 0x66000000 : 0x33000000);
        canvas.drawRect(0, 0, getWidth(), getHeight(), mFill);
        float r = dp(14);
        for (int i = 3; i >= 1; i--) {
            mFill.setColor(0x12000000);
            mRect.set(mPopupRect.left - dp(i), mPopupRect.top - dp(i * 0.5f), mPopupRect.right + dp(i),
                    mPopupRect.bottom + dp(i * 1.5f));
            canvas.drawRoundRect(mRect, r + dp(i), r + dp(i), mFill);
        }
        mFill.setColor(mTheme.popup | 0xFF000000);
        canvas.drawRoundRect(mPopupRect, r, r, mFill);

        mText.setTypeface(QUi.MEDIUM);
        mText.setTextAlign(Paint.Align.CENTER);
        mText.setTextSize(dp(12.5f));
        mText.setColor(mTheme.keyHint);
        drawCentered(canvas, caption(), mPopupRect.centerX(), mPopupRect.top + mPopupCaptionH / 2f + dp(3));

        float left = popupOptionsLeft();
        float cy = mPopupRect.top + mPopupCaptionH + mPopupCell / 2f;
        String current = mStore.preferred(mPopupEmoji);
        boolean favourite = mStore.isFavourite(current);
        for (int i = 0; i < mPopupOptions.length; i++) {
            float cx = left + i * mPopupCell + mPopupCell / 2f;
            boolean selected = i == mPopupSelected;
            if (selected) {
                mFill.setColor(mTheme.accent);
                float rr = mPopupCell * 0.46f;
                mRect.set(cx - rr, cy - rr, cx + rr, cy + rr);
                canvas.drawRoundRect(mRect, dp(10), dp(10), mFill);
            }
            if (i == 0) {
                int tint = selected ? QTheme.contrastOn(mTheme.accent)
                        : favourite ? 0xFFFFB300 : mTheme.keyText;
                drawIcon(canvas, favourite ? ICON_STAR : ICON_STAR_OUTLINE, cx, cy, dp(24), tint);
            } else {
                if (!selected && mPopupOptions[i].equals(current)) {
                    mFill.setColor(alpha(mTheme.keyText, 0x1F));
                    float rr = mPopupCell * 0.46f;
                    mRect.set(cx - rr, cy - rr, cx + rr, cy + rr);
                    canvas.drawRoundRect(mRect, dp(10), dp(10), mFill);
                }
                drawGlyph(canvas, mPopupOptions[i], cx, cy, mPopupCell * 0.66f, 255);
            }
        }
    }

    /** Highlights the option under the finger. True if the touch is on the popup. */
    private boolean selectPopupAt(float x, float y) {
        int sel = -1;
        boolean inside = y >= mPopupRect.top - mPopupCell && y <= mPopupRect.bottom + mPopupCell
                && x >= mPopupRect.left - dp(8) && x <= mPopupRect.right + dp(8);
        if (inside) {
            int i = (int) Math.floor((x - popupOptionsLeft()) / mPopupCell);
            if (i >= 0 && i < mPopupOptions.length) sel = i;
        }
        if (sel != mPopupSelected) {
            mPopupSelected = sel;
            invalidate();
        }
        return inside;
    }

    private void choosePopup(int option) {
        EmojiData.Emoji e = mPopupEmoji;
        String current = mStore.preferred(e);
        if (option == 0) {
            boolean added = mStore.toggleFavourite(current);
            if (mHost != null) {
                mHost.onEmojiFeedback();
                mHost.onEmojiNote(current, added ? "Added to favourites" : "Removed from favourites");
            }
            closePopup();
            // Keep the same emoji under the finger while the Favourites rows change.
            int cur = currentSection();
            String anchor = mSections.get(cur).title;
            float offset = mScroll - mSections.get(cur).top;
            rebuild();
            for (Section s : mSections) {
                if (s.title.equals(anchor)) mScroll = clampScroll(s.top + offset);
            }
            mIndicatorX = -1;
            return;
        }
        String variant = mPopupOptions[option];
        if (e.tones == null) {
            closePopup();
            pick(variant);
            return;
        }
        mStore.setPreferred(e, variant);
        for (Section s : mSections) {
            for (int i = 0; i < s.items.size(); i++) {
                if (s.items.get(i).equals(current)) s.items.set(i, variant);
            }
        }
        closePopup();
        pick(variant);
    }

    // ---- actions ----

    private void pick(String emoji) {
        mPopText = emoji;
        mPopStart = android.os.SystemClock.uptimeMillis();
        mStore.recordUse(emoji);
        if (mHost != null) {
            mHost.onEmojiFeedback();
            mHost.onEmojiPicked(emoji);
        }
        invalidate();
    }

    private void scrollToSection(int index) {
        Section s = mSections.get(index);
        int target = Math.round(clampScroll(s.top));
        mScroller.forceFinished(true);
        mScroller.startScroll(0, Math.round(mScroll), 0, target - Math.round(mScroll), 260);
        postInvalidateOnAnimation();
    }

    private void typeKey(Key k) {
        if (k.code == KEY_BACK) {
            stopSearch();
            return;
        }
        if (k.code == KEY_CLEAR) {
            mQuery.setLength(0);
        } else if (k.code == KEY_DELETE) {
            if (mQuery.length() > 0) mQuery.setLength(mQuery.length() - 1);
        } else if (mQuery.length() < 30) {
            if (k.code == KEY_SPACE && (mQuery.length() == 0 || mQuery.charAt(mQuery.length() - 1) == ' ')) return;
            mQuery.append((char) k.code);
        }
        mScroller.forceFinished(true);
        mScroll = 0;
        rebuild();
        notifySearch();
    }

    private final Runnable mLongPress = new Runnable() {
        public void run() {
            if (mZone != ZONE_GRID || mDragging || mPressedSection < 0) return;
            if (mHost != null) mHost.onEmojiFeedback();
            openPopup(mPressedSection, mPressedItem);
            if (mPopupEmoji != null) {
                mZone = ZONE_POPUP;
                mPopupSticky = true;
                mPressedSection = mPressedItem = -1;
            }
        }
    };

    private final Runnable mRepeat = new Runnable() {
        public void run() {
            if (!mRepeating) return;
            if (mZone == ZONE_BAR && mPressedBar == BAR_DELETE) {
                if (mHost != null) mHost.onEmojiBackspace();
            } else if (mZone == ZONE_KEYS && mPressedKey != null && mPressedKey.code == KEY_DELETE) {
                typeKey(mPressedKey);
            } else {
                return;
            }
            postDelayed(this, REPEAT_MS);
        }
    };

    // ---- touch ----

    private boolean cellAt(float x, float y) {
        mPressedSection = mPressedItem = -1;
        float contentY = y + mScroll;
        for (int si = 0; si < mSections.size(); si++) {
            Section s = mSections.get(si);
            float gridTop = s.top + mHeaderH;
            if (contentY < gridTop || contentY >= gridTop + s.rows * mCellH) continue;
            int row = (int) ((contentY - gridTop) / mCellH);
            int col = (int) ((x - mSide) / mCell);
            if (x < mSide || col >= mCols) return false;
            int i = row * mCols + col;
            if (i >= s.items.size()) return false;
            mPressedSection = si;
            mPressedItem = i;
            return true;
        }
        return false;
    }

    private int barItemAt(float x) {
        if (x < abcWidth()) return BAR_ABC;
        if (x >= getWidth() - deleteWidth()) return BAR_DELETE;
        int t = (int) ((x - abcWidth()) / tabWidth());
        return t >= 0 && t < tabCount() ? t : BAR_NONE;
    }

    private Key keyAt(float x, float y) {
        for (Key k : mKeys) if (k.rect.contains(x, y)) return k;
        return null;
    }

    private void stopRepeat() {
        mRepeating = false;
        removeCallbacks(mRepeat);
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        final float x = ev.getX(), y = ev.getY();
        switch (ev.getActionMasked()) {
        case MotionEvent.ACTION_DOWN: {
            boolean wasMoving = !mScroller.isFinished();
            mScroller.forceFinished(true);
            mDownX = x;
            mDownY = mLastY = y;
            mDragging = false;
            if (mVelocity == null) mVelocity = VelocityTracker.obtain(); else mVelocity.clear();
            mVelocity.addMovement(ev);
            if (mPopupEmoji != null) {
                mPopupSticky = false;
                if (selectPopupAt(x, y)) {
                    mZone = ZONE_POPUP;
                } else {
                    closePopup();
                    mZone = ZONE_NONE;
                }
                return true;
            }
            if (y >= usableHeight()) {
                mZone = ZONE_NONE;
            } else if (y < gridBottom()) {
                mZone = ZONE_GRID;
                if (!wasMoving && cellAt(x, y)) {
                    postDelayed(mLongPress, ViewConfiguration.getLongPressTimeout());
                }
            } else if (mSearching) {
                mZone = ZONE_KEYS;
                mPressedKey = keyAt(x, y);
                if (mPressedKey != null) {
                    if (mHost != null) mHost.onEmojiFeedback();
                    if (mPressedKey.code == KEY_DELETE) {
                        typeKey(mPressedKey);
                        mRepeating = true;
                        postDelayed(mRepeat, REPEAT_START_MS);
                    }
                }
            } else {
                mZone = ZONE_BAR;
                mPressedBar = barItemAt(x);
                if (mPressedBar != BAR_NONE && mHost != null) mHost.onEmojiFeedback();
                if (mPressedBar == BAR_DELETE) {
                    if (mHost != null) mHost.onEmojiBackspace();
                    mRepeating = true;
                    postDelayed(mRepeat, REPEAT_START_MS);
                }
            }
            invalidate();
            return true;
        }
        case MotionEvent.ACTION_MOVE:
            if (mVelocity != null) mVelocity.addMovement(ev);
            if (mZone == ZONE_POPUP) {
                if (selectPopupAt(x, y) && mPopupSelected >= 0) mPopupSticky = false;
            } else if (mZone == ZONE_GRID) {
                if (!mDragging && Math.abs(y - mDownY) > mSlop) {
                    mDragging = true;
                    removeCallbacks(mLongPress);
                    mPressedSection = mPressedItem = -1;
                    mLastY = y;
                }
                if (mDragging) {
                    mScroll = clampScroll(mScroll - (y - mLastY));
                    mLastY = y;
                    invalidate();
                } else if (mPressedSection >= 0 && Math.abs(x - mDownX) > mSlop * 2) {
                    removeCallbacks(mLongPress);
                    mPressedSection = mPressedItem = -1;
                    invalidate();
                }
            } else if (mZone == ZONE_BAR) {
                if (mPressedBar != BAR_NONE && (barItemAt(x) != mPressedBar || y < barTop() - mBarH)) {
                    mPressedBar = BAR_NONE;
                    stopRepeat();
                    invalidate();
                }
            } else if (mZone == ZONE_KEYS) {
                if (mPressedKey != null && keyAt(x, y) != mPressedKey) {
                    mPressedKey = null;
                    stopRepeat();
                    invalidate();
                }
            }
            return true;
        case MotionEvent.ACTION_UP:
            removeCallbacks(mLongPress);
            if (mZone == ZONE_POPUP) {
                if (mPopupEmoji != null && mPopupSelected >= 0) {
                    choosePopup(mPopupSelected);
                } else if (!mPopupSticky) {
                    closePopup();
                }
            } else if (mZone == ZONE_GRID) {
                if (mDragging) {
                    mVelocity.computeCurrentVelocity(1000, mMaxFling);
                    float vy = mVelocity.getYVelocity();
                    if (Math.abs(vy) > mMinFling) {
                        mScroller.fling(0, Math.round(mScroll), 0, Math.round(-vy), 0, 0, 0,
                                Math.round(Math.max(0, mContentH - gridBottom())));
                    }
                } else if (mPressedSection >= 0) {
                    pick(mSections.get(mPressedSection).items.get(mPressedItem));
                }
            } else if (mZone == ZONE_BAR) {
                boolean wasDelete = mPressedBar == BAR_DELETE;
                int item = mPressedBar;
                stopRepeat();
                if (item == BAR_ABC) {
                    if (mHost != null) mHost.onEmojiClose();
                } else if (item == 0) {
                    startSearch();
                } else if (item > 0 && !wasDelete) {
                    scrollToSection(item - 1);
                }
            } else if (mZone == ZONE_KEYS) {
                Key k = mPressedKey;
                boolean wasDelete = k != null && k.code == KEY_DELETE;
                stopRepeat();
                mPressedKey = null;
                if (k != null && !wasDelete) typeKey(k);
            }
            endTouch();
            return true;
        case MotionEvent.ACTION_CANCEL:
            removeCallbacks(mLongPress);
            stopRepeat();
            endTouch();
            return true;
        }
        return true;
    }

    private void endTouch() {
        mZone = ZONE_NONE;
        mDragging = false;
        mPressedSection = mPressedItem = -1;
        mPressedBar = BAR_NONE;
        mPressedKey = null;
        if (mVelocity != null) {
            mVelocity.recycle();
            mVelocity = null;
        }
        invalidate();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        removeCallbacks(mLongPress);
        stopRepeat();
        mScroller.forceFinished(true);
    }
}
