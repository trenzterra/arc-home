package dev.arclauncher;

import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Maps knob / steering wheel input to launcher actions. Head unit CAN decoders send all sorts of key
 * codes for the commander knob, so the user can teach the launcher which key does what
 * (see KnobSetupActivity). Learned keys win over the built-in defaults.
 */
final class Knob {
    static final int NONE = 0, NEXT = 1, PREV = 2, SELECT = 3, MENU = 4, FIRST = 5;
    static final String[] NAMES = {"None", "Next", "Previous", "Select", "Edit menu", "First tile"};

    private static final String FILE = "knob";
    private static final String KEY_MAP = "map";
    private static final String KEY_INVERT = "invert_scroll";
    private static final String KEY_WRAP = "wrap_around";
    private static final String KEY_SYU = "syu_map";

    private Knob() {}

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    static Map<Integer, Integer> learned(Context c) {
        Map<Integer, Integer> m = new LinkedHashMap<>();
        String raw = sp(c).getString(KEY_MAP, "");
        for (String part : raw.split(";")) {
            String[] kv = part.split("=");
            if (kv.length != 2) continue;
            try {
                m.put(Integer.parseInt(kv[0]), Integer.parseInt(kv[1]));
            } catch (NumberFormatException ignored) {
            }
        }
        return m;
    }

    static void setLearned(Context c, Map<Integer, Integer> m) {
        StringBuilder b = new StringBuilder();
        for (Map.Entry<Integer, Integer> e : m.entrySet()) {
            if (b.length() > 0) b.append(';');
            b.append(e.getKey()).append('=').append(e.getValue());
        }
        sp(c).edit().putString(KEY_MAP, b.toString()).apply();
    }

    /** Signals learned from the head unit's own service: "module.code.value" -> action. */
    static Map<String, Integer> learnedSyu(Context c) {
        Map<String, Integer> m = new LinkedHashMap<>();
        for (String part : sp(c).getString(KEY_SYU, "").split(";")) {
            String[] kv = part.split("=");
            if (kv.length != 2) continue;
            if (!kv[0].startsWith(SyuBridge.KNOB_MODULE + ".")) continue; // drop signals learned from other modules
            if (kv[1].equals(String.valueOf(MENU))) continue; // the knob no longer has a menu action
            try {
                m.put(kv[0], Integer.parseInt(kv[1]));
            } catch (NumberFormatException ignored) {
            }
        }
        return m.isEmpty() ? defaultSyu() : m;
    }

    /**
     * The Mazda CX-5 commander knob on a FYT/UIS unit reports on module 0, code 60:
     * 6 = turn clockwise, 5 = turn anticlockwise, 0 = click. Used until the user teaches something else.
     */
    static Map<String, Integer> defaultSyu() {
        Map<String, Integer> m = new LinkedHashMap<>();
        m.put("0.60.6", NEXT);
        m.put("0.60.5", PREV);
        m.put("0.60.0", SELECT);
        return m;
    }

    static void setLearnedSyu(Context c, Map<String, Integer> m) {
        StringBuilder b = new StringBuilder();
        for (Map.Entry<String, Integer> e : m.entrySet()) {
            if (b.length() > 0) b.append(';');
            b.append(e.getKey()).append('=').append(e.getValue());
        }
        sp(c).edit().putString(KEY_SYU, b.toString()).apply();
    }

    private static int lastAction = NONE;
    private static long lastActionAt;

    /**
     * Some units report one knob click twice at practically the same moment. Returns false for a repeat
     * of the same action within 20 ms, which is far shorter than the gap between real clicks even when
     * the knob is spun fast (90 ms used to swallow quick turns).
     */
    static boolean debounce(int action) {
        long now = android.os.SystemClock.uptimeMillis();
        boolean repeat = action == lastAction && now - lastActionAt < 20;
        lastAction = action;
        lastActionAt = now;
        return !repeat;
    }

    static boolean invertScroll(Context c) {
        return sp(c).getBoolean(KEY_INVERT, false);
    }

    static void setInvertScroll(Context c, boolean on) {
        sp(c).edit().putBoolean(KEY_INVERT, on).apply();
    }

    /** Turning past the last item jumps to the first (and the other way round). */
    static boolean wrap(Context c) {
        return sp(c).getBoolean(KEY_WRAP, false);
    }

    static void setWrap(Context c, boolean on) {
        sp(c).edit().putBoolean(KEY_WRAP, on).apply();
    }

    /** Next index for a knob step: wraps round if that option is on, otherwise stops at the ends. */
    static int step(Context c, int index, int delta, int count) {
        if (count <= 0) return 0;
        int n = index + delta;
        if (wrap(c)) return ((n % count) + count) % count;
        return Math.max(0, Math.min(count - 1, n));
    }

    /** Action the user taught for this key, or NONE. */
    static int learnedAction(Context c, int keyCode) {
        Integer a = learned(c).get(keyCode);
        return a == null ? NONE : a;
    }

    /** Learned mapping first, then sensible defaults for arrow keys, Enter and friends. */
    static int action(Context c, KeyEvent e) {
        int learned = learnedAction(c, e.getKeyCode());
        if (learned != NONE) return learned;
        switch (e.getKeyCode()) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_NAVIGATE_PREVIOUS:
            case KeyEvent.KEYCODE_SYSTEM_NAVIGATION_LEFT:
            case KeyEvent.KEYCODE_SYSTEM_NAVIGATION_UP:
                return PREV;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_NAVIGATE_NEXT:
            case KeyEvent.KEYCODE_SYSTEM_NAVIGATION_RIGHT:
            case KeyEvent.KEYCODE_SYSTEM_NAVIGATION_DOWN:
                return NEXT;
            case KeyEvent.KEYCODE_TAB:
                return e.isShiftPressed() ? PREV : NEXT;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
            case KeyEvent.KEYCODE_BUTTON_A:
            case KeyEvent.KEYCODE_NAVIGATE_IN:
                return SELECT;
            case KeyEvent.KEYCODE_MENU:
                return MENU;
            case KeyEvent.KEYCODE_MOVE_HOME:
                return FIRST;
            default:
                return NONE;
        }
    }

    /** Raw rotation from a scroll/rotary event: positive, negative or 0. */
    static float rawScroll(MotionEvent e) {
        if (e.getAction() != MotionEvent.ACTION_SCROLL) return 0;
        float v = e.getAxisValue(MotionEvent.AXIS_SCROLL);
        if (v == 0) v = -e.getAxisValue(MotionEvent.AXIS_VSCROLL);
        if (v == 0) v = e.getAxisValue(MotionEvent.AXIS_HSCROLL);
        return v;
    }

    /** NEXT, PREV or NONE for a knob turn that arrives as a scroll event. */
    static int scrollAction(Context c, MotionEvent e) {
        if (!(e.isFromSource(InputDevice.SOURCE_ROTARY_ENCODER) || e.isFromSource(InputDevice.SOURCE_CLASS_POINTER))) {
            return NONE;
        }
        float v = rawScroll(e);
        if (v == 0) return NONE;
        boolean next = v > 0;
        if (invertScroll(c)) next = !next;
        return next ? NEXT : PREV;
    }

    /**
     * Rewrites a learned key into a standard key (e.g. Next -> nextCode) so ordinary Android focus
     * navigation works on screens other than home. Returns null when the key isn't learned.
     */
    static KeyEvent translate(Context c, KeyEvent e, int nextCode, int prevCode, boolean prevShift) {
        int a = learnedAction(c, e.getKeyCode());
        int code;
        int meta = 0;
        if (a == NEXT) code = nextCode;
        else if (a == PREV) { code = prevCode; if (prevShift) meta = KeyEvent.META_SHIFT_ON | KeyEvent.META_SHIFT_LEFT_ON; }
        else if (a == SELECT) code = KeyEvent.KEYCODE_DPAD_CENTER;
        else return null;
        if (code == e.getKeyCode() && meta == 0) return null;
        return new KeyEvent(e.getDownTime(), e.getEventTime(), e.getAction(), code, e.getRepeatCount(), meta,
                e.getDeviceId(), 0, e.getFlags(), e.getSource());
    }

    /** Lets learned knob keys move up/down through a dialog's list and select an item. */
    static void attach(final Dialog d) {
        d.setOnKeyListener(new DialogInterface.OnKeyListener() {
            @Override
            public boolean onKey(DialogInterface di, int keyCode, KeyEvent e) {
                KeyEvent t = translate(d.getContext(), e, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_UP, false);
                if (t == null || d.getWindow() == null) return false;
                return d.getWindow().superDispatchKeyEvent(t);
            }
        });
    }

    /**
     * Moves focus on an ordinary screen. Signals from the head unit service aren't real key presses,
     * so Android stays in touch mode, where buttons can't hold focus. requestFocusFromTouch() leaves
     * touch mode so the highlight shows and the knob can move it.
     */
    static void moveFocus(android.app.Activity a, int action) {
        android.view.View f = a.getCurrentFocus();
        if (action == NEXT || action == PREV) {
            android.view.View n;
            if (f == null || f.isInTouchMode()) {
                n = f != null ? f : firstFocusable(a.getWindow().getDecorView());
            } else {
                n = f.focusSearch(action == NEXT ? android.view.View.FOCUS_FORWARD : android.view.View.FOCUS_BACKWARD);
                if ((n == null || n == f) && wrap(a)) {
                    java.util.ArrayList<android.view.View> all = new java.util.ArrayList<>();
                    a.getWindow().getDecorView().addFocusables(all, android.view.View.FOCUS_FORWARD, android.view.View.FOCUSABLES_ALL);
                    if (!all.isEmpty()) n = all.get(action == NEXT ? 0 : all.size() - 1);
                }
            }
            if (n != null) n.requestFocusFromTouch();
        } else if (action == SELECT && f != null && !f.isInTouchMode()) {
            f.performClick();
        }
    }

    private static android.view.View firstFocusable(android.view.View v) {
        java.util.ArrayList<android.view.View> out = new java.util.ArrayList<>();
        v.addFocusables(out, android.view.View.FOCUS_FORWARD, android.view.View.FOCUSABLES_ALL);
        return out.isEmpty() ? null : out.get(0);
    }

    /** Drives a dialog's list (and its buttons) with knob actions from the head unit service. */
    static void toDialog(Dialog d, android.widget.ListView lv, int action) {
        if (lv == null && d instanceof android.app.AlertDialog) lv = ((android.app.AlertDialog) d).getListView();
        if (action == MENU) { d.dismiss(); return; }
        if (lv == null || lv.getCount() == 0) return;
        if (lv.isInTouchMode()) lv.requestFocusFromTouch();
        int pos = lv.getSelectedItemPosition();
        if (action == NEXT || action == PREV) {
            pos = pos < 0 ? 0 : step(d.getContext(), pos, action == NEXT ? 1 : -1, lv.getCount());
            lv.setSelection(pos);
        } else if (action == SELECT) {
            if (pos < 0) pos = 0;
            lv.performItemClick(lv.getChildAt(pos - lv.getFirstVisiblePosition()), pos, lv.getItemIdAtPosition(pos));
        }
    }
}
