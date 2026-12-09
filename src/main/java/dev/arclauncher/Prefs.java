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

    // ---- custom names for home screen icons ----

    private static SharedPreferences names(Context c) {
        return c.getSharedPreferences("labels", Context.MODE_PRIVATE);
    }

    /** The name shown for an app: the user's own name if they set one, else the app's name. */
    static String label(Context c, AppEntry e) {
        String custom = names(c).getString(e.key(), null);
        return custom == null || custom.trim().isEmpty() ? e.label : custom;
    }

    static boolean hasCustomLabel(Context c, AppEntry e) {
        return names(c).contains(e.key());
    }

    /** null or blank restores the app's own name. */
    static void setLabel(Context c, AppEntry e, String name) {
        if (name == null || name.trim().isEmpty()) names(c).edit().remove(e.key()).apply();
        else names(c).edit().putString(e.key(), name.trim()).apply();
    }

    static boolean swipeBar(Context c) {
        return sp(c).getBoolean("swipe_bar", false);
    }

    static void setSwipeBar(Context c, boolean on) {
        sp(c).edit().putBoolean("swipe_bar", on).apply();
    }

    /** Home layout: false = one scrolling row, true = every icon on an arc. */
    static boolean arc(Context c) {
        return sp(c).getBoolean("arc_layout", false);
    }

    static void setArc(Context c, boolean on) {
        sp(c).edit().putBoolean("arc_layout", on).apply();
    }

    /**
     * Where shortcut i (0-based) sits on the arc: 0 is the centre, then the rest alternate right, left,
     * right, left outwards. "All apps" always takes the far left end.
     */
    static String arcPosition(int i) {
        if (i == 0) return "Centre";
        return (i % 2 == 1 ? "Right " + ((i + 1) / 2) : "Left " + (i / 2));
    }
}
