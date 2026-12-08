package dev.arclauncher;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;

/** Stores the ordered list of home screen shortcuts and the accent colour. */
final class Prefs {
    private static final String FILE = "launcher";
    private static final String KEY_SHORTCUTS = "shortcuts";
    private static final String KEY_ACCENT = "accent";

    private Prefs() {}

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    /** Returns null when the user has never saved a list (first run). */
    static List<String> shortcuts(Context c) {
        String raw = sp(c).getString(KEY_SHORTCUTS, null);
        if (raw == null) return null;
        List<String> out = new ArrayList<>();
        for (String s : raw.split("\n")) {
            if (!s.trim().isEmpty() && !out.contains(s)) out.add(s.trim());
        }
        return out;
    }

    static void setShortcuts(Context c, List<String> keys) {
        StringBuilder b = new StringBuilder();
        for (String k : keys) {
            if (b.length() > 0) b.append('\n');
            b.append(k);
        }
        sp(c).edit().putString(KEY_SHORTCUTS, b.toString()).apply();
    }

    static int accent(Context c) {
        return sp(c).getInt(KEY_ACCENT, Ui.ACCENTS[0]);
    }

    static void setAccent(Context c, int color) {
        sp(c).edit().putInt(KEY_ACCENT, color).apply();
    }
}
