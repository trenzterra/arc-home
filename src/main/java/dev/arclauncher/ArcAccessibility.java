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
 * Lets the floating button press the system's own Recents (task view) and Back buttons.
 * Android only allows this through an accessibility service the user switches on.
 * It reads nothing on screen: it asks for no events and only performs those two global actions.
 */
public class ArcAccessibility extends AccessibilityService {
    private static ArcAccessibility instance;

    @Override
    protected void onServiceConnected() {
        instance = this;
    }

    @Override
    public boolean onUnbind(Intent intent) {
        instance = null;
        return super.onUnbind(intent);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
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
