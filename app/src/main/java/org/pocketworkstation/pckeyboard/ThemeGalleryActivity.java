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
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.TypedArray;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/**
 * Settings screen that lists Qboard themes with live previews. Tap a theme to
 * use it; long-press an imported theme to delete it; import new themes from a
 * .json file (no internet permission needed).
 */
public class ThemeGalleryActivity extends Activity {
    private static final int REQUEST_IMPORT = 1;
    private static final String THEMES_URL =
            "https://github.com/salilshekharan/qyn-keyboard/tree/main/themes";

    private LinearLayout mList;
    private int mTextColor;
    private int mSubtleColor;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle(R.string.title_theme_gallery);
        // Draw our own heading; edge-to-edge insets are then just the system bars.
        if (getActionBar() != null) getActionBar().hide();
        TypedArray a = obtainStyledAttributes(new int[] {
                android.R.attr.textColorPrimary, android.R.attr.textColorSecondary });
        mTextColor = a.getColor(0, 0xFF000000);
        mSubtleColor = a.getColor(1, 0xFF666666);
        a.recycle();

        ScrollView scroll = new ScrollView(this);
        mList = new LinearLayout(this);
        mList.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        mList.setPadding(pad, pad, pad, pad);
        scroll.addView(mList);
        scroll.setClipToPadding(false);
        setContentView(scroll);
        // Dark status bar icons on a light page (and vice versa).
        new androidx.core.view.WindowInsetsControllerCompat(getWindow(), getWindow().getDecorView())
                .setAppearanceLightStatusBars(QTheme.luminance(mTextColor) < 0.5);
        // Edge-to-edge (Android 15+): keep the list clear of the system bars.
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(scroll, (v, insets) -> {
            androidx.core.graphics.Insets bars = insets.getInsets(
                    androidx.core.view.WindowInsetsCompat.Type.systemBars()
                    | androidx.core.view.WindowInsetsCompat.Type.displayCutout());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        rebuild();
    }

    private void rebuild() {
        mList.removeAllViews();

        TextView title = text(getString(R.string.title_theme_gallery), 30, mTextColor);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setPadding(0, dp(8), 0, dp(16));
        mList.addView(title);

        Button importBtn = new Button(this);
        importBtn.setText(R.string.theme_gallery_import);
        importBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                i.putExtra(Intent.EXTRA_MIME_TYPES,
                        new String[] { "application/json", "text/plain", "application/octet-stream" });
                startActivityForResult(i, REQUEST_IMPORT);
            }
        });
        mList.addView(importBtn, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView more = text(getString(R.string.theme_gallery_more_summary), 14, mSubtleColor);
        more.setPadding(0, dp(8), 0, dp(4));
        mList.addView(more);
        TextView link = text(getString(R.string.theme_gallery_more) + " →", 15, 0xFFFF9F0A);
        link.setTypeface(Typeface.DEFAULT_BOLD);
        link.setPadding(0, dp(4), 0, dp(16));
        link.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(THEMES_URL)));
                } catch (RuntimeException e) {
                    Toast.makeText(ThemeGalleryActivity.this, THEMES_URL, Toast.LENGTH_LONG).show();
                }
            }
        });
        mList.addView(link);

        List<QTheme> themes = ThemeManager.listAll(this);
        for (QTheme t : themes) {
            mList.addView(card(t));
        }

        TextView classic = text(getString(R.string.theme_gallery_classic), 13, mSubtleColor);
        classic.setPadding(0, dp(8), 0, dp(24));
        mList.addView(classic);
    }

    private View card(final QTheme t) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(10), dp(10), dp(10), dp(12));
        boolean active = ThemeManager.isActive(this, t);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(16));
        bg.setColor((mTextColor & 0x00FFFFFF) | 0x0D000000);
        if (active) bg.setStroke(dp(3), 0xFFFF9F0A);
        card.setBackgroundDrawable(bg);

        ThemePreviewView preview = new ThemePreviewView(this);
        preview.setTheme(t);
        card.addView(preview, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(4), dp(10), dp(4), 0);
        TextView name = text(t.name, 17, mTextColor);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        row.addView(name, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        String tag = active ? getString(R.string.theme_gallery_active)
                : t.builtinLayout >= 0 ? getString(R.string.theme_gallery_builtin)
                : ThemeManager.isImported(t) ? getString(R.string.theme_gallery_imported)
                : getString(R.string.theme_gallery_bundled);
        TextView badge = text(tag, 13, active ? 0xFFFF9F0A : mSubtleColor);
        if (active) badge.setTypeface(Typeface.DEFAULT_BOLD);
        row.addView(badge);
        card.addView(row);
        if (t.author.length() > 0) {
            TextView by = text("by " + t.author, 13, mSubtleColor);
            by.setPadding(dp(4), dp(2), dp(4), 0);
            card.addView(by);
        }

        card.setClickable(true);
        card.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                ThemeManager.select(ThemeGalleryActivity.this, t);
                rebuild();
            }
        });
        if (ThemeManager.isImported(t)) {
            card.setOnLongClickListener(new View.OnLongClickListener() {
                public boolean onLongClick(View v) {
                    confirmDelete(t);
                    return true;
                }
            });
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(14);
        card.setLayoutParams(lp);
        return card;
    }

    private void confirmDelete(final QTheme t) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.theme_gallery_delete_title)
                .setMessage(t.name)
                .setPositiveButton(R.string.theme_gallery_delete, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        boolean wasActive = ThemeManager.isActive(ThemeGalleryActivity.this, t);
                        ThemeManager.delete(ThemeGalleryActivity.this, t);
                        if (wasActive) ThemeManager.select(ThemeGalleryActivity.this, QTheme.builtinLight());
                        rebuild();
                    }
                })
                .setNegativeButton(R.string.theme_gallery_cancel, null)
                .show();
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
        } catch (QTheme.InvalidThemeException e) {
            new AlertDialog.Builder(this)
                    .setTitle(R.string.theme_gallery_import_failed)
                    .setMessage(e.getMessage())
                    .setPositiveButton(android.R.string.ok, null)
                    .show();
        }
        rebuild();
    }

    private TextView text(String s, int sp, int color) {
        TextView tv = new TextView(this);
        tv.setText(s);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        tv.setTextColor(color);
        return tv;
    }

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
