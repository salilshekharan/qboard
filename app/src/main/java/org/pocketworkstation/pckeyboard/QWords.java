/*
 * Copyright (C) 2026 QYN.AI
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
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The words the user has taught Qboard, and the ones they never want
 * suggested. Both lists live in the app's private storage on this device.
 *
 * "Added" words are suggested and never auto-corrected away. "Hidden" words
 * are never offered as a suggestion, prediction or correction, whichever
 * dictionary they come from.
 */
final class QWords {
    static final String FILE = "qboard_words";
    static final String KEY_ADDED = "added";
    static final String KEY_HIDDEN = "hidden";

    /** Longest word a dictionary will hold. */
    static final int MAX_LENGTH = 256;

    private static SharedPreferences sPrefs;
    private static volatile Set<String> sAdded = Collections.emptySet();
    private static volatile Set<String> sHidden = Collections.emptySet();

    private QWords() {}

    static synchronized void init(Context context) {
        if (sPrefs != null) return;
        sPrefs = context.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
        sAdded = new HashSet<String>(sPrefs.getStringSet(KEY_ADDED, Collections.<String>emptySet()));
        sHidden = new HashSet<String>(sPrefs.getStringSet(KEY_HIDDEN, Collections.<String>emptySet()));
    }

    static SharedPreferences prefs(Context context) {
        init(context);
        return sPrefs;
    }

    private static String key(CharSequence word) {
        return word.toString().toLowerCase(Locale.getDefault());
    }

    /** True if the text can be kept as a word (letters, digits, ' and -). */
    static boolean isWord(CharSequence word) {
        if (word == null) return false;
        int n = word.length();
        if (n < 2 || n > MAX_LENGTH) return false;
        boolean letter = false;
        for (int i = 0; i < n; i++) {
            char c = word.charAt(i);
            if (Character.isLetter(c)) {
                letter = true;
            } else if (!Character.isDigit(c) && c != '\'' && c != '-' && c != '’') {
                return false;
            }
        }
        return letter;
    }

    /** Words the user added, exactly as they spelled them. */
    static Set<String> added() {
        return sAdded;
    }

    static boolean isHidden(CharSequence word) {
        Set<String> hidden = sHidden;
        return !hidden.isEmpty() && word != null && hidden.contains(key(word));
    }

    static boolean hasHidden() {
        return !sHidden.isEmpty();
    }

    /** Same check for a word still sitting in a dictionary's buffer. */
    static boolean isHidden(char[] word, int offset, int length) {
        Set<String> hidden = sHidden;
        if (hidden.isEmpty()) return false;
        return hidden.contains(new String(word, offset, length).toLowerCase(Locale.getDefault()));
    }

    static boolean isAdded(CharSequence word) {
        if (word == null) return false;
        String w = word.toString();
        Set<String> added = sAdded;
        return added.contains(w) || added.contains(key(w));
    }

    static List<String> sortedAdded() {
        return sorted(sAdded);
    }

    static List<String> sortedHidden() {
        return sorted(sHidden);
    }

    private static List<String> sorted(Set<String> set) {
        ArrayList<String> list = new ArrayList<String>(set);
        Collections.sort(list, String.CASE_INSENSITIVE_ORDER);
        return list;
    }

    /** Keep a word. Adding it also brings it back if it was hidden. */
    static synchronized boolean add(Context context, CharSequence word) {
        init(context);
        if (!isWord(word)) return false;
        String w = word.toString();
        HashSet<String> added = new HashSet<String>(sAdded);
        HashSet<String> hidden = new HashSet<String>(sHidden);
        boolean changed = added.add(w);
        changed |= hidden.remove(key(w));
        if (changed) save(added, hidden);
        return true;
    }

    /** Forget a word the user added, without hiding it. */
    static synchronized void forget(Context context, CharSequence word) {
        init(context);
        HashSet<String> added = new HashSet<String>(sAdded);
        if (removeAnyCase(added, word)) save(added, new HashSet<String>(sHidden));
    }

    /** Never suggest this word again (and forget it if the user added it). */
    static synchronized void hide(Context context, CharSequence word) {
        init(context);
        if (word == null || word.length() == 0) return;
        HashSet<String> added = new HashSet<String>(sAdded);
        HashSet<String> hidden = new HashSet<String>(sHidden);
        boolean changed = removeAnyCase(added, word);
        changed |= hidden.add(key(word));
        if (changed) save(added, hidden);
    }

    /** Let a hidden word be suggested again. */
    static synchronized void unhide(Context context, CharSequence word) {
        init(context);
        HashSet<String> hidden = new HashSet<String>(sHidden);
        if (hidden.remove(key(word))) save(new HashSet<String>(sAdded), hidden);
    }

    private static boolean removeAnyCase(Set<String> set, CharSequence word) {
        String k = key(word);
        boolean changed = false;
        for (java.util.Iterator<String> it = set.iterator(); it.hasNext();) {
            if (key(it.next()).equals(k)) {
                it.remove();
                changed = true;
            }
        }
        return changed;
    }

    private static void save(HashSet<String> added, HashSet<String> hidden) {
        sAdded = added;
        sHidden = hidden;
        sPrefs.edit()
                .putStringSet(KEY_ADDED, new HashSet<String>(added))
                .putStringSet(KEY_HIDDEN, new HashSet<String>(hidden))
                .apply();
    }
}
