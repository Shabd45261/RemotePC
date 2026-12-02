package com.apptools.whatsappweb;

import android.content.Context;
import android.content.SharedPreferences;

final class Prefs {
    private static final String NAME = "waweb_settings";
    private static final String KEY_ADBLOCK = "adblock";
    private static final String KEY_DESKTOP = "desktop";
    private static final String KEY_DARK = "dark";

    private Prefs() {
    }

    private static SharedPreferences p(Context c) {
        return c.getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    static boolean isAdBlock(Context c) {
        return p(c).getBoolean(KEY_ADBLOCK, true);
    }

    static void setAdBlock(Context c, boolean v) {
        p(c).edit().putBoolean(KEY_ADBLOCK, v).apply();
    }

    static boolean isDesktop(Context c) {
        return p(c).getBoolean(KEY_DESKTOP, true);
    }

    static void setDesktop(Context c, boolean v) {
        p(c).edit().putBoolean(KEY_DESKTOP, v).apply();
    }

    static boolean isDark(Context c) {
        return p(c).getBoolean(KEY_DARK, true);
    }

    static void setDark(Context c, boolean v) {
        p(c).edit().putBoolean(KEY_DARK, v).apply();
    }
}
