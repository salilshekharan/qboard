/*
 * Copyright (C) 2008 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.pocketworkstation.pckeyboard;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.database.ContentObserver;
import android.database.Cursor;
import android.provider.UserDictionary.Words;
import android.util.Log;

public class UserDictionary extends ExpandableDictionary {
    
    private static final String[] PROJECTION = {
        Words._ID,
        Words.WORD,
        Words.FREQUENCY
    };
    
    private static final int INDEX_WORD = 1;
    private static final int INDEX_FREQUENCY = 2;

    private static final String TAG = "HK/UserDictionary";
    
    private ContentObserver mObserver;
    private String mLocale;
    // Qboard keeps its own list of added words too, so adding and removing
    // works even where Android's shared personal dictionary is off limits.
    private android.content.SharedPreferences.OnSharedPreferenceChangeListener mWordsListener;

    public UserDictionary(Context context, String locale) {
        super(context, Suggest.DIC_USER);
        mLocale = locale;
        // Perform a managed query. The Activity will handle closing and requerying the cursor
        // when needed.
        ContentResolver cres = context.getContentResolver();
        
        cres.registerContentObserver(Words.CONTENT_URI, true, mObserver = new ContentObserver(null) {
            @Override
            public void onChange(boolean self) {
                setRequiresReload(true);
            }
        });

        mWordsListener = new android.content.SharedPreferences.OnSharedPreferenceChangeListener() {
            public void onSharedPreferenceChanged(android.content.SharedPreferences sp, String key) {
                setRequiresReload(true);
            }
        };
        QWords.prefs(context).registerOnSharedPreferenceChangeListener(mWordsListener);

        loadDictionary();
    }

    @Override
    public synchronized void close() {
        if (mObserver != null) {
            getContext().getContentResolver().unregisterContentObserver(mObserver);
            mObserver = null;
        }
        if (mWordsListener != null) {
            QWords.prefs(getContext()).unregisterOnSharedPreferenceChangeListener(mWordsListener);
            mWordsListener = null;
        }
        super.close();
    }

    @Override
    public void loadDictionaryAsync() {
        Cursor cursor = null;
        try {
            cursor = getContext().getContentResolver()
                    .query(Words.CONTENT_URI, PROJECTION, "(locale IS NULL) or (locale=?)",
                            new String[] { mLocale }, null);
        } catch (RuntimeException e) {
            // Android only lets the current keyboard read the shared list.
        }
        clearDictionary();
        addWords(cursor);
        final int maxWordLength = getMaxWordLength();
        for (String word : QWords.added()) {
            if (word.length() < maxWordLength) super.addWord(word, 200);
        }
    }

    /**
     * Qboard: take a word out again, from our own list and (where Android
     * allows it) from the shared personal dictionary.
     */
    public synchronized void removeWord(final String word) {
        deleteFromSystem(getContext(), word);
        setRequiresReload(true);
    }

    /** Best effort: also take the word out of Android's shared personal dictionary. */
    static void deleteFromSystem(Context context, final String word) {
        final ContentResolver contentResolver = context.getApplicationContext().getContentResolver();
        new Thread("removeWord") {
            public void run() {
                try {
                    contentResolver.delete(Words.CONTENT_URI, Words.WORD + "=?",
                            new String[] { word });
                } catch (RuntimeException e) {
                    // Not ours to change.
                }
            }
        }.start();
    }

    /**
     * Adds a word to the dictionary and makes it persistent.
     * @param word the word to add. If the word is capitalized, then the dictionary will
     * recognize it as a capitalized word when searched.
     * @param frequency the frequency of occurrence of the word. A frequency of 255 is considered
     * the highest.
     * @TODO use a higher or float range for frequency
     */
    @Override
    public synchronized void addWord(String word, int frequency) {
        // Force load the dictionary here synchronously
        if (getRequiresReload()) loadDictionaryAsync();
        // Safeguard against adding long words. Can cause stack overflow.
        if (word.length() >= getMaxWordLength()) return;

        super.addWord(word, frequency);
        QWords.add(getContext(), word);

        // Update the user dictionary provider
        final ContentValues values = new ContentValues(5);
        values.put(Words.WORD, word);
        values.put(Words.FREQUENCY, frequency);
        values.put(Words.LOCALE, mLocale);
        values.put(Words.APP_ID, 0);

        final ContentResolver contentResolver = getContext().getContentResolver();
        new Thread("addWord") {
            public void run() {
                try {
                    contentResolver.insert(Words.CONTENT_URI, values);
                } catch (RuntimeException e) {
                    // Kept in Qboard's own list regardless.
                }
            }
        }.start();

        // In case the above does a synchronous callback of the change observer
        setRequiresReload(false);
    }

    @Override
    public synchronized void getWords(final WordComposer codes, final WordCallback callback,
            int[] nextLettersFrequencies) {
        super.getWords(codes, callback, nextLettersFrequencies);
    }

    @Override
    public synchronized boolean isValidWord(CharSequence word) {
        return super.isValidWord(word);
    }

    private void addWords(Cursor cursor) {
        if (cursor == null) return;

        final int maxWordLength = getMaxWordLength();
        if (cursor.moveToFirst()) {
            while (!cursor.isAfterLast()) {
                String word = cursor.getString(INDEX_WORD);
                int frequency = cursor.getInt(INDEX_FREQUENCY);
                // Safeguard against adding really long words. Stack may overflow due
                // to recursion
                if (word != null && word.length() < maxWordLength && !QWords.isHidden(word)) {
                    super.addWord(word, frequency);
                }
                cursor.moveToNext();
            }
        }
        cursor.close();
    }
}
