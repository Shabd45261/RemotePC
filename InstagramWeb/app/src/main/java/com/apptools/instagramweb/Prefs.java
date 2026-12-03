package com.apptools.instagramweb;

import android.content.Context;
import android.content.SharedPreferences;

final class Prefs {
    private static final String NAME = "ytweb_settings";
    private static final String KEY_ADBLOCK = "adblock";
    private static final String KEY_BACKGROUND = "background";
    private static final String KEY_AGGRESSIVE = "aggressive";
    private static final String KEY_QUALITY = "qualitycap";
    private static final String KEY_DARK = "dark";
    private static final String KEY_DESKTOP = "desktop";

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

    static boolean isBackground(Context c) {
        return p(c).getBoolean(KEY_BACKGROUND, true);
    }

    static void setBackground(Context c, boolean v) {
        p(c).edit().putBoolean(KEY_BACKGROUND, v).apply();
    }

    static boolean isAggressive(Context c) {
        return p(c).getBoolean(KEY_AGGRESSIVE, true);
    }

    static void setAggressive(Context c, boolean v) {
        p(c).edit().putBoolean(KEY_AGGRESSIVE, v).apply();
    }

    static boolean isQualityCap(Context c) {
        return p(c).getBoolean(KEY_QUALITY, true);
    }

    static void setQualityCap(Context c, boolean v) {
        p(c).edit().putBoolean(KEY_QUALITY, v).apply();
    }

    static boolean isDark(Context c) {
        return p(c).getBoolean(KEY_DARK, true);
    }

    static void setDark(Context c, boolean v) {
        p(c).edit().putBoolean(KEY_DARK, v).apply();
    }

    static boolean isDesktop(Context c) {
        return p(c).getBoolean(KEY_DESKTOP, true);
    }

    static void setDesktop(Context c, boolean v) {
        p(c).edit().putBoolean(KEY_DESKTOP, v).apply();
    }
}
