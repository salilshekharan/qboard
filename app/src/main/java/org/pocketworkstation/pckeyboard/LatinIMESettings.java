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

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.HashMap;
import java.util.Map;

/**
 * Qboard's home and settings. One activity shows any of the pages, chosen by
 * the {@link #EXTRA_PAGE} extra: the home page (setup, live preview and the
 * list of settings areas) or one settings area.
 */
public class LatinIMESettings extends QActivity {
    static final String EXTRA_PAGE = "page";
    static final String PAGE_HOME = "home";
    static final String PAGE_LOOK = "look";
    static final String PAGE_TYPING = "typing";
    static final String PAGE_KEYS = "keys";
    static final String PAGE_FEEDBACK = "feedback";
    static final String PAGE_GESTURES = "gestures";
    static final String PAGE_ADVANCED = "advanced";
    static final String PAGE_ABOUT = "about";
    static final String PAGE_WORDS = "words";

    /* package */ static final String PREF_SETTINGS_KEY = "settings_key";
    static final String INPUT_CONNECTION_INFO = "input_connection_info";
    private static final String REPO_URL = "https://github.com/salilshekharan/qboard";
    private static final int REQUEST_CONTACTS = 1;

    private String mPage;
    private Row mContactsRow;

    // Home page state.
    private LinearLayout mSetupCard;
    private int mSetupState = -1;
    private ThemePreviewView mDemo;
    private final Handler mHandler = new Handler();
    private int mDemoPhrase, mDemoChar;
    private boolean mDemoRunning;

    /** Page shown when the intent names none. */
    protected String defaultPage() {
        return PAGE_HOME;
    }

    private String page() {
        if (mPage == null) {
            mPage = getIntent().getStringExtra(EXTRA_PAGE);
            if (mPage == null) mPage = defaultPage();
        }
        return mPage;
    }

    private boolean isHome() {
        return PAGE_HOME.equals(page());
    }

    @Override
    protected boolean showBack() {
        return !isHome();
    }

    @Override
    protected boolean showTryBar() {
        return !PAGE_ABOUT.equals(page());
    }

    @Override
    protected CharSequence pageTitle() {
        String p = page();
        if (PAGE_LOOK.equals(p)) return getString(R.string.q_page_look);
        if (PAGE_TYPING.equals(p)) return getString(R.string.q_page_typing);
        if (PAGE_KEYS.equals(p)) return getString(R.string.q_page_keys);
        if (PAGE_FEEDBACK.equals(p)) return getString(R.string.q_page_feedback);
        if (PAGE_GESTURES.equals(p)) return getString(R.string.q_page_gestures);
        if (PAGE_ADVANCED.equals(p)) return getString(R.string.q_page_advanced);
        if (PAGE_ABOUT.equals(p)) return getString(R.string.q_page_about);
        if (PAGE_WORDS.equals(p)) return getString(R.string.q_page_words);
        return getString(R.string.english_ime_name);
    }

    @Override
    protected void onBuild() {
        String p = page();
        if (PAGE_LOOK.equals(p)) buildLook();
        else if (PAGE_TYPING.equals(p)) buildTyping();
        else if (PAGE_KEYS.equals(p)) buildKeys();
        else if (PAGE_FEEDBACK.equals(p)) buildFeedback();
        else if (PAGE_GESTURES.equals(p)) buildGestures();
        else if (PAGE_ADVANCED.equals(p)) buildAdvanced();
        else if (PAGE_ABOUT.equals(p)) buildAbout();
        else if (PAGE_WORDS.equals(p)) buildWords();
        else buildHome();
    }

    private void openPage(String page) {
        Intent i = new Intent(this, LatinIMESettings.class);
        i.putExtra(EXTRA_PAGE, page);
        open(i);
    }

    private Runnable pageLink(final String page) {
        return new Runnable() {
            public void run() { openPage(page); }
        };
    }

    private String s(int id) {
        return getString(id);
    }

    private boolean bool(int id) {
        return getResources().getBoolean(id);
    }

    // ---------------------------------------------------------------- home

    private void buildHome() {
        // Live preview of the current theme, typing by itself.
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setBackground(ui.round(ui.card, 26));
        hero.setPadding(ui.dp(14), ui.dp(14), ui.dp(14), ui.dp(16));
        mDemo = new ThemePreviewView(this);
        mDemo.setTheme(ui.theme);
        hero.addView(mDemo, new LinearLayout.LayoutParams(-1, -2));
        TextView tagline = ui.label(s(R.string.q_tagline), 15, ui.subtle);
        tagline.setLineSpacing(ui.dp(3), 1f);
        tagline.setPadding(ui.dp(6), ui.dp(14), ui.dp(6), 0);
        hero.addView(tagline);
        hero.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { open(ThemeGalleryActivity.class); }
        });
        QUi.pressable(hero, 0.985f);
        block(hero);

        // Setup steps, or a quiet "ready" line once both are done.
        section(null);
        mSetupCard = card();
        fillSetup(false);

        section(s(R.string.q_home_personalize));
        link(QUi.IC_PALETTE, s(R.string.title_theme_gallery), ui.theme.name, new Runnable() {
            public void run() { open(ThemeGalleryActivity.class); }
        });
        link(QUi.IC_KEYBOARD, s(R.string.q_page_look), s(R.string.q_page_look_summary), pageLink(PAGE_LOOK));
        link(QUi.IC_LANGUAGE, s(R.string.language_selection_title), s(R.string.q_languages_summary),
                new Runnable() {
            public void run() { open(InputLanguageSelection.class); }
        });

        section(s(R.string.q_home_typing));
        link(QUi.IC_TEXT, s(R.string.q_page_typing), s(R.string.q_page_typing_summary), pageLink(PAGE_TYPING));
        link(QUi.IC_TUNE, s(R.string.q_page_keys), s(R.string.q_page_keys_summary), pageLink(PAGE_KEYS));
        link(QUi.IC_VIBRATION, s(R.string.q_page_feedback), s(R.string.q_page_feedback_summary), pageLink(PAGE_FEEDBACK));
        link(QUi.IC_GESTURE, s(R.string.q_page_gestures), s(R.string.q_page_gestures_summary), pageLink(PAGE_GESTURES));

        section(s(R.string.q_home_more));
        link(QUi.IC_CODE, s(R.string.q_page_advanced), s(R.string.q_page_advanced_summary), pageLink(PAGE_ADVANCED));
        link(QUi.IC_INFO, s(R.string.q_page_about), getString(R.string.q_about_version, versionName()), pageLink(PAGE_ABOUT));

        // Privacy promise.
        LinearLayout privacy = new LinearLayout(this);
        privacy.setOrientation(LinearLayout.HORIZONTAL);
        privacy.setGravity(Gravity.CENTER_VERTICAL);
        privacy.setPadding(ui.dp(16), ui.dp(4), ui.dp(16), ui.dp(8));
        ImageView shield = new ImageView(this);
        shield.setImageDrawable(ui.icon(QUi.IC_SHIELD, ui.subtle));
        privacy.addView(shield, new LinearLayout.LayoutParams(ui.dp(18), ui.dp(18)));
        TextView promise = ui.label(s(R.string.q_privacy_short), 13, ui.subtle);
        promise.setLineSpacing(ui.dp(2), 1f);
        promise.setPadding(ui.dp(10), 0, 0, 0);
        privacy.addView(promise, new LinearLayout.LayoutParams(0, -2, 1));
        block(privacy);
    }

    /** 0 = not enabled, 1 = enabled but not selected, 2 = ready. */
    private int setupState() {
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        boolean enabled = false;
        try {
            for (InputMethodInfo info : imm.getEnabledInputMethodList()) {
                if (getPackageName().equals(info.getPackageName())) enabled = true;
            }
        } catch (RuntimeException e) {
            enabled = true;
        }
        if (!enabled) return 0;
        String current = Settings.Secure.getString(getContentResolver(),
                Settings.Secure.DEFAULT_INPUT_METHOD);
        return current != null && current.startsWith(getPackageName() + "/") ? 2 : 1;
    }

    private void fillSetup(boolean animate) {
        if (mSetupCard == null) return;
        int state = setupState();
        if (state == mSetupState) return;
        mSetupState = state;
        mSetupCard.removeAllViews();
        into(mSetupCard);
        if (state == 2) {
            Row ready = info(null, s(R.string.q_setup_ready), s(R.string.q_setup_ready_summary));
            ready.view.addView(stepBadge(0, true), 0);
            // Android hides this list deep in system settings; link to it so
            // Qboard can be switched off again from here (issue #1).
            link(null, s(R.string.q_setup_manage), s(R.string.q_setup_manage_summary), new Runnable() {
                public void run() {
                    startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS));
                }
            });
        } else {
            setupStep(1, state >= 1, state == 0, s(R.string.q_setup_enable), s(R.string.q_setup_enable_summary),
                    s(R.string.q_setup_enable_action), new Runnable() {
                public void run() {
                    startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS));
                }
            });
            setupStep(2, false, state == 1, s(R.string.q_setup_select), s(R.string.q_setup_select_summary),
                    s(R.string.q_setup_select_action), new Runnable() {
                public void run() {
                    ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).showInputMethodPicker();
                }
            });
        }
        if (animate) {
            mSetupCard.setAlpha(0.3f);
            mSetupCard.setScaleX(0.97f);
            mSetupCard.setScaleY(0.97f);
            mSetupCard.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(420)
                    .setInterpolator(QUi.SPRING).start();
        }
    }

    private void setupStep(int number, boolean done, boolean current, String title, String summary,
            String action, final Runnable run) {
        Row row = info(null, title, done ? null : summary);
        row.view.addView(stepBadge(number, done), 0);
        if (!done && !current) row.view.setAlpha(0.45f);
        if (current) {
            TextView go = ui.label(action, 14.5f, ui.onAccent);
            go.setTypeface(QUi.MEDIUM);
            go.setBackground(ui.ripple(ui.accent, 20));
            go.setPadding(ui.dp(16), ui.dp(10), ui.dp(16), ui.dp(10));
            go.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { run.run(); }
            });
            QUi.pressable(go, 0.94f);
            row.trailing.addView(go);
        }
    }

    /** Numbered circle that becomes a filled tick when the step is done. */
    private View stepBadge(int number, boolean done) {
        FrameLayout badge = new FrameLayout(this);
        badge.setBackground(ui.round(done ? ui.accent : ui.accentSoft, 16));
        if (done) {
            ImageView tick = new ImageView(this);
            tick.setImageDrawable(ui.icon(QUi.IC_CHECK, ui.onAccent));
            badge.addView(tick, new FrameLayout.LayoutParams(ui.dp(18), ui.dp(18), Gravity.CENTER));
        } else {
            TextView n = ui.label(Integer.toString(number), 15, ui.accent);
            n.setTypeface(QUi.MEDIUM);
            n.setGravity(Gravity.CENTER);
            badge.addView(n, new FrameLayout.LayoutParams(-1, -1));
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ui.dp(32), ui.dp(32));
        lp.rightMargin = ui.dp(14);
        badge.setLayoutParams(lp);
        return badge;
    }

    private static final String[] DEMO_PHRASES = { "hello", "type your way", "made for power users" };

    private final Runnable mDemoTick = new Runnable() {
        public void run() {
            if (!mDemoRunning || mDemo == null) return;
            String phrase = DEMO_PHRASES[mDemoPhrase % DEMO_PHRASES.length];
            long next;
            if (mDemoChar < phrase.length()) {
                mDemoChar++;
                mDemo.setDemo(phrase.substring(0, mDemoChar), phrase.charAt(mDemoChar - 1));
                mHandler.postDelayed(mDemoRelease, 95);
                next = mDemoChar == phrase.length() ? 1700 : 150;
            } else {
                mDemoChar = 0;
                mDemoPhrase++;
                mDemo.setDemo("", (char) 0);
                next = 500;
            }
            mHandler.postDelayed(this, next);
        }
    };

    private final Runnable mDemoRelease = new Runnable() {
        public void run() {
            if (mDemo != null) mDemo.releaseDemoKey();
        }
    };

    @Override
    protected void onResume() {
        super.onResume();
        if (isHome()) {
            fillSetup(mSetupState >= 0);
            if (!mDemoRunning && mDemo != null) {
                mDemoRunning = true;
                mHandler.postDelayed(mDemoTick, 900);
            }
        }
        if (mContactsRow != null && prefs.getBoolean(LatinIME.PREF_CONTACT_SUGGESTIONS, false)
                && !hasContactsPermission()) {
            prefs.edit().putBoolean(LatinIME.PREF_CONTACT_SUGGESTIONS, false).apply();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        mDemoRunning = false;
        mHandler.removeCallbacks(mDemoTick);
        mHandler.removeCallbacks(mDemoRelease);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        // The keyboard picker is a system dialog: check again when it closes.
        if (hasFocus && isHome()) fillSetup(true);
    }

    // ---------------------------------------------------------- appearance

    private void buildLook() {
        section(null);
        link(QUi.IC_PALETTE, s(R.string.title_theme_gallery), ui.theme.name, new Runnable() {
            public void run() { open(ThemeGalleryActivity.class); }
        });

        section(s(R.string.q_sec_size));
        toggle("pref_auto_key_size", s(R.string.title_auto_key_size), s(R.string.summary_auto_key_size), true);
        slider(LatinIME.PREF_HEIGHT_PORTRAIT, s(R.string.title_keyboard_height_portrait),
                new Range(15, 75, 1, false, false, "%.0f%%"), s(R.string.default_height_portrait), null)
                .disabledBy("pref_auto_key_size", true);
        slider(LatinIME.PREF_HEIGHT_LANDSCAPE, s(R.string.title_keyboard_height_landscape),
                new Range(15, 75, 1, false, false, "%.0f%%"), s(R.string.default_height_landscape), null)
                .disabledBy("pref_auto_key_size", true);

        section(s(R.string.q_sec_layout));
        choice("pref_keyboard_mode_portrait", s(R.string.title_keyboard_mode_portrait),
                R.array.keyboard_mode_entries, R.array.keyboard_mode_values,
                s(R.string.default_keyboard_mode_portrait));
        choice("pref_keyboard_mode_landscape", s(R.string.title_keyboard_mode_landscape),
                R.array.keyboard_mode_entries, R.array.keyboard_mode_values,
                s(R.string.default_keyboard_mode_landscape));
        slider("pref_top_row_scale", s(R.string.title_top_row_scale),
                new Range(0.5f, 1.0f, 0.05f, false, true, null), "1.0", null);

        section(s(R.string.q_sec_labels));
        choice(LatinIME.PREF_HINT_MODE, s(R.string.title_hint_mode), R.array.hint_modes,
                R.array.hint_modes_values, s(R.string.default_hint_mode));
        choice(GlobalKeyboardSettings.PREF_HINT_COLOR, s(R.string.q_hint_color), R.array.q_hint_color_entries,
                R.array.q_hint_color_values, GlobalKeyboardSettings.HINT_COLOR_ACCENT);
        slider("pref_label_scale_v2", s(R.string.title_label_scale),
                new Range(0.5f, 2.0f, 0, true, true, null), "1.0", null);

        section(s(R.string.title_qbar));
        toggle("qbar_enabled", s(R.string.title_qbar), s(R.string.summary_qbar), true);
        toggle(LatinIME.PREF_SUGGESTIONS_IN_LANDSCAPE, s(R.string.title_suggestions_in_landscape),
                s(R.string.summary_suggestions_in_landscape_true),
                s(R.string.summary_suggestions_in_landscape_false),
                bool(R.bool.default_suggestions_in_landscape), null);
        slider("pref_candidate_scale", s(R.string.title_candidate_scale),
                new Range(0.5f, 2.0f, 0, true, true, null), "1.0", null);
    }

    // -------------------------------------------------------------- typing

    // ---------------------------------------------------------------- your words
    private void buildWords() {
        QWords.init(this);
        section(null);
        link(QUi.IC_ADD, s(R.string.q_words_add), s(R.string.q_words_add_message), new Runnable() {
            public void run() {
                QSheet.text(LatinIMESettings.this, ui, s(R.string.q_words_add),
                        s(R.string.q_words_add_message), "", new QSheet.OnText() {
                    public void onText(String value) {
                        String word = value == null ? "" : value.trim();
                        if (word.length() == 0) return;
                        if (!QWords.add(LatinIMESettings.this, word)) {
                            QSheet.message(LatinIMESettings.this, ui, s(R.string.q_words_add),
                                    s(R.string.q_words_invalid));
                            return;
                        }
                        restyle();
                    }
                });
            }
        });
        note(s(R.string.q_words_note));

        section(s(R.string.q_words_added));
        java.util.List<String> added = QWords.sortedAdded();
        if (added.isEmpty()) {
            emptyRow(s(R.string.q_words_none_added));
        }
        for (final String word : added) {
            wordRow(word, QUi.IC_DELETE, new Runnable() {
                public void run() {
                    QSheet.confirm(LatinIMESettings.this, ui,
                            getString(R.string.q_words_delete_title, quote(word)),
                            s(R.string.q_words_delete_message), s(R.string.q_words_delete), true,
                            new Runnable() {
                        public void run() {
                            QWords.forget(LatinIMESettings.this, word);
                            UserDictionary.deleteFromSystem(LatinIMESettings.this, word);
                            restyle();
                        }
                    });
                }
            });
        }

        section(s(R.string.q_words_hidden));
        java.util.List<String> hidden = QWords.sortedHidden();
        if (hidden.isEmpty()) {
            emptyRow(s(R.string.q_words_none_hidden));
        }
        for (final String word : hidden) {
            wordRow(word, QUi.IC_ADD, new Runnable() {
                public void run() {
                    QSheet.confirm(LatinIMESettings.this, ui,
                            getString(R.string.q_words_restore_title, quote(word)),
                            s(R.string.q_words_restore_message), s(R.string.q_words_restore), false,
                            new Runnable() {
                        public void run() {
                            QWords.unhide(LatinIMESettings.this, word);
                            restyle();
                        }
                    });
                }
            });
        }
    }

    private static String quote(String word) {
        return "“" + word + "”";
    }

    private void emptyRow(CharSequence text) {
        Row row = info(null, text, null);
        row.title.setTextColor(ui.subtle);
        ui.size(row.title, 15);
    }

    private void wordRow(String word, String iconPath, Runnable action) {
        Row row = info(null, word, null);
        android.widget.ImageView iv = new android.widget.ImageView(this);
        iv.setImageDrawable(ui.icon(iconPath, QUi.alpha(ui.text, 0x77)));
        row.trailing.addView(iv, new android.widget.FrameLayout.LayoutParams(ui.dp(22), ui.dp(22)));
        row.onClick(action);
    }

    private void buildTyping() {
        final String show = "show_suggestions";
        final boolean showDef = bool(R.bool.default_suggestions);
        section(s(R.string.q_sec_suggestions));
        toggle(show, s(R.string.show_suggestions), s(R.string.show_suggestions_summary), showDef);
        toggle("auto_complete", s(R.string.auto_complete), s(R.string.auto_complete_summary),
                bool(R.bool.enable_autocorrect)).dependsOn(show, showDef);
        toggle(LatinIME.PREF_NEXT_WORD_PREDICTION, s(R.string.next_word_prediction),
                s(R.string.next_word_prediction_summary),
                bool(R.bool.default_next_word_prediction)).dependsOn(show, showDef);
        toggle(LatinIME.PREF_SUGGEST_EVERYWHERE, s(R.string.suggest_everywhere),
                s(R.string.suggest_everywhere_summary),
                bool(R.bool.default_suggest_everywhere)).dependsOn(show, showDef);
        mContactsRow = toggle(LatinIME.PREF_CONTACT_SUGGESTIONS, s(R.string.contact_suggestions),
                s(R.string.contact_suggestions_summary), s(R.string.contact_suggestions_summary),
                bool(R.bool.default_contact_suggestions), new OnToggle() {
            public boolean onToggle(boolean on) {
                if (on && !hasContactsPermission()) {
                    requestPermissions(new String[] { Manifest.permission.READ_CONTACTS },
                            REQUEST_CONTACTS);
                    return false;   // switched on once permission is granted
                }
                return true;
            }
        });
        mContactsRow.dependsOn(show, showDef);
        text("pref_suggested_punctuation", s(R.string.title_suggested_punctuation),
                s(R.string.q_punctuation_message), s(R.string.suggested_punctuations_default));
        note(s(R.string.q_privacy_learning));

        section(null);
        QWords.init(this);
        int kept = QWords.added().size();
        link(QUi.IC_ADD, s(R.string.q_page_words), kept == 0 ? s(R.string.q_page_words_summary)
                : kept == 1 ? s(R.string.q_words_count_one) : getString(R.string.q_words_count, kept),
                pageLink(PAGE_WORDS));

        section(s(R.string.q_sec_corrections));
        toggle("quick_fixes", s(R.string.quick_fixes), s(R.string.quick_fixes_summary),
                bool(R.bool.default_quick_fixes));
        toggle("recorrection_enabled", s(R.string.prefs_enable_recorrection),
                s(R.string.prefs_enable_recorrection_summary), bool(R.bool.default_recorrection_enabled));

        section(s(R.string.q_sec_capitals));
        toggle("auto_cap", s(R.string.auto_cap), s(R.string.q_auto_cap_summary), bool(R.bool.default_auto_cap));
        toggle("pref_caps_lock", s(R.string.title_caps_lock), s(R.string.summary_caps_lock_true),
                s(R.string.summary_caps_lock_false), bool(R.bool.default_caps_lock), null);
        toggle("pref_shift_lock_modifiers", s(R.string.title_shift_lock_modifiers),
                s(R.string.summary_shift_lock_modifiers_true),
                s(R.string.summary_shift_lock_modifiers_false),
                bool(R.bool.default_shift_lock_modifiers), null);

        section(null);
        link(QUi.IC_LANGUAGE, s(R.string.language_selection_title), s(R.string.q_languages_summary),
                new Runnable() {
            public void run() { open(InputLanguageSelection.class); }
        });
    }

    private boolean hasContactsPermission() {
        return Build.VERSION.SDK_INT < 23 || checkSelfPermission(Manifest.permission.READ_CONTACTS)
                == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQUEST_CONTACTS) return;
        boolean granted = grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED;
        if (!granted) {
            Toast.makeText(this, R.string.contact_permission_denied, Toast.LENGTH_SHORT).show();
            return;
        }
        // Switch on and nudge the keyboard to load contacts now.
        prefs.edit().putBoolean(LatinIME.PREF_CONTACT_SUGGESTIONS, true)
                .putLong(LatinIME.PREF_CONTACTS_GRANTED_AT, System.currentTimeMillis()).apply();
    }

    // ---------------------------------------------------------------- keys

    private void buildKeys() {
        section(s(R.string.title_long_press_alternate_keys));
        choice("pref_popup_content", s(R.string.title_popup_content), R.array.popup_content_entries,
                R.array.popup_content_values, s(R.string.default_popup_content));
        slider(LatinIME.PREF_LONGPRESS_TIMEOUT, s(R.string.title_long_press_duration),
                new Range(100, 2000, 0, true, false, "%.0f ms"),
                s(R.string.default_long_press_duration), null);

        section(s(R.string.q_sec_special_keys));
        choice(GlobalKeyboardSettings.PREF_FN_TAP, s(R.string.q_fn_tap), R.array.q_fn_tap_entries,
                R.array.q_fn_tap_values, GlobalKeyboardSettings.FN_TAP_SYMBOLS);
        choice(PREF_SETTINGS_KEY, s(R.string.prefs_settings_key), R.array.settings_key_modes,
                R.array.settings_key_modes_values, s(R.string.settings_key_mode_always_show));
        choice("voice_mode", s(R.string.voice_input), R.array.voice_input_modes,
                R.array.voice_input_modes_values, s(R.string.voice_mode_symbols));
        choice("pref_slide_keys_int", s(R.string.title_slide_keys), R.array.slide_keys_entries,
                R.array.slide_keys_values, "0");

        section(s(R.string.q_sec_modifiers));
        choice("pref_ctrl_a_override", s(R.string.title_ctrl_a_override), R.array.ctrl_a_override_entries,
                R.array.ctrl_a_override_values, s(R.string.default_ctrl_a_override));
        choice("pref_chording_ctrl_key", s(R.string.title_chording_ctrl_key),
                R.array.chording_ctrl_key_entries, R.array.chording_ctrl_key_values,
                s(R.string.default_chording_ctrl_key));
        choice("pref_chording_alt_key", s(R.string.title_chording_alt_key),
                R.array.chording_alt_key_entries, R.array.chording_alt_key_values,
                s(R.string.default_chording_alt_key));
        choice("pref_chording_meta_key", s(R.string.title_chording_meta_key),
                R.array.chording_meta_key_entries, R.array.chording_meta_key_values,
                s(R.string.default_chording_meta_key));
        note(s(R.string.q_modifiers_note));
    }

    // ------------------------------------------------------------ feedback

    private void buildFeedback() {
        section(s(R.string.q_sec_vibration));
        toggle("vibrate_on", s(R.string.vibrate_on_keypress), null, false);
        slider(LatinIME.PREF_VIBRATE_LEN, s(R.string.title_vibrate_len),
                new Range(5, 200, 0, true, false, "%.0f ms"), s(R.string.vibrate_duration_ms),
                new OnSlide() {
            public void onSlide(float value) {
                LatinIME ime = LatinIME.sInstance;
                if (ime != null) ime.vibrate((int) value);
            }
        }).dependsOn("vibrate_on", false);

        section(s(R.string.q_sec_sound));
        toggle("sound_on", s(R.string.sound_on_keypress), null, false);
        choice("pref_click_method", s(R.string.title_click_method), R.array.click_method_entries,
                R.array.click_method_values, s(R.string.default_click_method))
                .dependsOn("sound_on", false);
        slider("pref_click_volume", s(R.string.title_click_volume),
                new Range(0f, 1f, 0, false, true, null), s(R.string.default_click_volume), null)
                .dependsOn("sound_on", false);

        section(s(R.string.q_sec_visual));
        toggle("popup_on", s(R.string.popup_on_keypress), s(R.string.q_popup_summary),
                bool(R.bool.default_popup_preview));
    }

    // ------------------------------------------------------------ gestures

    private void buildGestures() {
        section(s(R.string.title_swipe_gestures));
        action(LatinIME.PREF_SWIPE_UP, R.string.title_swipe_up, R.string.default_swipe_up);
        action(LatinIME.PREF_SWIPE_DOWN, R.string.title_swipe_down, R.string.default_swipe_down);
        action(LatinIME.PREF_SWIPE_LEFT, R.string.title_swipe_left, R.string.default_swipe_left);
        action(LatinIME.PREF_SWIPE_RIGHT, R.string.title_swipe_right, R.string.default_swipe_right);
        note(s(R.string.q_gestures_note));

        section(s(R.string.title_hardware_key_actions));
        action(LatinIME.PREF_VOL_UP, R.string.title_vol_up, R.string.default_vol_up);
        action(LatinIME.PREF_VOL_DOWN, R.string.title_vol_down, R.string.default_vol_down);
    }

    private void action(String key, int title, int def) {
        choice(key, s(title), R.array.swipe_action_entries, R.array.swipe_action_values, s(def));
    }

    // ------------------------------------------------------------ advanced

    private void buildAdvanced() {
        section(s(R.string.title_input_mode_settings));
        toggle(LatinIME.PREF_FULLSCREEN_OVERRIDE, s(R.string.title_fullscreen_override),
                s(R.string.summary_fullscreen_override_true), s(R.string.summary_fullscreen_override_false),
                bool(R.bool.default_fullscreen_override), null);
        toggle(LatinIME.PREF_FORCE_KEYBOARD_ON, s(R.string.title_force_keyboard_on),
                s(R.string.summary_force_keyboard_on_true), s(R.string.summary_force_keyboard_on_false),
                bool(R.bool.default_force_keyboard_on), null);
        toggle(LatinIME.PREF_KEYBOARD_NOTIFICATION, s(R.string.title_keyboard_notification),
                s(R.string.summary_keyboard_notification_true), s(R.string.summary_keyboard_notification_false),
                bool(R.bool.default_keyboard_notification), null);

        section(s(R.string.title_application_category));
        toggle(LatinIME.PREF_CONNECTBOT_TAB_HACK, s(R.string.title_connectbot_tab_hack),
                s(R.string.summary_connectbot_tab_hack_true), s(R.string.summary_connectbot_tab_hack_false),
                true, null);

        section(s(R.string.q_sec_rendering));
        Row render = choice(LatinIME.PREF_RENDER_MODE, s(R.string.title_render_mode),
                R.array.render_mode_entries, R.array.render_mode_values, s(R.string.default_render_mode));
        if (LatinKeyboardBaseView.sSetRenderMode == null) {
            render.setEnabled(false);
            render.setSummary(s(R.string.render_mode_unavailable));
        }

        section(s(R.string.title_debugging));
        toggle("pref_touch_pos", s(R.string.title_touch_pos), s(R.string.summary_touch_pos_true),
                s(R.string.summary_touch_pos_false), false, null);
        info(null, s(R.string.title_input_connection_details), String.format("%s type=%s",
                LatinIME.sKeyboardSettings.editorPackageName,
                inputTypeDesc(LatinIME.sKeyboardSettings.editorInputType)));
    }

    // --------------------------------------------------------------- about

    private void buildAbout() {
        LinearLayout brand = new LinearLayout(this);
        brand.setOrientation(LinearLayout.VERTICAL);
        brand.setGravity(Gravity.CENTER_HORIZONTAL);
        brand.setPadding(ui.dp(16), ui.dp(18), ui.dp(16), ui.dp(14));
        TextView logo = ui.label("Q", 40, ui.onAccent);
        logo.setTypeface(QUi.BLACK);
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(ui.round(ui.accent, 42));
        brand.addView(logo, new LinearLayout.LayoutParams(ui.dp(84), ui.dp(84)));
        logo.setScaleX(0.4f);
        logo.setScaleY(0.4f);
        logo.animate().scaleX(1f).scaleY(1f).setStartDelay(160).setDuration(620)
                .setInterpolator(QUi.SPRING).start();
        TextView name = ui.label(s(R.string.english_ime_name), 26, ui.text);
        name.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        name.setPadding(0, ui.dp(14), 0, ui.dp(4));
        brand.addView(name);
        brand.addView(ui.label(getString(R.string.q_about_version, versionName()), 14.5f, ui.subtle));
        block(brand);

        section(s(R.string.q_sec_privacy));
        info(QUi.IC_SHIELD, s(R.string.q_privacy_title), s(R.string.q_privacy_long));

        section(s(R.string.q_sec_whats_new));
        info(null, s(R.string.q_new_emoji), s(R.string.q_new_emoji_summary));
        info(null, s(R.string.q_new_island), s(R.string.q_new_island_summary));
        info(null, s(R.string.q_new_fn), s(R.string.q_new_fn_summary));
        info(null, s(R.string.q_new_keys), s(R.string.q_new_keys_summary));
        link(QUi.IC_OPEN, s(R.string.q_new_notes), s(R.string.q_new_notes_summary),
                url(REPO_URL + "/releases"));

        section(s(R.string.q_sec_project));
        link(QUi.IC_CODE, s(R.string.q_about_source), s(R.string.q_about_source_summary), url(REPO_URL));
        link(QUi.IC_PALETTE, s(R.string.theme_gallery_more), s(R.string.q_about_themes_summary),
                url(REPO_URL + "/tree/main/themes"));
        link(QUi.IC_INFO, s(R.string.q_about_issue), s(R.string.q_about_issue_summary),
                url(REPO_URL + "/issues"));

        section(s(R.string.q_sec_credits));
        info(null, s(R.string.q_credit_hk), s(R.string.q_credit_hk_summary));
        info(null, s(R.string.q_credit_dict), s(R.string.q_credit_dict_summary));
        info(null, s(R.string.q_credit_font), s(R.string.q_credit_font_summary));
        info(null, s(R.string.q_credit_emoji), s(R.string.q_credit_emoji_summary));
        note(s(R.string.q_license_note));
    }

    private Runnable url(final String url) {
        return new Runnable() {
            public void run() {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                } catch (RuntimeException e) {
                    Toast.makeText(LatinIMESettings.this, url, Toast.LENGTH_LONG).show();
                }
            }
        };
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "";
        }
    }

    // ------------------------------------------- input type description

    static Map<Integer, String> INPUT_CLASSES = new HashMap<Integer, String>();
    static Map<Integer, String> DATETIME_VARIATIONS = new HashMap<Integer, String>();
    static Map<Integer, String> TEXT_VARIATIONS = new HashMap<Integer, String>();
    static Map<Integer, String> NUMBER_VARIATIONS = new HashMap<Integer, String>();
    static {
        INPUT_CLASSES.put(0x00000004, "DATETIME");
        INPUT_CLASSES.put(0x00000002, "NUMBER");
        INPUT_CLASSES.put(0x00000003, "PHONE");
        INPUT_CLASSES.put(0x00000001, "TEXT");
        INPUT_CLASSES.put(0x00000000, "NULL");

        DATETIME_VARIATIONS.put(0x00000010, "DATE");
        DATETIME_VARIATIONS.put(0x00000020, "TIME");

        NUMBER_VARIATIONS.put(0x00000010, "PASSWORD");

        TEXT_VARIATIONS.put(0x00000020, "EMAIL_ADDRESS");
        TEXT_VARIATIONS.put(0x00000030, "EMAIL_SUBJECT");
        TEXT_VARIATIONS.put(0x000000b0, "FILTER");
        TEXT_VARIATIONS.put(0x00000050, "LONG_MESSAGE");
        TEXT_VARIATIONS.put(0x00000080, "PASSWORD");
        TEXT_VARIATIONS.put(0x00000060, "PERSON_NAME");
        TEXT_VARIATIONS.put(0x000000c0, "PHONETIC");
        TEXT_VARIATIONS.put(0x00000070, "POSTAL_ADDRESS");
        TEXT_VARIATIONS.put(0x00000040, "SHORT_MESSAGE");
        TEXT_VARIATIONS.put(0x00000010, "URI");
        TEXT_VARIATIONS.put(0x00000090, "VISIBLE_PASSWORD");
        TEXT_VARIATIONS.put(0x000000a0, "WEB_EDIT_TEXT");
        TEXT_VARIATIONS.put(0x000000d0, "WEB_EMAIL_ADDRESS");
        TEXT_VARIATIONS.put(0x000000e0, "WEB_PASSWORD");
    }

    private static void addBit(StringBuffer buf, int bit, String str) {
        if (bit != 0) {
            buf.append("|");
            buf.append(str);
        }
    }

    private static String inputTypeDesc(int type) {
        int cls = type & 0x0000000f; // MASK_CLASS
        int flags = type & 0x00fff000; // MASK_FLAGS
        int var = type & 0x00000ff0; // MASK_VARIATION

        StringBuffer out = new StringBuffer();
        String clsName = INPUT_CLASSES.get(cls);
        out.append(clsName != null ? clsName : "?");

        if (cls == InputType.TYPE_CLASS_TEXT) {
            String varName = TEXT_VARIATIONS.get(var);
            if (varName != null) {
                out.append(".");
                out.append(varName);
            }
            addBit(out, flags & 0x00010000, "AUTO_COMPLETE");
            addBit(out, flags & 0x00008000, "AUTO_CORRECT");
            addBit(out, flags & 0x00001000, "CAP_CHARACTERS");
            addBit(out, flags & 0x00004000, "CAP_SENTENCES");
            addBit(out, flags & 0x00002000, "CAP_WORDS");
            addBit(out, flags & 0x00040000, "IME_MULTI_LINE");
            addBit(out, flags & 0x00020000, "MULTI_LINE");
            addBit(out, flags & 0x00080000, "NO_SUGGESTIONS");
        } else if (cls == InputType.TYPE_CLASS_NUMBER) {
            String varName = NUMBER_VARIATIONS.get(var);
            if (varName != null) {
                out.append(".");
                out.append(varName);
            }
            addBit(out, flags & 0x00002000, "DECIMAL");
            addBit(out, flags & 0x00001000, "SIGNED");
        } else if (cls == InputType.TYPE_CLASS_DATETIME) {
            String varName = DATETIME_VARIATIONS.get(var);
            if (varName != null) {
                out.append(".");
                out.append(varName);
            }
        }
        return out.toString();
    }
}
