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
        if (!map.isEmpty()) bridge.connect(SyuBridge.pairsFor(map.keySet()));
    }

    @Override
    public void onSyuUpdate(int module, int code, int[] ints, String[] strings) {
        if (map == null || target == null) return;
        for (Map.Entry<String, Integer> e : map.entrySet()) {
            if (SyuBridge.matches(e.getKey(), module, code, ints)) {
                if (Knob.debounce(e.getValue())) target.onKnobAction(e.getValue());
                return;
            }
        }
    }

    @Override
    public void onSyuConnected(boolean ok) {
    }
}
