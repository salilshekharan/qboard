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

import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/**
 * Theme gallery: every Qboard theme as a live miniature keyboard. Tap one to
 * use it and the whole app re-colours to match; long-press an imported theme
 * to delete it; import more from a .json file (no internet permission needed).
 */
public class ThemeGalleryActivity extends QActivity {
    private static final int REQUEST_IMPORT = 1;
    private static final String THEMES_URL =
            "https://github.com/salilshekharan/qboard/tree/main/themes";

    private boolean mRestyling;

    @Override
    protected CharSequence pageTitle() {
        return getString(R.string.title_theme_gallery);
    }

    @Override
    protected void onBuild() {
        List<QTheme> themes = ThemeManager.listAll(this);
        int width = Math.min(getResources().getDisplayMetrics().widthPixels, ui.dp(640));
        int columns = width >= ui.dp(520) ? 2 : 1;
        LinearLayout row = null;
        for (int i = 0; i < themes.size(); i++) {
            if (i % columns == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
                rlp.bottomMargin = ui.dp(12);
                content().addView(row, rlp);
            }
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, -2, 1);
            if (i % columns > 0) clp.leftMargin = ui.dp(12);
            row.addView(card(themes.get(i)), clp);
        }
        // Keep a lone last card the same width as the others.
        if (columns == 2 && themes.size() % 2 == 1 && row != null) {
            LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(0, 1, 1);
            flp.leftMargin = ui.dp(12);
            row.addView(new View(this), flp);
        }

        section(getString(R.string.q_sec_more_themes));
        link(QUi.IC_ADD, getString(R.string.theme_gallery_import),
                getString(R.string.q_theme_import_summary), new Runnable() {
            public void run() {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                i.putExtra(Intent.EXTRA_MIME_TYPES,
                        new String[] { "application/json", "text/plain", "application/octet-stream" });
                startActivityForResult(i, REQUEST_IMPORT);
            }
        });
        link(QUi.IC_OPEN, getString(R.string.theme_gallery_more),
                getString(R.string.q_theme_more_summary), new Runnable() {
            public void run() {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(THEMES_URL)));
                } catch (RuntimeException e) {
                    Toast.makeText(ThemeGalleryActivity.this, THEMES_URL, Toast.LENGTH_LONG).show();
                }
            }
        });

        section(getString(R.string.q_sec_classic_themes));
        choice(KeyboardSwitcher.PREF_KEYBOARD_LAYOUT, getString(R.string.q_classic_theme),
                R.array.keyboard_layout_modes, R.array.keyboard_layout_modes_values, "0");
        note(getString(R.string.q_classic_theme_note));
    }

    private View card(final QTheme t) {
        final boolean active = ThemeManager.isActive(this, t);
        final LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(ui.dp(10), ui.dp(10), ui.dp(10), ui.dp(12));
        GradientDrawable bg = ui.round(ui.card, 22);
        if (active) bg.setStroke(ui.dp(2.5f), ui.accent);
        card.setBackground(bg);

        FrameLayout frame = new FrameLayout(this);
        ThemePreviewView preview = new ThemePreviewView(this);
        preview.setTheme(t);
        frame.addView(preview, new FrameLayout.LayoutParams(-1, -2));
        if (active) {
            ImageView tick = new ImageView(this);
            tick.setImageDrawable(ui.icon(QUi.IC_CHECK, ui.onAccent));
            tick.setBackground(ui.round(ui.accent, 14));
            int p = ui.dp(5);
            tick.setPadding(p, p, p, p);
            FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(ui.dp(28), ui.dp(28),
                    Gravity.TOP | Gravity.END);
            tlp.topMargin = tlp.rightMargin = ui.dp(8);
            frame.addView(tick, tlp);
            tick.setScaleX(0f);
            tick.setScaleY(0f);
            tick.animate().scaleX(1f).scaleY(1f).setStartDelay(260).setDuration(420)
                    .setInterpolator(QUi.SPRING).start();
        }
        card.addView(frame, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout line = new LinearLayout(this);
        line.setOrientation(LinearLayout.HORIZONTAL);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setPadding(ui.dp(6), ui.dp(12), ui.dp(4), 0);
        TextView name = ui.label(t.name, 16.5f, ui.text);
        name.setTypeface(QUi.MEDIUM);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        line.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        String tag = active ? getString(R.string.theme_gallery_active)
                : t.builtinLayout >= 0 ? getString(R.string.theme_gallery_builtin)
                : ThemeManager.isImported(t) ? getString(R.string.theme_gallery_imported)
                : getString(R.string.theme_gallery_bundled);
        TextView badge = ui.label(tag, 12, active ? ui.onAccent : ui.subtle);
        badge.setTypeface(QUi.MEDIUM);
        badge.setBackground(ui.round(active ? ui.accent : ui.faint, 10));
        badge.setPadding(ui.dp(9), ui.dp(4), ui.dp(9), ui.dp(4));
        line.addView(badge);
        card.addView(line);
        if (t.author.length() > 0) {
            TextView by = ui.label(getString(R.string.q_theme_by, t.author), 13, ui.subtle);
            by.setPadding(ui.dp(6), ui.dp(3), ui.dp(6), 0);
            card.addView(by);
        }

        QUi.pressable(card, 0.965f);
        card.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (active || mRestyling) return;
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                ThemeManager.select(ThemeGalleryActivity.this, t);
                // onSharedPreferenceChanged re-colours the screen.
            }
        });
        if (ThemeManager.isImported(t)) {
            card.setOnLongClickListener(new View.OnLongClickListener() {
                public boolean onLongClick(View v) {
                    QSheet.confirm(ThemeGalleryActivity.this, ui,
                            getString(R.string.theme_gallery_delete_title), t.name,
                            getString(R.string.theme_gallery_delete), true, new Runnable() {
                        public void run() {
                            boolean wasActive = ThemeManager.isActive(ThemeGalleryActivity.this, t);
                            ThemeManager.delete(ThemeGalleryActivity.this, t);
                            if (wasActive) {
                                ThemeManager.select(ThemeGalleryActivity.this, QTheme.builtinLight());
                            }
                            scheduleRestyle(260);
                        }
                    });
                    return true;
                }
            });
        }
        return card;
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences sp, String key) {
        super.onSharedPreferenceChanged(sp, key);
        if (KeyboardSwitcher.PREF_KEYBOARD_LAYOUT.equals(key)
                || ThemeManager.PREF_CUSTOM_THEME.equals(key)) {
            // Let the tap animation (or the closing sheet) finish first.
            scheduleRestyle(240);
        }
    }

    private void scheduleRestyle(long delay) {
        if (mRestyling) return;
        mRestyling = true;
        content().postDelayed(new Runnable() {
            public void run() {
                if (!isFinishing() && !isDestroyed()) restyle();
            }
        }, delay);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_IMPORT || resultCode != RESULT_OK || data == null
                || data.getData() == null) {
            return;
        }
        try {
            QTheme t = ThemeManager.importFrom(this, data.getData());
            ThemeManager.select(this, t);
            Toast.makeText(this, getString(R.string.theme_gallery_imported_ok) + ": " + t.name,
                    Toast.LENGTH_SHORT).show();
            scheduleRestyle(120);
        } catch (QTheme.InvalidThemeException e) {
            QSheet.message(this, ui, getString(R.string.theme_gallery_import_failed), e.getMessage());
        }
    }
}
