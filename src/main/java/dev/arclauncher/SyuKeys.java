package dev.arclauncher;

import android.content.Context;

import java.util.Map;

/** Turns learned head-unit-service signals into knob actions for whichever screen is in front. */
final class SyuKeys implements SyuBridge.Listener {
    interface Target {
        void onKnobAction(int action);
    }

    private static SyuKeys instance;
    private final SyuBridge bridge;
    private Map<String, Integer> map;
    private Target target;
    private String connectedFor = "";
    /** Shown in knob setup so problems can be diagnosed. */
    static String status = "Not started";
    static String lastSignal = "none yet";

    private SyuKeys(Context c) {
        bridge = new SyuBridge(c, this);
    }

    static void attach(Context c, Target t) {
        if (!SyuBridge.available(c)) return;
        if (instance == null) instance = new SyuKeys(c);
        instance.target = t;
        instance.refresh(c);
    }

    static void detach(Target t) {
        if (instance != null && instance.target == t) instance.target = null;
    }

    /** Reconnects when the learned list changed (e.g. after knob setup). */
    private void refresh(Context c) {
        map = Knob.learnedSyu(c);
        String key = map.keySet().toString();
        if (key.equals(connectedFor)) return;
        bridge.disconnect();
        connectedFor = key;
        status = "Connecting…";
        java.util.List<int[]> pairs = SyuBridge.pairsFor(map.keySet());
        // Also follow the unit's volume and mute for the volume panel.
        pairs.add(new int[]{SyuVolume.MODULE, SyuVolume.U_LEVEL});
        pairs.add(new int[]{SyuVolume.MODULE, SyuVolume.U_MUTE});
        bridge.connect(pairs);
    }

    @Override
    public void onSyuUpdate(int module, int code, int[] ints, String[] strings) {
        if (module == SyuVolume.MODULE) {
            SyuVolume.onUpdate(code, ints);
            return;
        }
        if (map == null) return;
        String time = new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.ROOT).format(new java.util.Date());
        lastSignal = module + "/" + code + " " + java.util.Arrays.toString(ints) + " at " + time;
        for (Map.Entry<String, Integer> e : map.entrySet()) {
            if (SyuBridge.matches(e.getKey(), module, code, ints)) {
                lastSignal += " → " + Knob.NAMES[e.getValue()];
                if (target == null) return;
                target.onKnobAction(e.getValue());
                return;
            }
        }
    }

    @Override
    public void onSyuConnected(boolean ok) {
        status = ok ? "Listening to the knob" : "Couldn't connect to the head unit service";
    }

    /** Sends a command to the head unit (see SyuBridge.cmd). Returns false if this isn't a FYT/SYU unit. */
    static boolean command(Context c, int module, int code, int[] ints) {
        if (!SyuBridge.available(c)) return false;
        if (instance == null) instance = new SyuKeys(c);
        instance.refresh(c);
        instance.bridge.cmd(module, code, ints);
        return true;
    }

    /** Asks the unit for its current volume and mute state (answers arrive through SyuVolume). */
    static void readVolume(Context c) {
        if (!SyuBridge.available(c)) return;
        if (instance == null) instance = new SyuKeys(c);
        instance.refresh(c);
        instance.bridge.get(SyuVolume.MODULE, SyuVolume.U_LEVEL);
        instance.bridge.get(SyuVolume.MODULE, SyuVolume.U_MUTE);
    }

    /** Starts listening even before any screen asks, e.g. right after knob setup changes. */
    static void ensure(Context c) {
        if (!SyuBridge.available(c)) return;
        if (instance == null) instance = new SyuKeys(c);
        instance.refresh(c);
    }
}
