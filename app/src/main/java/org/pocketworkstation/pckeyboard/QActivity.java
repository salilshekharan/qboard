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

import android.app.Activity;
import android.app.backup.BackupManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.os.Bundle;
import android.preference.PreferenceManager;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import java.util.ArrayList;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Base for every Qboard screen: a page that takes its colours from the active
 * keyboard theme, a large title that collapses into a top bar as you scroll,
 * cards of animated rows, and an optional "try your keyboard" field docked at
 * the bottom. Subclasses describe their content in {@link #onBuild()}.
 */
abstract class QActivity extends Activity
        implements SharedPreferences.OnSharedPreferenceChangeListener {

    protected QUi ui;
    protected SharedPreferences prefs;

    private FrameLayout mRoot;
    private PageScroll mScroll;
    private LinearLayout mContent;
    private FrameLayout mTopBar;
    private View mTopBarLine;
    private TextView mBarTitle;
    private LinearLayout mBarRow;
    private LinearLayout mTryBar;
    private View mTryFade;
    private LinearLayout mCard;
    private String mSignature;
    private final ArrayList<Runnable> mRefreshers = new ArrayList<Runnable>();

    /** Title shown large at the top of the page and small in the collapsed bar. */
    protected abstract CharSequence pageTitle();

    /** Add the page's content with {@link #section}, {@link #toggle} and friends. */
    protected abstract void onBuild();

    protected boolean showBack() { return true; }

    /** Dock a text field at the bottom so changes can be tried straight away. */
    protected boolean showTryBar() { return true; }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ui = QUi.from(this);
        mSignature = ui.signature();
        prefs = PreferenceManager.getDefaultSharedPreferences(this);

        Window w = getWindow();
        w.setBackgroundDrawable(new ColorDrawable(ui.page));
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        w.setStatusBarColor(0);
        w.setNavigationBarColor(0);
        if (Build.VERSION.SDK_INT >= 29) w.setNavigationBarContrastEnforced(false);
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                | WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);
        WindowCompat.setDecorFitsSystemWindows(w, false);

        buildScaffold();
        setContentView(mRoot);
        WindowInsetsControllerCompat bars = new WindowInsetsControllerCompat(w, mRoot);
        bars.setAppearanceLightStatusBars(!ui.dark);
        bars.setAppearanceLightNavigationBars(!ui.dark);

        onBuild();
        animateIn();
        prefs.registerOnSharedPreferenceChangeListener(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // The keyboard theme changed while we were away: redraw in its colours.
        if (!QUi.from(this).signature().equals(mSignature)) {
            recreate();
            return;
        }
        refreshRows();
    }

    @Override
    protected void onDestroy() {
        if (prefs != null) prefs.unregisterOnSharedPreferenceChangeListener(this);
        super.onDestroy();
    }

    public void onSharedPreferenceChanged(SharedPreferences sp, String key) {
        new BackupManager(this).dataChanged();
        refreshRows();
    }

    protected void refreshRows() {
        for (Runnable r : mRefreshers) r.run();
    }

    // ---- navigation with Qboard's page transitions ----

    protected void open(Intent intent) {
        startActivity(intent);
        overridePendingTransition(R.anim.q_open_enter, R.anim.q_open_exit);
    }

    protected void open(Class<? extends Activity> cls) {
        open(new Intent(this, cls));
    }

    @Override
    public void finish() {
        super.finish();
        overridePendingTransition(R.anim.q_close_enter, R.anim.q_close_exit);
    }

    // ---- scaffold ----

    private void buildScaffold() {
        mRoot = new FrameLayout(this);
        mRoot.setBackgroundColor(ui.page);

        mScroll = new PageScroll();
        mScroll.setVerticalScrollBarEnabled(false);
        mScroll.setClipToPadding(false);
        mScroll.setFillViewport(true);
        FrameLayout column = new FrameLayout(this);
        mContent = new LinearLayout(this);
        mContent.setOrientation(LinearLayout.VERTICAL);
        int maxW = ui.dp(640);
        int screenW = getResources().getDisplayMetrics().widthPixels;
        column.addView(mContent, new FrameLayout.LayoutParams(
                screenW > maxW ? maxW : -1, -2, Gravity.CENTER_HORIZONTAL));
        mScroll.addView(column, new FrameLayout.LayoutParams(-1, -2));
        mRoot.addView(mScroll, new FrameLayout.LayoutParams(-1, -1));

        TextView big = ui.label(pageTitle(), 34, ui.text);
        big.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        big.setLetterSpacing(-0.02f);
        big.setPadding(ui.dp(8), ui.dp(4), ui.dp(8), ui.dp(14));
        mContent.addView(big);

        // Collapsed top bar.
        mTopBar = new FrameLayout(this);
        mTopBarLine = new View(this);
        mTopBarLine.setBackgroundColor(ui.hairline);
        mTopBarLine.setAlpha(0f);
        mTopBar.addView(mTopBarLine, new FrameLayout.LayoutParams(-1, Math.max(1, ui.dp(0.75f)), Gravity.BOTTOM));
        LinearLayout barRow = mBarRow = new LinearLayout(this);
        barRow.setOrientation(LinearLayout.HORIZONTAL);
        barRow.setGravity(Gravity.CENTER_VERTICAL);
        barRow.setPadding(ui.dp(6), 0, ui.dp(16), 0);
        if (showBack()) {
            ImageView back = new ImageView(this);
            back.setImageDrawable(ui.icon(QUi.IC_BACK, ui.text));
            int p = ui.dp(11);
            back.setPadding(p, p, p, p);
            back.setBackground(ui.ripple(0, 23));
            back.setContentDescription(getString(R.string.q_back));
            back.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { finish(); }
            });
            barRow.addView(back, new LinearLayout.LayoutParams(ui.dp(46), ui.dp(46)));
        }
        mBarTitle = ui.label(pageTitle(), 18, ui.text);
        mBarTitle.setTypeface(QUi.MEDIUM);
        mBarTitle.setSingleLine(true);
        mBarTitle.setEllipsize(TextUtils.TruncateAt.END);
        mBarTitle.setAlpha(0f);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1);
        tlp.leftMargin = ui.dp(showBack() ? 4 : 14);
        barRow.addView(mBarTitle, tlp);
        mTopBar.addView(barRow, new FrameLayout.LayoutParams(-1, ui.dp(56), Gravity.BOTTOM));
        mRoot.addView(mTopBar, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        if (showTryBar()) buildTryBar();

        ViewCompat.setOnApplyWindowInsetsListener(mRoot, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());
            int bottom = Math.max(bars.bottom, ime.bottom);
            mBarRow.setPadding(bars.left + ui.dp(6), 0, bars.right + ui.dp(16), 0);
            mTopBar.getLayoutParams().height = bars.top + ui.dp(56);
            mTopBar.requestLayout();
            if (mTryFade != null) {
                mTryFade.getLayoutParams().height = bottom + ui.dp(54 + 40);
                mTryFade.requestLayout();
            }
            int tryH = 0;
            if (mTryBar != null) {
                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) mTryBar.getLayoutParams();
                lp.bottomMargin = bottom + ui.dp(10);
                mTryBar.setLayoutParams(lp);
                tryH = ui.dp(54 + 14);
            }
            mScroll.setPadding(bars.left + ui.dp(12), bars.top + ui.dp(56),
                    bars.right + ui.dp(12), bottom + tryH + ui.dp(28));
            return insets;
        });
    }

    private void buildTryBar() {
        // Fade the page out behind the field so rows don't collide with it.
        mTryFade = new View(this);
        mTryFade.setBackground(new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.BOTTOM_TOP,
                new int[] { ui.page, QUi.alpha(ui.page, 0xF0), QUi.alpha(ui.page, 0) }));
        mRoot.addView(mTryFade, new FrameLayout.LayoutParams(-1, ui.dp(110), Gravity.BOTTOM));
        mTryBar = new LinearLayout(this);
        mTryBar.setOrientation(LinearLayout.HORIZONTAL);
        mTryBar.setGravity(Gravity.CENTER_VERTICAL);
        mTryBar.setBackground(ui.round(ui.raised, 27));
        mTryBar.setElevation(ui.dp(10));
        mTryBar.setPadding(ui.dp(16), 0, ui.dp(8), 0);
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(ui.icon(QUi.IC_KEYBOARD, ui.accent));
        mTryBar.addView(icon, new LinearLayout.LayoutParams(ui.dp(24), ui.dp(24)));
        final EditText edit = new EditText(this);
        edit.setHint(R.string.q_try_hint);
        edit.setHintTextColor(ui.subtle);
        edit.setTextColor(ui.text);
        ui.size(edit, 16);
        edit.setBackground(null);
        edit.setSingleLine(true);
        edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                | InputType.TYPE_TEXT_FLAG_AUTO_CORRECT);
        edit.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        edit.setPadding(ui.dp(12), 0, ui.dp(8), 0);
        mTryBar.addView(edit, new LinearLayout.LayoutParams(0, -1, 1));
        int maxW = ui.dp(616);
        int screenW = getResources().getDisplayMetrics().widthPixels;
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                screenW - ui.dp(24) > maxW ? maxW : -1, ui.dp(54),
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lp.leftMargin = lp.rightMargin = ui.dp(12);
        mRoot.addView(mTryBar, lp);
    }

    private void animateIn() {
        final int restore = getIntent().getIntExtra(EXTRA_SCROLL, -1);
        if (restore >= 0) {
            // Reopened by restyle(): keep the place, the cross-fade is the animation.
            getIntent().removeExtra(EXTRA_SCROLL);
            mScroll.post(new Runnable() {
                public void run() { mScroll.scrollTo(0, restore); }
            });
            return;
        }
        int n = mContent.getChildCount();
        for (int i = 0; i < n; i++) ui.enter(mContent.getChildAt(i), i);
        if (mTryBar != null) {
            mTryBar.setTranslationY(ui.dp(90));
            mTryBar.animate().translationY(0).setStartDelay(260).setDuration(520)
                    .setInterpolator(QUi.EASE).start();
        }
    }

    /** Scroll view that fades the top bar in as the large title leaves. */
    private final class PageScroll extends ScrollView {
        PageScroll() { super(QActivity.this); }

        @Override
        protected void onScrollChanged(int l, int t, int oldl, int oldt) {
            super.onScrollChanged(l, t, oldl, oldt);
            float f = Math.max(0f, Math.min(1f, (t - ui.dp(18)) / (float) ui.dp(30)));
            mBarTitle.setAlpha(f);
            mBarTitle.setTranslationY((1f - f) * ui.dp(6));
            mTopBar.setBackgroundColor(QUi.alpha(ui.page, Math.round(Math.min(1f, f * 1.3f) * 255)));
            mTopBarLine.setAlpha(f);
        }
    }

    // ---- content builders ----

    protected LinearLayout content() {
        return mContent;
    }

    /** Add any view as its own block between cards. */
    protected void block(View v) {
        mCard = null;
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = ui.dp(14);
        mContent.addView(v, lp);
    }

    /** Start a new card, optionally under a small heading. */
    protected void section(CharSequence title) {
        if (title != null) {
            TextView h = ui.label(title.toString().toUpperCase(Locale.getDefault()), 12.5f, ui.subtle);
            h.setTypeface(QUi.MEDIUM);
            h.setLetterSpacing(0.08f);
            h.setPadding(ui.dp(16), ui.dp(10), ui.dp(16), ui.dp(8));
            mContent.addView(h);
        }
        mCard = new LinearLayout(this);
        mCard.setOrientation(LinearLayout.VERTICAL);
        mCard.setBackground(ui.round(ui.card, 22));
        mCard.setClipToOutline(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = ui.dp(14);
        mContent.addView(mCard, lp);
    }

    /** The card rows are currently being added to (starting one if needed). */
    protected LinearLayout card() {
        if (mCard == null) section(null);
        return mCard;
    }

    /** Add following rows to an existing card (used to refill a card in place). */
    protected void into(LinearLayout card) {
        mCard = card;
    }

    /** Reopen this screen in the new theme's colours with a cross-fade. */
    protected void restyle() {
        Intent i = new Intent(getIntent());
        i.putExtra(EXTRA_SCROLL, mScroll.getScrollY());
        super.finish();
        startActivity(i);
        overridePendingTransition(R.anim.q_fade_in, R.anim.q_fade_out);
    }

    private static final String EXTRA_SCROLL = "q_scroll";

    /** Small explanatory text under the previous card. */
    protected TextView note(CharSequence text) {
        TextView n = ui.label(text, 13, ui.subtle);
        n.setLineSpacing(ui.dp(2), 1f);
        n.setPadding(ui.dp(16), 0, ui.dp(16), ui.dp(16));
        mCard = null;
        mContent.addView(n);
        // Sit closer to the card it explains.
        ((LinearLayout.LayoutParams) n.getLayoutParams()).topMargin = -ui.dp(6);
        return n;
    }

    /** One line in a card. */
    final class Row {
        final LinearLayout view;
        final TextView title, summary;
        final LinearLayout texts;
        final FrameLayout trailing;
        QSwitch toggle;
        private String mDepKey;
        private boolean mDepDefault, mDepInverse;

        Row(String iconPath, CharSequence titleText, CharSequence summaryText) {
            if (mCard == null) section(null);
            if (mCard.getChildCount() > 0) {
                View line = new View(QActivity.this);
                line.setBackgroundColor(ui.hairline);
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, Math.max(1, ui.dp(0.75f)));
                dlp.leftMargin = ui.dp(iconPath != null ? 66 : 18);
                mCard.addView(line, dlp);
            }
            view = new LinearLayout(QActivity.this);
            view.setOrientation(LinearLayout.HORIZONTAL);
            view.setGravity(Gravity.CENTER_VERTICAL);
            view.setMinimumHeight(ui.dp(60));
            view.setPadding(ui.dp(18), ui.dp(13), ui.dp(14), ui.dp(13));
            if (iconPath != null) {
                ImageView iv = new ImageView(QActivity.this);
                iv.setImageDrawable(ui.icon(iconPath, ui.accent));
                iv.setBackground(ui.round(ui.accentSoft, 11));
                int p = ui.dp(8);
                iv.setPadding(p, p, p, p);
                LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(ui.dp(36), ui.dp(36));
                ilp.rightMargin = ui.dp(14);
                ilp.leftMargin = -ui.dp(2);
                view.addView(iv, ilp);
            }
            texts = new LinearLayout(QActivity.this);
            texts.setOrientation(LinearLayout.VERTICAL);
            title = ui.label(titleText, 16.5f, ui.text);
            texts.addView(title);
            summary = ui.label("", 13.5f, ui.subtle);
            summary.setLineSpacing(ui.dp(2), 1f);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, -2);
            slp.topMargin = ui.dp(3);
            texts.addView(summary, slp);
            setSummary(summaryText);
            view.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));
            trailing = new FrameLayout(QActivity.this);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-2, -2);
            tlp.leftMargin = ui.dp(10);
            view.addView(trailing, tlp);
            mCard.addView(view, new LinearLayout.LayoutParams(-1, -2));
        }

        void setSummary(CharSequence s) {
            boolean empty = s == null || s.length() == 0;
            summary.setVisibility(empty ? View.GONE : View.VISIBLE);
            if (!empty && !TextUtils.equals(summary.getText(), s)) summary.setText(s);
        }

        void chevron() {
            ImageView iv = new ImageView(QActivity.this);
            iv.setImageDrawable(ui.icon(QUi.IC_CHEVRON, QUi.alpha(ui.text, 0x66)));
            trailing.addView(iv, new FrameLayout.LayoutParams(ui.dp(22), ui.dp(22)));
        }

        void onClick(final Runnable r) {
            view.setBackground(ui.rippleRect());
            view.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { r.run(); }
            });
        }

        /** Grey this row out unless the given switch is on. */
        Row dependsOn(String key, boolean def) {
            mDepKey = key;
            mDepDefault = def;
            applyDependency();
            return this;
        }

        /** Grey this row out while the given switch is on. */
        Row disabledBy(String key, boolean def) {
            mDepInverse = true;
            return dependsOn(key, def);
        }

        void applyDependency() {
            if (mDepKey == null) return;
            boolean on = prefs.getBoolean(mDepKey, mDepDefault);
            setEnabled(mDepInverse ? !on : on);
        }

        void setEnabled(boolean enabled) {
            if (view.isEnabled() == enabled && view.getAlpha() == (enabled ? 1f : 0.4f)) return;
            view.setEnabled(enabled);
            setTreeEnabled(view, enabled);
            view.animate().alpha(enabled ? 1f : 0.4f).setDuration(220).start();
        }

        private void setTreeEnabled(View v, boolean enabled) {
            v.setEnabled(enabled);
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) setTreeEnabled(g.getChildAt(i), enabled);
            }
        }
    }

    /** A row that opens something. */
    protected Row link(String iconPath, CharSequence title, CharSequence summary, Runnable action) {
        Row row = new Row(iconPath, title, summary);
        row.chevron();
        row.onClick(action);
        return row;
    }

    /** A row that only shows information. */
    protected Row info(String iconPath, CharSequence title, CharSequence summary) {
        return new Row(iconPath, title, summary);
    }

    /** On/off switch stored as a boolean preference. */
    protected Row toggle(String key, CharSequence title, CharSequence summary, boolean def) {
        return toggle(key, title, summary, summary, def, null);
    }

    interface OnToggle {
        /** Return false to refuse the change. */
        boolean onToggle(boolean newValue);
    }

    protected Row toggle(final String key, CharSequence title, final CharSequence summaryOn,
            final CharSequence summaryOff, final boolean def, final OnToggle listener) {
        final Row row = new Row(null, title, null);
        final QSwitch sw = new QSwitch(ui);
        row.toggle = sw;
        row.trailing.addView(sw);
        final Runnable refresh = new Runnable() {
            public void run() {
                boolean on = prefs.getBoolean(key, def);
                sw.setChecked(on, sw.isShown());
                row.setSummary(on ? summaryOn : summaryOff);
                row.applyDependency();
            }
        };
        boolean on = prefs.getBoolean(key, def);
        sw.setChecked(on, false);
        row.setSummary(on ? summaryOn : summaryOff);
        mRefreshers.add(refresh);
        row.view.setBackground(ui.rippleRect());
        row.view.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View v, MotionEvent e) {
                int a = e.getActionMasked();
                if (a == MotionEvent.ACTION_DOWN) sw.setHeld(true);
                else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) sw.setHeld(false);
                return false;
            }
        });
        row.view.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                boolean next = !prefs.getBoolean(key, def);
                if (listener != null && !listener.onToggle(next)) return;
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                prefs.edit().putBoolean(key, next).apply();
                refresh.run();
            }
        });
        return row;
    }

    /** One-of-many choice stored as a string preference; opens a sheet. */
    protected Row choice(final String key, final CharSequence title, final CharSequence[] entries,
            final CharSequence[] values, final String def) {
        final Row row = new Row(null, title, null);
        row.chevron();
        final Runnable refresh = new Runnable() {
            public void run() {
                int i = indexOf(values, readString(key, def));
                row.setSummary(i >= 0 && i < entries.length ? entries[i] : "");
                row.applyDependency();
            }
        };
        refresh.run();
        mRefreshers.add(refresh);
        row.onClick(new Runnable() {
            public void run() {
                QSheet.choice(QActivity.this, ui, title, entries,
                        indexOf(values, readString(key, def)), new QSheet.OnPick() {
                    public void onPick(int index) {
                        prefs.edit().putString(key, values[index].toString()).apply();
                        refresh.run();
                    }
                });
            }
        });
        return row;
    }

    protected Row choice(String key, CharSequence title, int entriesRes, int valuesRes, String def) {
        return choice(key, title, getResources().getTextArray(entriesRes),
                getResources().getTextArray(valuesRes), def);
    }

    /** Short text stored as a string preference; opens a sheet with a text field. */
    protected Row text(final String key, final CharSequence title, final CharSequence message,
            final String def) {
        final Row row = new Row(null, title, null);
        row.chevron();
        final Runnable refresh = new Runnable() {
            public void run() {
                row.setSummary(readString(key, def));
                row.applyDependency();
            }
        };
        refresh.run();
        mRefreshers.add(refresh);
        row.onClick(new Runnable() {
            public void run() {
                QSheet.text(QActivity.this, ui, title, message, readString(key, def),
                        new QSheet.OnText() {
                    public void onText(String value) {
                        prefs.edit().putString(key, value).apply();
                        refresh.run();
                    }
                });
            }
        });
        return row;
    }

    interface OnSlide { void onSlide(float value); }

    /** How a slider maps its track to numbers and shows them. */
    static final class Range {
        final float min, max, step;
        final boolean log, percent;
        final String format;

        Range(float min, float max, float step, boolean log, boolean percent, String format) {
            this.min = min; this.max = max; this.step = step;
            this.log = log; this.percent = percent; this.format = format;
        }

        float valueAt(float f) {
            float v;
            if (log) {
                v = (float) Math.exp(Math.log(min) + f * (Math.log(max) - Math.log(min)));
            } else {
                float delta = f * (max - min);
                if (step != 0f) delta = Math.round(delta / step) * step;
                v = min + delta;
            }
            // Two significant digits read better and match values saved by older versions.
            v = Float.valueOf(String.format(Locale.US, "%.2g", v));
            return Math.max(min, Math.min(max, v));
        }

        float fractionOf(float v) {
            v = Math.max(min, Math.min(max, v));
            if (log) return (float) ((Math.log(v) - Math.log(min)) / (Math.log(max) - Math.log(min)));
            return (v - min) / (max - min);
        }

        String show(float v) {
            if (percent) return Math.round(v * 100) + "%";
            if (format != null) return String.format(format, v);
            return Float.toString(v);
        }
    }

    private static final Pattern FLOAT_RE = Pattern.compile("(\\d+\\.?\\d*).*");

    static float parseFloat(String s, float def) {
        if (s == null) return def;
        Matcher m = FLOAT_RE.matcher(s.trim());
        if (!m.matches()) return def;
        try {
            return Float.valueOf(m.group(1));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    /** Number stored as a string preference (as older versions did), set by dragging. */
    protected Row slider(final String key, CharSequence title, final Range range, final String def,
            final OnSlide live) {
        final Row row = new Row(null, title, null);
        // Rebuild the row as: [title ......... value] over a full-width slider.
        row.view.setOrientation(LinearLayout.VERTICAL);
        row.view.setGravity(Gravity.NO_GRAVITY);
        row.view.removeAllViews();
        row.view.setPadding(ui.dp(18), ui.dp(14), ui.dp(14), ui.dp(4));
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        ((ViewGroup) row.title.getParent()).removeView(row.title);
        top.addView(row.title, new LinearLayout.LayoutParams(0, -2, 1));
        final TextView value = ui.label("", 15, ui.accent);
        value.setTypeface(QUi.MEDIUM);
        value.setPadding(ui.dp(10), 0, ui.dp(4), 0);
        top.addView(value);
        row.view.addView(top, new LinearLayout.LayoutParams(-1, -2));
        final QSlider slider = new QSlider(ui);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, -2);
        slp.leftMargin = -ui.dp(12);
        slp.rightMargin = -ui.dp(8);
        row.view.addView(slider, slp);

        final Runnable refresh = new Runnable() {
            public void run() {
                float v = parseFloat(readString(key, def), parseFloat(def, range.min));
                slider.setFraction(range.fractionOf(v));
                value.setText(range.show(Math.max(range.min, Math.min(range.max, v))));
                row.applyDependency();
            }
        };
        refresh.run();
        mRefreshers.add(refresh);
        slider.setListener(new QSlider.Listener() {
            private float mLast = Float.NaN;

            public void onSlide(float fraction) {
                float v = range.valueAt(fraction);
                value.setText(range.show(v));
                if (v != mLast) {
                    mLast = v;
                    if (live != null) live.onSlide(v);
                }
            }

            public void onRelease(float fraction) {
                float v = range.valueAt(fraction);
                prefs.edit().putString(key, Float.toString(v)).apply();
                slider.setFraction(range.fractionOf(v));
                value.setText(range.show(v));
            }
        });
        return row;
    }

    protected String readString(String key, String def) {
        try {
            String v = prefs.getString(key, def);
            return v != null ? v : def;
        } catch (ClassCastException e) {
            return def;
        }
    }

    static int indexOf(CharSequence[] values, String v) {
        if (v == null) return -1;
        for (int i = 0; i < values.length; i++) {
            if (v.equals(values[i].toString())) return i;
        }
        return -1;
    }
}
