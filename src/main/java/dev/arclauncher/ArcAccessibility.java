package dev.arclauncher;

import android.accessibilityservice.AccessibilityService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Toast;

/**
 * Lets the floating button press the system's own Recents (task view) and Back buttons, and keeps a
 * short history of which app is in front so "Switch to last app" always means the one you were just in.
 * Android only allows this through an accessibility service the user switches on. It only looks at
 * which app's window comes to the front (the package name), never at what's on screen.
 */
public class ArcAccessibility extends AccessibilityService {
    private static ArcAccessibility instance;

    /** Apps in the order they were last in front, newest first. Arc Home itself stands for "home". */
    private static final java.util.LinkedList<String> history = new java.util.LinkedList<>();

    @Override
    protected void onServiceConnected() {
        instance = this;
        android.accessibilityservice.AccessibilityServiceInfo info = getServiceInfo();
        if (info == null) info = new android.accessibilityservice.AccessibilityServiceInfo();
        info.eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED;
        info.feedbackType = android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_GENERIC;
        info.notificationTimeout = 100;
        setServiceInfo(info);
    }

    @Override
    public boolean onUnbind(Intent intent) {
        instance = null;
        return super.onUnbind(intent);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        CharSequence pkg = event.getPackageName();
        if (pkg == null) return;
        String p = pkg.toString();
        // Only real apps (and home) count: skip the status bar, keyboard, the unit's volume pop-up, etc.
        boolean home = p.equals(getPackageName());
        if (!home && getPackageManager().getLaunchIntentForPackage(p) == null) return;
        synchronized (history) {
            history.remove(p);
            history.addFirst(p);
            while (history.size() > 20) history.removeLast();
        }
    }

    /**
     * The app you were in before the one in front now (or, from home, the last app you used).
     * Null if unknown (service off or nothing seen yet).
     */
    static String lastApp(Context c) {
        if (instance == null) return null;
        String me = c.getPackageName();
        synchronized (history) {
            for (int i = 1; i < history.size(); i++) {
                if (!history.get(i).equals(me)) return history.get(i);
            }
        }
        return null;
    }

    @Override
    public void onInterrupt() {
    }

    static boolean enabled(Context c) {
        if (instance != null) return true;
        String list = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (TextUtils.isEmpty(list)) return false;
        String me = new ComponentName(c, ArcAccessibility.class).flattenToString();
        for (String s : list.split(":")) if (s.equalsIgnoreCase(me)) return true;
        return false;
    }

    static void askToEnable(Context c) {
        Toast.makeText(c, "Turn on Arc Home in Accessibility so the button can open the task view, then come back",
                Toast.LENGTH_LONG).show();
        try {
            c.startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (RuntimeException e) {
            Toast.makeText(c, "Couldn't open Accessibility settings", Toast.LENGTH_LONG).show();
        }
    }

    /** Runs a global action (e.g. GLOBAL_ACTION_RECENTS); asks the user to enable the service if needed. */
    static boolean global(Context c, int action) {
        if (instance == null) {
            askToEnable(c);
            return false;
        }
        return instance.performGlobalAction(action);
    }

    static boolean ready() {
        return instance != null;
    }
}
