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
import android.app.Dialog;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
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

/**
 * A bottom sheet that slides up over a dimmed page. Used for every choice,
 * text entry and confirmation in Qboard's settings instead of system dialogs.
 */
final class QSheet extends Dialog {
    interface OnPick { void onPick(int index); }
    interface OnText { void onText(String value); }

    private final QUi mUi;
    private final FrameLayout mRoot;
    private final View mScrim;
    private final LinearLayout mPanel;
    final LinearLayout body;
    private boolean mClosing;

    QSheet(Activity activity, QUi ui, CharSequence title, CharSequence message) {
        super(activity, android.R.style.Theme_Translucent_NoTitleBar);
        mUi = ui;
        mRoot = new FrameLayout(activity);
        mScrim = new View(activity);
        mScrim.setBackgroundColor(ui.dark ? 0x99000000 : 0x66000000);
        mScrim.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { dismiss(); }
        });
        mRoot.addView(mScrim, new FrameLayout.LayoutParams(-1, -1));

        mPanel = new LinearLayout(activity);
        mPanel.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(ui.raised);
        float r = ui.dp(28);
        bg.setCornerRadii(new float[] { r, r, r, r, 0, 0, 0, 0 });
        mPanel.setBackground(bg);
        mPanel.setClickable(true);
        mPanel.setElevation(ui.dp(16));

        View handle = new View(activity);
        handle.setBackground(ui.round(ui.faint, 3));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(ui.dp(40), ui.dp(5));
        hlp.gravity = Gravity.CENTER_HORIZONTAL;
        hlp.topMargin = ui.dp(10);
        mPanel.addView(handle, hlp);

        if (title != null) {
            TextView t = ui.label(title, 20, ui.text);
            t.setTypeface(QUi.MEDIUM);
            t.setPadding(ui.dp(24), ui.dp(18), ui.dp(24), ui.dp(message != null ? 6 : 12));
            mPanel.addView(t);
        }
        if (message != null) {
            TextView m = ui.label(message, 15, ui.subtle);
            m.setLineSpacing(ui.dp(3), 1f);
            m.setPadding(ui.dp(24), title == null ? ui.dp(20) : 0, ui.dp(24), ui.dp(14));
            mPanel.addView(m);
        }

        ScrollView scroll = new ScrollView(activity) {
            @Override
            protected void onMeasure(int w, int h) {
                // Never taller than about two thirds of the screen.
                int max = Math.round(getResources().getDisplayMetrics().heightPixels * 0.62f);
                super.onMeasure(w, MeasureSpec.makeMeasureSpec(max, MeasureSpec.AT_MOST));
            }
        };
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(ui.dp(12), 0, ui.dp(12), ui.dp(12));
        scroll.addView(body, new FrameLayout.LayoutParams(-1, -2));
        mPanel.addView(scroll, new LinearLayout.LayoutParams(-1, -2));

        int maxW = ui.dp(560);
        int screenW = activity.getResources().getDisplayMetrics().widthPixels;
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(
                screenW > maxW ? maxW : -1, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        mRoot.addView(mPanel, plp);
        setContentView(mRoot);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Window w = getWindow();
        w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        w.setStatusBarColor(0);
        w.setNavigationBarColor(0);
        w.setWindowAnimations(0);
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        WindowCompat.setDecorFitsSystemWindows(w, false);
        new WindowInsetsControllerCompat(w, mRoot).setAppearanceLightNavigationBars(!mUi.dark);
        ViewCompat.setOnApplyWindowInsetsListener(mRoot, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.ime() | WindowInsetsCompat.Type.displayCutout());
            mPanel.setPadding(0, 0, 0, bars.bottom);
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) mPanel.getLayoutParams();
            lp.topMargin = bars.top + mUi.dp(24);
            mPanel.setLayoutParams(lp);
            return insets;
        });
    }

    @Override
    public void show() {
        super.show();
        mScrim.setAlpha(0f);
        mPanel.setVisibility(View.INVISIBLE);
        mPanel.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            public boolean onPreDraw() {
                mPanel.getViewTreeObserver().removeOnPreDrawListener(this);
                mPanel.setTranslationY(mPanel.getHeight());
                mPanel.setVisibility(View.VISIBLE);
                mPanel.animate().translationY(0).setDuration(380).setInterpolator(QUi.EASE).start();
                mScrim.animate().alpha(1f).setDuration(260).start();
                return true;
            }
        });
    }

    @Override
    public void dismiss() {
        if (mClosing) return;
        mClosing = true;
        mScrim.animate().alpha(0f).setDuration(200).start();
        mPanel.animate().translationY(mPanel.getHeight()).setDuration(240)
                .setInterpolator(new android.view.animation.AccelerateInterpolator(1.4f))
                .withEndAction(new Runnable() {
                    public void run() {
                        try {
                            QSheet.super.dismiss();
                        } catch (RuntimeException e) {
                            // The activity went away mid-animation; nothing to close.
                        }
                    }
                }).start();
    }

    /** A full-width pill button for the bottom of a sheet. */
    TextView button(CharSequence label, boolean primary, int color) {
        TextView b = mUi.label(label, 16, primary ? QTheme.contrastOn(color) : color);
        b.setTypeface(QUi.MEDIUM);
        b.setGravity(Gravity.CENTER);
        b.setBackground(mUi.ripple(primary ? color : QUi.alpha(color, 0x1F), 16));
        b.setMinHeight(mUi.dp(52));
        b.setPadding(mUi.dp(16), mUi.dp(12), mUi.dp(16), mUi.dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(mUi.dp(8), mUi.dp(8), mUi.dp(8), 0);
        b.setLayoutParams(lp);
        QUi.pressable(b, 0.97f);
        return b;
    }

    // ---- ready-made sheets ----

    /** Pick one of several options; the current one carries a tick. */
    static void choice(Activity a, final QUi ui, CharSequence title, CharSequence[] entries,
            int selected, final OnPick onPick) {
        final QSheet sheet = new QSheet(a, ui, title, null);
        for (int i = 0; i < entries.length; i++) {
            final int index = i;
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(ui.dp(54));
            row.setPadding(ui.dp(14), ui.dp(10), ui.dp(12), ui.dp(10));
            boolean on = i == selected;
            row.setBackground(ui.ripple(on ? ui.accentSoft : 0, 16));
            TextView label = ui.label(entries[i], 16, on ? ui.accent : ui.text);
            if (on) label.setTypeface(QUi.MEDIUM);
            label.setLineSpacing(ui.dp(2), 1f);
            row.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
            final ImageView tick = new ImageView(a);
            tick.setImageDrawable(ui.icon(QUi.IC_CHECK, ui.accent));
            tick.setVisibility(on ? View.VISIBLE : View.INVISIBLE);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(ui.dp(22), ui.dp(22));
            tlp.leftMargin = ui.dp(10);
            row.addView(tick, tlp);
            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    tick.setVisibility(View.VISIBLE);
                    tick.setScaleX(0f);
                    tick.setScaleY(0f);
                    tick.animate().scaleX(1f).scaleY(1f).setDuration(220)
                            .setInterpolator(QUi.SPRING).start();
                    onPick.onPick(index);
                    v.postDelayed(new Runnable() {
                        public void run() { sheet.dismiss(); }
                    }, 170);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = ui.dp(2);
            sheet.body.addView(row, lp);
        }
        sheet.show();
    }

    /** Edit a short piece of text. */
    static void text(Activity a, final QUi ui, CharSequence title, CharSequence message,
            String value, final OnText onText) {
        final QSheet sheet = new QSheet(a, ui, title, message);
        final EditText edit = new EditText(a);
        edit.setText(value);
        edit.setSelection(edit.getText().length());
        edit.setSingleLine(true);
        edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        edit.setImeOptions(EditorInfo.IME_ACTION_DONE);
        ui.size(edit, 18);
        edit.setTextColor(ui.text);
        edit.setTypeface(Typeface.MONOSPACE);
        edit.setBackground(ui.round(ui.faint, 14));
        edit.setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(14));
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(-1, -2);
        elp.setMargins(ui.dp(8), ui.dp(4), ui.dp(8), ui.dp(4));
        sheet.body.addView(edit, elp);
        TextView save = sheet.button(a.getString(R.string.q_save), true, ui.accent);
        final Runnable commit = new Runnable() {
            public void run() {
                onText.onText(edit.getText().toString());
                sheet.dismiss();
            }
        };
        save.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { commit.run(); }
        });
        edit.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            public boolean onEditorAction(TextView v, int actionId, android.view.KeyEvent event) {
                commit.run();
                return true;
            }
        });
        sheet.body.addView(save);
        sheet.show();
    }

    /** Ask before doing something; {@code danger} paints the action red. */
    static void confirm(Activity a, QUi ui, CharSequence title, CharSequence message,
            CharSequence action, boolean danger, final Runnable onConfirm) {
        final QSheet sheet = new QSheet(a, ui, title, message);
        TextView ok = sheet.button(action, true, danger ? ui.danger : ui.accent);
        ok.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                sheet.dismiss();
                if (onConfirm != null) onConfirm.run();
            }
        });
        sheet.body.addView(ok);
        TextView cancel = sheet.button(a.getString(R.string.q_cancel), false, ui.text);
        cancel.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { sheet.dismiss(); }
        });
        sheet.body.addView(cancel);
        sheet.show();
    }

    /** Tell the user something; one button to close. */
    static void message(Activity a, QUi ui, CharSequence title, CharSequence message) {
        final QSheet sheet = new QSheet(a, ui, title, message);
        TextView ok = sheet.button(a.getString(R.string.q_ok), false, ui.accent);
        ok.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { sheet.dismiss(); }
        });
        sheet.body.addView(ok);
        sheet.show();
    }
}
