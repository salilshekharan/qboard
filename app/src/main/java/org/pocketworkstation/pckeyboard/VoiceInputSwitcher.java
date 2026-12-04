/*
 * Copyright (C) 2026 QYN Keyboard contributors.
 * Licensed under the Apache License, Version 2.0 (see LICENSE).
 */
package org.pocketworkstation.pckeyboard;

import android.inputmethodservice.InputMethodService;
import android.os.Build;
import android.os.IBinder;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import android.view.inputmethod.InputMethodSubtype;
import android.widget.Toast;

import java.util.List;

/**
 * Handles the microphone key by handing off to an enabled voice input method
 * (an IME exposing a "voice" subtype, such as Google voice typing).
 *
 * Replaces the prebuilt com.google.android.voiceime library that Hacker's
 * Keyboard shipped as a binary jar.
 */
final class VoiceInputSwitcher {
    private static final String SUBTYPE_MODE_VOICE = "voice";

    private final InputMethodService mService;

    VoiceInputSwitcher(InputMethodService service) {
        mService = service;
    }

    /** Finds an enabled IME with a voice subtype (not this keyboard). */
    private Object[] findVoiceInput() {
        InputMethodManager imm = (InputMethodManager)
                mService.getSystemService(InputMethodService.INPUT_METHOD_SERVICE);
        if (imm == null) return null;
        String self = mService.getPackageName();
        List<InputMethodInfo> enabled = imm.getEnabledInputMethodList();
        for (InputMethodInfo imi : enabled) {
            if (self.equals(imi.getPackageName())) continue;
            List<InputMethodSubtype> subtypes =
                    imm.getEnabledInputMethodSubtypeList(imi, true);
            for (InputMethodSubtype subtype : subtypes) {
                if (SUBTYPE_MODE_VOICE.equals(subtype.getMode())) {
                    return new Object[] { imi, subtype };
                }
            }
        }
        return null;
    }

    /** Switches to the voice input method, or explains how to enable one. */
    void startVoiceInput() {
        Object[] voice = findVoiceInput();
        if (voice == null) {
            Toast.makeText(mService, R.string.voice_input_unavailable,
                    Toast.LENGTH_LONG).show();
            return;
        }
        InputMethodInfo imi = (InputMethodInfo) voice[0];
        InputMethodSubtype subtype = (InputMethodSubtype) voice[1];
        if (Build.VERSION.SDK_INT >= 28) {
            mService.switchInputMethod(imi.getId(), subtype);
        } else {
            switchLegacy(imi.getId(), subtype);
        }
    }

    @SuppressWarnings("deprecation")
    private void switchLegacy(String id, InputMethodSubtype subtype) {
        if (mService.getWindow() == null || mService.getWindow().getWindow() == null) return;
        IBinder token = mService.getWindow().getWindow().getAttributes().token;
        InputMethodManager imm = (InputMethodManager)
                mService.getSystemService(InputMethodService.INPUT_METHOD_SERVICE);
        if (imm != null && token != null) {
            imm.setInputMethodAndSubtype(token, id, subtype);
        }
    }
}
