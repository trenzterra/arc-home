package dev.arclauncher;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

/**
 * The head unit's own volume (FYT/UIS units keep it in their sound module, 4, not in Android).
 * The unit reports the level on update code 2 and mute on code 3. It can only be stepped up or down,
 * so setting a level steps one at a time, waiting for each new level to be reported.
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
    private static int target = -1, firstDir, misses;
    private static long until;
    private static final Runnable timeout = new Runnable() {
        @Override
        public void run() {
            misses++;
            pump();
        }
    };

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
            level = ints[0];
            seenMax = Math.max(seenMax, level);
            if (target >= 0) {
                h.removeCallbacks(timeout);
                pump();
            }
        } else if (code == U_MUTE) {
            muted = ints[0] != 0;
        } else {
            return;
        }
        if (listener != null) listener.onVolume(level, muted);
    }

    static void step(Context c, boolean up) {
        target = -1;
        SyuKeys.command(c, MODULE, C_VOL, new int[]{up ? UP : DOWN});
    }

    static void toggleMute(Context c) {
        SyuKeys.command(c, MODULE, C_VOL, new int[]{MUTE_SWITCH});
    }

    /** Moves the volume to `n`, one step at a time. A newer call replaces the target. */
    static void set(Context c, int n) {
        if (!known()) return;
        app = c.getApplicationContext();
        int t = Math.max(0, Math.min(max(), n));
        if (muted && t > 0) SyuKeys.command(app, MODULE, C_VOL, new int[]{UNMUTE});
        boolean idle = target < 0;
        target = t;
        misses = 0;
        firstDir = 0;
        until = SystemClock.elapsedRealtime() + 6000;
        if (idle) pump();
    }

    private static void pump() {
        if (target < 0 || app == null) return;
        int dir = Integer.compare(target, level);
        if (firstDir == 0) firstDir = dir;
        // Stop when there, if it overshoots, after 3 steps without a reply, or after 6 s.
        if (dir == 0 || dir != firstDir || misses >= 3 || SystemClock.elapsedRealtime() > until) {
            target = -1;
            return;
        }
        SyuKeys.command(app, MODULE, C_VOL, new int[]{dir > 0 ? UP : DOWN});
        h.postDelayed(timeout, 300);
    }
}
