package dev.arclauncher;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.widget.Toast;

import java.util.List;

/** What each swipe-bar gesture does. Stored per gesture; an app is stored as "app:<component>". */
final class SwipeActions {
    static final String[] GESTURES = {"left", "right", "up", "down", "tap", "hold"};
    static final String[] GESTURE_NAMES = {"Flick left", "Flick right", "Flick up", "Flick down", "Tap", "Hold (without dragging)"};

    static final String NONE = "none", HOME = "home", NEXT = "next", PREV = "prev",
            VOLUME = "volume", VOL_UP = "vol_up", VOL_DOWN = "vol_down", MUTE = "mute", ALL_APPS = "all_apps",
            LAST_APP = "last_app", OPEN_APPS = "open_apps", BACK = "back", MENU = "menu", CONTROLS = "controls";
    /** Fixed actions offered in the picker, in order; "Open an app…" is added after these. */
    static final String[] ACTIONS = {MENU, CONTROLS, HOME, BACK, LAST_APP, OPEN_APPS, NEXT, PREV, VOLUME, VOL_UP, VOL_DOWN, MUTE, ALL_APPS, NONE};
    static final String[] ACTION_NAMES = {"Quick menu (ring of shortcuts)", "Volume & brightness panel", "Go home", "Back", "Switch to last app", "Show open apps (task view)", "Next home screen app", "Previous home screen app",
            "Show volume controls", "Volume up", "Volume down", "Mute / unmute", "All apps", "Do nothing"};
    /** Short names and symbols for the quick menu ring. */
    static final String[] SHORT_NAMES = {"Menu", "Vol / light", "Home", "Back", "Last app", "Open apps", "Next", "Previous",
            "Volume", "Vol +", "Vol \u2212", "Mute", "All apps", ""};
    static final String[] GLYPHS = {"\u2630", "\u263C", "\u2302", "\u21A9", "\u21C4", "\u2750", "\u00BB", "\u00AB",
            "\u266A", "+", "\u2212", "\u00D7", "", ""};
    static final int MAX_RING = 8;

    private SwipeActions() {}

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("swipe_bar", Context.MODE_PRIVATE);
    }

    static String defaultFor(String gesture) {
        switch (gesture) {
            case "left": return NEXT;
            case "right": return PREV;
            case "up": return VOL_UP;
            case "down": return VOL_DOWN;
            case "tap": return HOME;
            case "hold": return MENU;
            default: return NONE;
        }
    }

    // ---- look of the floating button ----
    static final int[] SIZES = {56, 76, 100, 128};
    static final String[] SIZE_NAMES = {"Small", "Medium", "Large", "Extra large"};
    static final int[] OPACITIES = {100, 75, 50, 30};
    static final String[] OPACITY_NAMES = {"Solid", "Slightly see-through", "See-through", "Faint"};

    static int sizeIndex(Context c) {
        return Math.max(0, Math.min(SIZES.length - 1, sp(c).getInt("bubble_size", 1)));
    }

    static void setSizeIndex(Context c, int i) {
        sp(c).edit().putInt("bubble_size", i).apply();
    }

    /** Default is "See-through" (50%). */
    static int opacityIndex(Context c) {
        return Math.max(0, Math.min(OPACITIES.length - 1, sp(c).getInt("bubble_opacity", 2)));
    }

    static void setOpacityIndex(Context c, int i) {
        sp(c).edit().putInt("bubble_opacity", i).apply();
    }

    static String get(Context c, String gesture) {
        return sp(c).getString(gesture, defaultFor(gesture));
    }

    static void set(Context c, String gesture, String action) {
        sp(c).edit().putString(gesture, action).apply();
    }

    static String describe(Context c, String action) {
        if (action.startsWith("app:")) {
            ComponentName cn = ComponentName.unflattenFromString(action.substring(4));
            AppEntry e = cn == null ? null : Apps.byKey(c).get(cn.flattenToString());
            return "Open " + (e != null ? Prefs.label(c, e) : "(app not installed)");
        }
        for (int i = 0; i < ACTIONS.length; i++) if (ACTIONS[i].equals(action)) return ACTION_NAMES[i];
        return "Do nothing";
    }

    // ---- quick menu ring ----

    /** Items on the quick menu ring, in order round the circle from the top. */
    static List<String> ringItems(Context c) {
        String saved = sp(c).getString("ring_items", null);
        List<String> out = new java.util.ArrayList<>();
        if (saved == null) {
            out.add(HOME);
            out.add(BACK);
            out.add(LAST_APP);
            out.add(OPEN_APPS);
            out.add(CONTROLS);
            for (AppEntry e : Apps.homeEntries(c)) {
                if (out.size() >= MAX_RING) break;
                out.add("app:" + e.key());
            }
            return out;
        }
        for (String a : saved.split("\n")) if (!a.isEmpty()) out.add(a);
        return out;
    }

    static void setRingItems(Context c, List<String> items) {
        StringBuilder b = new StringBuilder();
        for (String a : items) b.append(a).append('\n');
        sp(c).edit().putString("ring_items", b.toString()).apply();
    }

    static void resetRingItems(Context c) {
        sp(c).edit().remove("ring_items").apply();
    }

    private static int indexOf(String action) {
        for (int i = 0; i < ACTIONS.length; i++) if (ACTIONS[i].equals(action)) return i;
        return -1;
    }

    static String shortName(Context c, String action) {
        if (action.startsWith("app:")) return describe(c, action).replaceFirst("^Open ", "");
        int i = indexOf(action);
        return i < 0 ? "" : SHORT_NAMES[i];
    }

    static String glyph(String action) {
        int i = indexOf(action);
        return i < 0 ? "" : GLYPHS[i];
    }

    /** App icon (or the All apps grid) for a ring item, or null to show its symbol. */
    static android.graphics.drawable.Drawable icon(Context c, String action) {
        if (ALL_APPS.equals(action)) return new GridIcon();
        if (!action.startsWith("app:")) return null;
        ComponentName cn = ComponentName.unflattenFromString(action.substring(4));
        AppEntry e = cn == null ? null : Apps.byKey(c).get(cn.flattenToString());
        return e == null ? null : e.icon(c.getPackageManager());
    }

    /** Position in the next/previous order: 0 = home, 1..n = home screen shortcuts. */
    static int position = 0;

    static void run(Context c, String gesture) {
        runAction(c, get(c, gesture));
    }

    static void runAction(Context c, String a) {
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        switch (a) {
            case NONE: return;
            case MENU: GestureBarService.showRing(c); return;
            case CONTROLS: GestureBarService.showControls(c); return;
            case HOME: goHome(c); return;
            case NEXT: step(c, 1); return;
            case PREV: step(c, -1); return;
            // FYT/UIS units keep volume in their own sound module (4); Android's volume doesn't reach the amp.
            // Volume command 0: -1 up, -2 down, -5 mute on/off, -6 show the unit's volume display.
            case VOLUME:
                if (!SyuKeys.command(c, 4, 0, new int[]{-6}))
                    am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_SAME, AudioManager.FLAG_SHOW_UI);
                return;
            case VOL_UP:
                if (SyuVolume.known()) SyuVolume.step(c, true);
                else if (!SyuKeys.command(c, 4, 0, new int[]{-1}))
                    am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI);
                return;
            case VOL_DOWN:
                if (SyuVolume.known()) SyuVolume.step(c, false);
                else if (!SyuKeys.command(c, 4, 0, new int[]{-2}))
                    am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI);
                return;
            case MUTE:
                if (!SyuKeys.command(c, 4, 0, new int[]{-5}))
                    am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, AudioManager.FLAG_SHOW_UI);
                return;
            case LAST_APP:
                Recents.switchToLast(c);
                return;
            case OPEN_APPS:
                // The unit's own task view, through the accessibility service.
                ArcAccessibility.global(c, android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_RECENTS);
                return;
            case BACK:
                ArcAccessibility.global(c, android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK);
                return;
            case ALL_APPS:
                start(c, new Intent(c, AllAppsActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), "All apps");
                return;
            default:
                if (a.startsWith("app:")) {
                    ComponentName cn = ComponentName.unflattenFromString(a.substring(4));
                    if (cn != null) start(c, launchIntent(cn), describe(c, a).replaceFirst("^Open ", ""));
                }
        }
    }

    private static Intent launchIntent(ComponentName cn) {
        return new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(cn)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
    }

    private static void start(Context c, Intent i, String name) {
        try {
            c.startActivity(i);
        } catch (RuntimeException ex) {
            Toast.makeText(c, "Can't open " + name, Toast.LENGTH_SHORT).show();
        }
    }

    static void goHome(Context c) {
        position = 0;
        start(c, new Intent(c, HomeActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP), "home");
    }

    private static void step(Context c, int delta) {
        List<AppEntry> apps = Apps.homeEntries(c);
        int next = Math.max(0, Math.min(apps.size(), position + delta));
        if (next == position) return;
        position = next;
        if (next == 0) {
            goHome(c);
        } else {
            AppEntry e = apps.get(next - 1);
            start(c, launchIntent(e.component), Prefs.label(c, e));
            Toast.makeText(c, Prefs.label(c, e), Toast.LENGTH_SHORT).show();
        }
    }
}
