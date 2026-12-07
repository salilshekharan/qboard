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
import android.database.Cursor;
import android.provider.ContactsContract.CommonDataKinds.Email;
import android.util.Patterns;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Email addresses Qboard can suggest: the ones the user saved, plus (only if
 * they turned on contact suggestions) their contacts' addresses. Saved and
 * removed addresses live in the app's private storage on this device; contact
 * addresses are read when needed and never stored.
 */
final class QEmails {
    static final String FILE = "qboard_emails";
    static final String KEY_SAVED = "saved";
    static final String KEY_HIDDEN = "hidden";

    /** Offered after "name@" when nothing saved fits. */
    private static final String[] COMMON_DOMAINS = {
        "gmail.com", "outlook.com", "yahoo.com", "hotmail.com", "icloud.com",
        "live.com", "proton.me", "rediffmail.com",
    };

    private static final long CONTACTS_REFRESH_MS = 10 * 60 * 1000;

    private static SharedPreferences sPrefs;
    private static volatile Set<String> sSaved = Collections.emptySet();
    private static volatile Set<String> sHidden = Collections.emptySet();
    private static volatile List<String> sContacts = Collections.emptyList();
    private static long sContactsLoadedAt;
    private static boolean sContactsLoading;

    private QEmails() {}

    static synchronized void init(Context context) {
        if (sPrefs != null) return;
        sPrefs = context.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
        sSaved = new HashSet<String>(sPrefs.getStringSet(KEY_SAVED, Collections.<String>emptySet()));
        sHidden = new HashSet<String>(sPrefs.getStringSet(KEY_HIDDEN, Collections.<String>emptySet()));
    }

    private static String key(CharSequence email) {
        return email.toString().trim().toLowerCase(Locale.ROOT);
    }

    /** True for a complete address such as name@example.com. */
    static boolean isEmail(CharSequence text) {
        if (text == null || text.length() < 6 || text.length() > 254) return false;
        return Patterns.EMAIL_ADDRESS.matcher(text).matches();
    }

    /** True for a character that can be part of an address being typed. */
    static boolean isEmailChar(char c) {
        return Character.isLetterOrDigit(c) || c == '@' || c == '.' || c == '_'
                || c == '-' || c == '+' || c == '%';
    }

    static boolean isSaved(CharSequence email) {
        return email != null && sSaved.contains(key(email));
    }

    /** Saved, or a contact's address the user hasn't removed. */
    static boolean isKnown(CharSequence email) {
        if (email == null) return false;
        String k = key(email);
        return sSaved.contains(k) || (sContacts.contains(k) && !sHidden.contains(k));
    }

    static List<String> sortedSaved() {
        ArrayList<String> list = new ArrayList<String>(sSaved);
        Collections.sort(list);
        return list;
    }

    static synchronized boolean add(Context context, CharSequence email) {
        init(context);
        if (!isEmail(email)) return false;
        String k = key(email);
        HashSet<String> saved = new HashSet<String>(sSaved);
        HashSet<String> hidden = new HashSet<String>(sHidden);
        boolean changed = saved.add(k);
        changed |= hidden.remove(k);
        if (changed) save(saved, hidden);
        return true;
    }

    /** Stop suggesting this address, whether the user saved it or it is a contact's. */
    static synchronized void remove(Context context, CharSequence email) {
        init(context);
        if (email == null) return;
        String k = key(email);
        HashSet<String> saved = new HashSet<String>(sSaved);
        HashSet<String> hidden = new HashSet<String>(sHidden);
        boolean changed = saved.remove(k);
        if (sContacts.contains(k)) changed |= hidden.add(k);
        if (changed) save(saved, hidden);
    }

    private static void save(HashSet<String> saved, HashSet<String> hidden) {
        sSaved = saved;
        sHidden = hidden;
        sPrefs.edit()
                .putStringSet(KEY_SAVED, new HashSet<String>(saved))
                .putStringSet(KEY_HIDDEN, new HashSet<String>(hidden))
                .apply();
    }

    /**
     * Addresses that complete what has been typed so far: saved ones first,
     * then contacts, then the typed name with a known domain. The typed text
     * itself is never included.
     */
    static List<String> matches(String typed, int max) {
        String t = typed.toLowerCase(Locale.ROOT);
        LinkedHashSet<String> out = new LinkedHashSet<String>();
        for (String e : sortedSaved()) {
            if (out.size() >= max) break;
            if (e.startsWith(t) && !e.equals(t)) out.add(e);
        }
        Set<String> hidden = sHidden;
        for (String e : sContacts) {
            if (out.size() >= max) break;
            if (e.startsWith(t) && !e.equals(t) && !hidden.contains(e)) out.add(e);
        }
        int at = t.indexOf('@');
        if (at > 0 && t.indexOf('@', at + 1) < 0) {
            String local = t.substring(0, at);
            String domain = t.substring(at + 1);
            LinkedHashSet<String> domains = new LinkedHashSet<String>();
            for (String e : sortedSaved()) domains.add(e.substring(e.indexOf('@') + 1));
            Collections.addAll(domains, COMMON_DOMAINS);
            for (String d : domains) {
                if (out.size() >= max) break;
                if (d.startsWith(domain) && !d.equals(domain)) out.add(local + "@" + d);
            }
        }
        return new ArrayList<String>(out);
    }

    /**
     * Read the contacts' addresses (in the background) when contact
     * suggestions are on, or drop them when they are off.
     */
    static void useContacts(final Context context, boolean enabled) {
        init(context);
        if (!enabled) {
            sContacts = Collections.emptyList();
            sContactsLoadedAt = 0;
            return;
        }
        synchronized (QEmails.class) {
            long now = android.os.SystemClock.uptimeMillis();
            if (sContactsLoading || (sContactsLoadedAt != 0
                    && now - sContactsLoadedAt < CONTACTS_REFRESH_MS)) return;
            sContactsLoading = true;
        }
        final Context app = context.getApplicationContext();
        new Thread("QEmails") {
            public void run() {
                LinkedHashSet<String> found = new LinkedHashSet<String>();
                Cursor c = null;
                try {
                    c = app.getContentResolver().query(Email.CONTENT_URI,
                            new String[] { Email.ADDRESS }, null, null, null);
                    while (c != null && c.moveToNext()) {
                        String a = c.getString(0);
                        if (a != null && isEmail(a.trim())) found.add(key(a));
                    }
                } catch (RuntimeException e) {
                    // No permission any more, or no contacts provider: no contact addresses.
                } finally {
                    if (c != null) c.close();
                }
                sContacts = new ArrayList<String>(found);
                synchronized (QEmails.class) {
                    sContactsLoadedAt = android.os.SystemClock.uptimeMillis();
                    sContactsLoading = false;
                }
            }
        }.start();
    }
}
