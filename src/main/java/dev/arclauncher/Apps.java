package dev.arclauncher;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.provider.Settings;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Lists installed apps, picks starter shortcuts and launches things. */
final class Apps {
    private static List<AppEntry> cache;

    private Apps() {}

    static synchronized void invalidate() {
        cache = null;
    }

    static synchronized List<AppEntry> all(Context c) {
        if (cache != null) return cache;
        PackageManager pm = c.getPackageManager();
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> found = pm.queryIntentActivities(i, 0);
        List<AppEntry> out = new ArrayList<>();
        for (ResolveInfo r : found) {
            if (r.activityInfo == null) continue;
            if (c.getPackageName().equals(r.activityInfo.packageName)) continue;
            out.add(new AppEntry(r, pm));
        }
        Collections.sort(out, new Comparator<AppEntry>() {
            @Override
            public int compare(AppEntry a, AppEntry b) {
                return a.label.compareToIgnoreCase(b.label);
            }
        });
        cache = out;
        return out;
    }

    static Map<String, AppEntry> byKey(Context c) {
        Map<String, AppEntry> m = new LinkedHashMap<>();
        for (AppEntry e : all(c)) m.put(e.key(), e);
        return m;
    }

    /** Current home shortcuts, resolved to installed apps. Uninstalled apps are skipped. */
    static List<AppEntry> homeEntries(Context c) {
        List<String> keys = Prefs.shortcuts(c);
        if (keys == null) {
            keys = suggested(c);
            Prefs.setShortcuts(c, keys);
        }
        Map<String, AppEntry> m = byKey(c);
        List<AppEntry> out = new ArrayList<>();
        for (String k : keys) {
            AppEntry e = m.get(k);
            if (e != null) out.add(e);
        }
        return out;
    }

    /**
     * Starter shortcuts for a car: navigation, music, phone, radio, phone mirroring, settings.
     * Matched on package name and label, so it works across head unit firmware builds.
     */
    static List<String> suggested(Context c) {
        String[][] groups = {
                {"navigation", "maps", "waze", "sygic", "navi", "gps"},
                {"spotify", "music", "player", "media", "audio"},
                {"bluetooth", "dialer", ".bt", "phone"},
                {"radio", ".fm"},
                {"carplay", "zlink", "autokit", "carlink", "android auto"},
                {"settings"},
        };
        List<AppEntry> apps = all(c);
        List<String> chosen = new ArrayList<>();
        for (String[] words : groups) {
            for (AppEntry e : apps) {
                String hay = (e.component.getPackageName() + " " + e.label).toLowerCase(Locale.ROOT);
                boolean hit = false;
                for (String w : words) if (hay.contains(w)) { hit = true; break; }
                if (hit && !chosen.contains(e.key())) {
                    chosen.add(e.key());
                    break;
                }
            }
        }
        for (AppEntry e : apps) {
            if (chosen.size() >= 5) break;
            if (!chosen.contains(e.key())) chosen.add(e.key());
        }
        return chosen;
    }

    static void launch(Activity a, ComponentName cn) {
        Intent i = new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(cn)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        try {
            a.startActivity(i);
        } catch (ActivityNotFoundException | SecurityException ex) {
            Toast.makeText(a, "Can't open that app", Toast.LENGTH_SHORT).show();
        }
    }

    static void openAppInfo(Activity a, ComponentName cn) {
        try {
            a.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", cn.getPackageName(), null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (ActivityNotFoundException ex) {
            Toast.makeText(a, "App info isn't available on this unit", Toast.LENGTH_SHORT).show();
        }
    }
}
