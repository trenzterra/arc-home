package dev.arclauncher;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

/**
 * The head unit's own volume (FYT/UIS units keep it in their sound module, 4, not in Android).
 * The unit reports the level on update code 2 and mute on code 3. It can only be stepped up or down,
 * so the slider sends one step per notch moved.
 */
final class SyuVolume {
    static final int MODULE = 4, U_LEVEL = 2, U_MUTE = 3, C_VOL = 0;
    private static final int UP = -1, DOWN = -2, UNMUTE = -4, MUTE_SWITCH = -5;
    /** Most FYT units go up to 40; if we ever see higher, that wins. */
    private static final int USUAL_MAX = 40;

    interface Listener {
        void onVolume(int level, boolean muted);
    }

    static int level = -1;
    static boolean muted;
    private static int seenMax;
    private static Listener listener;

    private static final Handler h = new Handler(Looper.getMainLooper());
    private static Context app;

    private SyuVolume() {}

    static int max() {
        return Math.max(USUAL_MAX, seenMax);
    }

    static boolean known() {
        return level >= 0;
    }

    static void setListener(Listener l) {
        listener = l;
    }

    /** Called by SyuKeys for every sound-module update. */
    static void onUpdate(int code, int[] ints) {
        if (ints == null || ints.length == 0) return;
        if (code == U_LEVEL) {
            if (ints[0] < 0 || ints[0] > 100) return; // not a volume level
            level = ints[0];
            seenMax = Math.max(seenMax, level);
        } else if (code == U_MUTE) {
            muted = ints[0] != 0;
        } else {
            return;
        }
        if (listener != null) listener.onVolume(level, muted);
    }

    static void step(Context c, boolean up) {
        SyuKeys.command(c, MODULE, C_VOL, new int[]{up ? UP : DOWN});
    }

    static void toggleMute(Context c) {
        SyuKeys.command(c, MODULE, C_VOL, new int[]{MUTE_SWITCH});
    }

    /**
     * Moves the volume by `delta` steps (from the slider), sent one at a time 50 ms apart. Works even if
     * the unit never reports its level: the shown level is estimated until the next real report.
     */
    static void nudge(Context c, int delta) {
        if (delta == 0) return;
        app = c;
        if (muted && delta > 0) {
            SyuKeys.command(app, MODULE, C_VOL, new int[]{UNMUTE});
            muted = false;
        }
        boolean idle = pending == 0;
        pending += delta;
        if (level >= 0) level = Math.max(0, Math.min(max(), level + delta));
        if (idle) h.post(sender);
    }

    private static int pending;
    private static final Runnable sender = new Runnable() {
        @Override
        public void run() {
            if (pending == 0 || app == null) return;
            boolean up = pending > 0;
            pending += up ? -1 : 1;
            // Exactly what the - / + buttons do, at the same pace as holding them.
            SwipeActions.runAction(app, up ? SwipeActions.VOL_UP : SwipeActions.VOL_DOWN);
            if (pending != 0) h.postDelayed(this, 150);
        }
    };
}
