package dev.arclauncher;

import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Process;
import android.provider.Settings;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Recently used apps, newest first, from Android's usage history. Launchers can't see other apps'
 * task list, so this needs the "Usage access" permission, which the user grants in Settings.
 */
final class Recents {
    private Recents() {}

    static boolean allowed(Context c) {
        AppOpsManager ops = (AppOpsManager) c.getSystemService(Context.APP_OPS_SERVICE);
        @SuppressWarnings("deprecation")
        int mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.getPackageName());
        return mode == AppOpsManager.MODE_ALLOWED;
    }

    /** Sends the user to grant Usage access. Returns false if the unit has no such screen. */
    static boolean askForAccess(Context c) {
        Toast.makeText(c, "Allow Arc Home usage access so it can see your open apps, then come back", Toast.LENGTH_LONG).show();
        Intent[] tries = {
                new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:" + c.getPackageName())),
                new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS),
        };
        for (Intent i : tries) {
            try {
                c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return true;
            } catch (RuntimeException ignored) {
            }
        }
        Toast.makeText(c, "This unit has no Usage access setting, so open apps can't be listed", Toast.LENGTH_LONG).show();
        return false;
    }

    /**
     * Launchable packages in the order they were last brought to the front, newest first.
     * Arc Home itself is included so callers can tell when home is in front.
     */
    static List<String> packages(Context c) {
        List<String> out = new ArrayList<>();
        if (!allowed(c)) return out;
        UsageStatsManager usm = (UsageStatsManager) c.getSystemService(Context.USAGE_STATS_SERVICE);
        long now = System.currentTimeMillis();
        UsageEvents ev = usm.queryEvents(now - 12L * 60 * 60 * 1000, now);
        Map<String, Long> last = new LinkedHashMap<>();
        UsageEvents.Event e = new UsageEvents.Event();
        while (ev.hasNextEvent()) {
            ev.getNextEvent(e);
            @SuppressWarnings("deprecation")
            boolean front = e.getEventType() == UsageEvents.Event.MOVE_TO_FOREGROUND;
            if (front) last.put(e.getPackageName(), e.getTimeStamp());
        }
        List<Map.Entry<String, Long>> sorted = new ArrayList<>(last.entrySet());
        java.util.Collections.sort(sorted, new java.util.Comparator<Map.Entry<String, Long>>() {
            @Override
            public int compare(Map.Entry<String, Long> a, Map.Entry<String, Long> b) {
                return Long.compare(b.getValue(), a.getValue());
            }
        });
        Map<String, AppEntry> launchable = byPackage(c);
        for (Map.Entry<String, Long> m : sorted) {
            String p = m.getKey();
            if (p.equals(c.getPackageName()) || launchable.containsKey(p)) out.add(p);
        }
        return out;
    }

    static Map<String, AppEntry> byPackage(Context c) {
        Map<String, AppEntry> m = new LinkedHashMap<>();
        for (AppEntry e : Apps.all(c)) {
            if (!m.containsKey(e.component.getPackageName())) m.put(e.component.getPackageName(), e);
        }
        return m;
    }

    /** Open apps other than whatever is in front right now (and other than Arc Home), newest first. */
    static List<AppEntry> others(Context c) {
        List<String> pk = packages(c);
        Map<String, AppEntry> apps = byPackage(c);
        List<AppEntry> out = new ArrayList<>();
        for (int i = 0; i < pk.size(); i++) {
            String p = pk.get(i);
            if (i == 0) continue; // the app in front right now (or home)
            if (p.equals(c.getPackageName())) continue;
            AppEntry e = apps.get(p);
            if (e != null) out.add(e);
        }
        return out;
    }

    /** True if Arc Home (not another app) is the app in front right now. */
    static boolean homeInFront(Context c) {
        List<String> pk = packages(c);
        return pk.isEmpty() || pk.get(0).equals(c.getPackageName());
    }

    /** Brings an app's existing task to the front (or starts it). */
    static void switchTo(Context c, AppEntry e) {
        Intent i = c.getPackageManager().getLaunchIntentForPackage(e.component.getPackageName());
        if (i == null) {
            i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(e.component);
        }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        try {
            c.startActivity(i);
        } catch (RuntimeException ex) {
            Toast.makeText(c, "Can't open " + Prefs.label(c, e), Toast.LENGTH_SHORT).show();
        }
    }

    /** Swaps to the app used before the current one. */
    static void switchToLast(Context c) {
        // Best source: the accessibility service sees every app switch as it happens.
        String p = ArcAccessibility.lastApp(c);
        if (p != null) {
            AppEntry e = byPackage(c).get(p);
            if (e != null) {
                switchTo(c, e);
                Toast.makeText(c, Prefs.label(c, e), Toast.LENGTH_SHORT).show();
                return;
            }
        }
        if (ArcAccessibility.ready()) {
            Toast.makeText(c, "No other app used yet", Toast.LENGTH_SHORT).show();
            return;
        }
        // Fallback: Android's usage history.
        if (!allowed(c)) {
            askForAccess(c);
            return;
        }
        List<AppEntry> o = others(c);
        if (o.isEmpty()) {
            Toast.makeText(c, "No other open app", Toast.LENGTH_SHORT).show();
            return;
        }
        switchTo(c, o.get(0));
        Toast.makeText(c, Prefs.label(c, o.get(0)), Toast.LENGTH_SHORT).show();
    }
}
