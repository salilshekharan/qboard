/*
 * Copyright (C) 2026 QYN Keyboard contributors.
 * Licensed under the Apache License, Version 2.0 (see LICENSE).
 */
package org.pocketworkstation.pckeyboard;

import android.app.Activity;
import android.view.View;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

/**
 * Android 15+ draws activities edge-to-edge for apps targeting SDK 35+.
 * Pads the content area so settings screens don't slide under the status
 * or navigation bars.
 */
final class EdgeToEdge {
    private EdgeToEdge() {}

    static void applySystemBarPadding(Activity activity) {
        View content = activity.findViewById(android.R.id.content);
        if (content == null) return;
        ViewCompat.setOnApplyWindowInsetsListener(content, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            // A visible action bar already sits below the status bar, so only
            // pad the top when there is none.
            android.app.ActionBar actionBar = activity.getActionBar();
            boolean hasActionBar = actionBar != null && actionBar.isShowing();
            v.setPadding(bars.left, hasActionBar ? 0 : bars.top, bars.right, bars.bottom);
            return insets;
        });
        ViewCompat.requestApplyInsets(content);
    }
}
