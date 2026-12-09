package dev.arclauncher;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.Map;

/**
 * Shows every key and knob event the head unit delivers, and teaches the launcher which ones mean
 * next / previous / select / edit menu. Useful because CAN decoders differ from unit to unit.
 */
public class KnobSetupActivity extends Activity implements SyuBridge.Listener {
    // The Mazda commander knob only needs three movements: turn clockwise, turn anticlockwise, click.
    private static final int[] STEP_ACTION = {Knob.NEXT, Knob.PREV, Knob.SELECT};
    private static final String[] STEP_PROMPT = {
            "Turn the knob one click clockwise, pause, then once more",
            "Turn the knob one click anticlockwise, pause, then once more",
            "Press the knob down, let go, then press it again",
    };

    private int step = -1; // -1 = not teaching
    private int accent;
    private TextView prompt, mapping, log;
    private TextView teach, skip, invert, wrapBtn;
    private final Deque<String> lines = new ArrayDeque<>();
    private TextView scan;
    private SyuBridge bridge;
    private boolean scanning, quiet;
    private final java.util.Set<String> noisy = new java.util.HashSet<>();
    private final java.util.Map<String, String> lastValue = new java.util.HashMap<>();
    private long lastLearnAt;
    private final java.util.List<Object[]> firsts = new java.util.ArrayList<>(); // first event of each burst
    private TextView hide, undoBtn;
    private int pendingKey = -1;
    private final java.util.Map<String, Long> lastAtByPair = new java.util.HashMap<>();
    private final java.util.Map<String, java.util.ArrayDeque<Long>> burstTimes = new java.util.HashMap<>();
    private final java.util.ArrayDeque<Object[]> history = new java.util.ArrayDeque<>(); // undo stack

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        CrashLog.install(this);
        getWindow().setStatusBarColor(Ui.BG);
        accent = Prefs.accent(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.HORIZONTAL);
        root.setBackgroundColor(Ui.BG);
        int p = Ui.px(this, 40);
        root.setPadding(p, Ui.px(this, 28), p, Ui.px(this, 28));

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.addView(Ui.text(this, "Commander knob setup", 34, Ui.TEXT, true));
        prompt = Ui.text(this, "", 30, accent, true);
        prompt.setPadding(0, Ui.px(this, 24), 0, Ui.px(this, 24));
        left.addView(prompt);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        teach = Ui.button(this, "Start teaching", accent);
        teach.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (step >= 0) stopTeaching("Stopped. Anything already learned is saved.");
                else startTeaching();
            }
        });
        buttons.addView(teach, gap());
        skip = Ui.button(this, "Skip", accent);
        skip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                advance();
            }
        });
        buttons.addView(skip, gap());
        undoBtn = Ui.button(this, "Undo last step", accent);
        undoBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                undo();
            }
        });
        buttons.addView(undoBtn, gap());
        left.addView(buttons);

        LinearLayout buttons2 = new LinearLayout(this);
        buttons2.setOrientation(LinearLayout.HORIZONTAL);
        buttons2.setPadding(0, Ui.px(this, 16), 0, 0);
        invert = Ui.button(this, "", accent);
        invert.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Knob.setInvertScroll(KnobSetupActivity.this, !Knob.invertScroll(KnobSetupActivity.this));
                refresh();
            }
        });
        buttons2.addView(invert, gap());
        wrapBtn = Ui.button(this, "", accent);
        wrapBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Knob.setWrap(KnobSetupActivity.this, !Knob.wrap(KnobSetupActivity.this));
                refresh();
            }
        });
        TextView clear = Ui.button(this, "Reset to Mazda knob defaults", accent);
        clear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Knob.setLearned(KnobSetupActivity.this, new java.util.LinkedHashMap<Integer, Integer>());
                Knob.setInvertScroll(KnobSetupActivity.this, false);
                Knob.setLearnedSyu(KnobSetupActivity.this, new java.util.LinkedHashMap<String, Integer>());
                history.clear();
                refresh();
            }
        });
        buttons2.addView(clear, gap());
        TextView done = Ui.button(this, "Done", accent);
        done.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        buttons2.addView(done, gap());
        left.addView(buttons2);
        LinearLayout buttons3 = new LinearLayout(this);
        buttons3.setOrientation(LinearLayout.HORIZONTAL);
        buttons3.setPadding(0, Ui.px(this, 16), 0, 0);
        buttons3.addView(wrapBtn, gap());
        left.addView(buttons3);

        scan = Ui.button(this, "Scan head unit service", accent);
        scan.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (scanning) stopScan();
                else startScan();
            }
        });
        LinearLayout.LayoutParams sclp = new LinearLayout.LayoutParams(-2, -2);
        sclp.topMargin = Ui.px(this, 16);
        LinearLayout scanRow = new LinearLayout(this);
        scanRow.setOrientation(LinearLayout.HORIZONTAL);
        scanRow.addView(scan, gap());
        hide = Ui.button(this, "Hide signals shown now", accent);
        hide.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                noisy.addAll(lastValue.keySet());
                lastValue.clear();
                lines.clear();
                logLine("HIDDEN " + noisy.size() + " unrelated signals. Use the knob again.");
            }
        });
        hide.setVisibility(View.GONE);
        scanRow.addView(hide, gap());
        left.addView(scanRow, sclp);
        if (!SyuBridge.available(this)) scan.setVisibility(View.GONE);

        TextView mt = Ui.text(this, "Knob signals", 24, Ui.TEXT_DIM, false);
        mt.setPadding(0, Ui.px(this, 28), 0, Ui.px(this, 8));
        left.addView(mt);
        mapping = Ui.text(this, "", 24, Ui.TEXT, false);
        mapping.setLineSpacing(0, 1.25f);
        left.addView(mapping);
        root.addView(left, new LinearLayout.LayoutParams(0, -1, 3f));

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setPadding(Ui.px(this, 30), 0, 0, 0);
        right.addView(Ui.text(this, "Live input (newest first)", 24, Ui.TEXT_DIM, false));
        ScrollView sv = new ScrollView(this);
        sv.setFocusable(false);
        log = Ui.text(this, "Turn or press the knob, or a steering wheel button. If nothing shows up here, the unit isn't passing that control to apps.", 20, Ui.TEXT, false);
        log.setTypeface(Typeface.MONOSPACE);
        log.setLineSpacing(0, 1.2f);
        log.setPadding(Ui.px(this, 18), Ui.px(this, 14), Ui.px(this, 18), Ui.px(this, 14));
        log.setBackground(Ui.pill(Ui.PANEL, Ui.LINE, Ui.px(this, 1), Ui.px(this, 16)));
        sv.addView(log);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, 0, 1f);
        slp.topMargin = Ui.px(this, 10);
        right.addView(sv, slp);
        root.addView(right, new LinearLayout.LayoutParams(0, -1, 2f));

        setContentView(root);
        logLine(unitInfo());
        refresh();
        teach.requestFocus();
    }

    private LinearLayout.LayoutParams gap() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.rightMargin = Ui.px(this, 14);
        return lp;
    }

    private void startTeaching() {
        step = 0;
        firsts.clear();
        pendingKey = -1;
        history.clear();
        refresh();
    }

    private void stopTeaching(String msg) {
        step = -1;
        refresh();
        prompt.setText(msg);
    }

    private void advance() {
        if (step < 0) return;
        step++;
        firsts.clear();
        pendingKey = -1;
        if (step >= STEP_ACTION.length) stopTeaching("All set. Press Done, then try the knob on the home screen.");
        else refresh();
    }

    private void refresh() {
        teach.setText(step >= 0 ? "Stop teaching" : "Start teaching");
        skip.setVisibility(step >= 0 ? View.VISIBLE : View.GONE);
        undoBtn.setVisibility(history.isEmpty() ? View.GONE : View.VISIBLE);
        invert.setText(Knob.invertScroll(this) ? "Knob turning: reversed" : "Knob turning: normal");
        wrapBtn.setText(Knob.wrap(this) ? "At the end: go round to start" : "At the end: stop");
        if (step >= 0) {
            prompt.setText("Step " + (step + 1) + " of " + STEP_ACTION.length + ": " + STEP_PROMPT[step]);
        } else {
            prompt.setText((SyuBridge.available(this) ? "If the knob shows nothing on the right, tap Scan head unit service first. Then tap Start teaching." : "Tap Start teaching and follow the prompts. Each step learns one knob movement."));
        }
        StringBuilder b = new StringBuilder();
        for (Map.Entry<Integer, Integer> e : Knob.learned(this).entrySet()) {
            b.append(KeyEvent.keyCodeToString(e.getKey())).append("  →  ").append(Knob.NAMES[e.getValue()]).append('\n');
        }
        for (Map.Entry<String, Integer> e : Knob.learnedSyu(this).entrySet()) {
            String[] p = e.getKey().split("\\.", 3);
            b.append("Unit signal ").append(p[0]).append('/').append(p.length > 1 ? p[1] : "?").append(" [").append(p.length > 2 ? p[2] : "").append(']')
                    .append("  →  ").append(Knob.NAMES[e.getValue()]).append('\n');
        }
        if (Knob.invertScroll(this)) b.append("Knob scroll events  →  reversed\n");
        if (SyuBridge.available(this)) {
            SyuKeys.ensure(this);
            b.append("\nKnob listener: ").append(SyuKeys.status).append("\nLast knob signal: ").append(SyuKeys.lastSignal).append('\n');
        }
        mapping.setText(b.length() == 0 ? "None yet. Arrow keys, Enter and knob scroll events work by default." : b.toString().trim());
    }

    private void logLine(String s) {
        lines.addFirst(s);
        while (lines.size() > 30) lines.removeLast();
        StringBuilder b = new StringBuilder();
        for (String l : lines) b.append(l).append('\n');
        log.setText(b.toString().trim());
    }

    private static String device(InputDevice d) {
        return d == null ? "?" : d.getName();
    }

    private static String prop(String key) {
        try {
            Class<?> sp = Class.forName("android.os.SystemProperties");
            return (String) sp.getMethod("get", String.class, String.class).invoke(null, key, "");
        } catch (Exception e) {
            return "";
        }
    }

    private String unitInfo() {
        String fyt = prop("ro.fyt.platform");
        if (fyt.isEmpty()) fyt = prop("syu.fyt.platform");
        return "UNIT " + android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL
                + ", Android " + android.os.Build.VERSION.RELEASE
                + "\n    FYT platform: " + (fyt.isEmpty() ? "not reported" : fyt)
                + "\n    com.syu.ms service: " + (SyuBridge.available(this) ? "present" : "not found");
    }

    private void startScan() {
        scanning = true;
        quiet = true;
        noisy.clear();
        lastValue.clear();
        scan.setText("Stop scan");
        hide.setVisibility(View.VISIBLE);
        prompt.setText("Connecting to the head unit service. Don't touch the knob for 6 seconds…");
        bridge = new SyuBridge(this, this);
        bridge.connect(SyuBridge.everything());
    }

    private void stopScan() {
        scanning = false;
        quiet = false;
        if (bridge != null) bridge.disconnect();
        bridge = null;
        scan.setText("Scan head unit service");
        hide.setVisibility(View.GONE);
        refresh();
    }

    @Override
    public void onSyuConnected(boolean ok) {
        if (!scanning) return;
        if (!ok) {
            logLine("SERVICE could not connect to com.syu.ms");
            stopScan();
            prompt.setText("The head unit service refused the connection.");
            return;
        }
        logLine("SERVICE connected, ignoring background chatter for 6 s");
        prompt.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!scanning) return;
                quiet = false;
                logLine("SERVICE ready (" + noisy.size() + " background signals ignored). Use the knob now.");
                prompt.setText("Now turn and press the knob. Anything it sends appears on the right. If unrelated lines keep appearing, tap Hide signals shown now while not touching the knob. Then tap Start teaching.");
            }
        }, 6000);
    }

    @Override
    public void onSyuUpdate(int module, int code, int[] ints, String[] strings) {
        if (module != SyuBridge.KNOB_MODULE) return; // only module 0 carries the knob
        String pair = module + "/" + code;
        if (quiet) {
            noisy.add(pair);
            return;
        }
        if (noisy.contains(pair)) return;
        String vals = java.util.Arrays.toString(ints) + (strings != null && strings.length > 0 ? " " + java.util.Arrays.toString(strings) : "");
        logLine("UNIT module " + module + " code " + code + " → " + vals);
        lastValue.put(pair, vals);
        long now = android.os.SystemClock.uptimeMillis();
        // Bursts are tracked per signal, so one chatty signal can't hide the knob's own.
        Long prev = lastAtByPair.put(pair, now);
        boolean newBurst = prev == null || now - prev > 300;
        if (!newBurst) return;

        // A signal that starts new bursts 4+ times within 2 s isn't a person turning a knob slowly:
        // hide it automatically.
        java.util.ArrayDeque<Long> times = burstTimes.get(pair);
        if (times == null) burstTimes.put(pair, times = new java.util.ArrayDeque<Long>());
        times.addLast(now);
        while (!times.isEmpty() && now - times.peekFirst() > 2000) times.removeFirst();
        if (times.size() >= 4 && !knownPairs().contains(pair)) {
            noisy.add(pair);
            dropCandidates(module, code);
            logLine("HIDDEN module " + module + " code " + code + " (keeps firing on its own)");
            return;
        }

        if (step < 0 || now - lastLearnAt < 400) return;
        // Only the first signal of each burst counts, so release events and trailing signals are never
        // learned, and values that change between repeats are ignored.
        // Once the knob's channel is known, signals on other channels need a third repeat.
        boolean onKnobChannel = knownPairs().isEmpty() || knownPairs().contains(pair);
        int needed = onKnobChannel ? 2 : 3;
        String pat = null;
        int matchesSeen = 1;
        for (Object[] f : firsts) {
            String p2 = SyuBridge.pattern((Integer) f[0], (Integer) f[1], (int[]) f[2], module, code, ints);
            if (p2 != null) { pat = p2; matchesSeen++; }
        }
        if (pat != null && matchesSeen >= needed) {
            Map<String, Integer> m = Knob.learnedSyu(this);
            Integer existing = m.get(pat);
            if (existing != null && existing != STEP_ACTION[step]) {
                // Already used for another movement (e.g. a leftover turn). Ignore it and keep waiting.
                logLine("IGNORED already learned as " + Knob.NAMES[existing]);
                dropCandidates(module, code);
                return;
            }
            history.addLast(new Object[]{"syu", pat, existing, step});
            m.put(pat, STEP_ACTION[step]);
            Knob.setLearnedSyu(this, m);
            logLine("LEARNED " + Knob.NAMES[STEP_ACTION[step]] + " = " + pat);
            lastLearnAt = now;
            advance();
            return;
        }
        firsts.add(new Object[]{module, code, ints});
        if (firsts.size() > 12) firsts.remove(0);
        if (pat != null) {
            prompt.setText("Step " + (step + 1) + ": got it " + matchesSeen + " times. Once more to confirm.");
        } else {
            prompt.setText("Step " + (step + 1) + ": got it once. Now do the same movement again.");
        }
    }

    private void dropCandidates(int module, int code) {
        java.util.Iterator<Object[]> it = firsts.iterator();
        while (it.hasNext()) {
            Object[] f = it.next();
            if ((Integer) f[0] == module && (Integer) f[1] == code) it.remove();
        }
    }

    /** Channels ("module/code") the knob has already been learned on. */
    private java.util.Set<String> knownPairs() {
        java.util.Set<String> out = new java.util.HashSet<>();
        for (String k : Knob.learnedSyu(this).keySet()) {
            String[] p = k.split("\\.", 3);
            if (p.length >= 2) out.add(p[0] + "/" + p[1]);
        }
        return out;
    }

    private void undo() {
        if (history.isEmpty()) return;
        Object[] h = history.removeLast();
        if ("syu".equals(h[0])) {
            Map<String, Integer> m = Knob.learnedSyu(this);
            if (h[2] == null) m.remove((String) h[1]); else m.put((String) h[1], (Integer) h[2]);
            Knob.setLearnedSyu(this, m);
        } else {
            Map<Integer, Integer> m = Knob.learned(this);
            if (h[2] == null) m.remove((Integer) h[1]); else m.put((Integer) h[1], (Integer) h[2]);
            Knob.setLearned(this, m);
        }
        step = (Integer) h[3];
        firsts.clear();
        pendingKey = -1;
        logLine("UNDONE, back to step " + (step + 1));
        refresh();
    }

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (step < 0 && !scanning) refresh();
            mapping.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onResume() {
        super.onResume();
        mapping.postDelayed(tick, 1000);
    }

    @Override
    protected void onPause() {
        mapping.removeCallbacks(tick);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (bridge != null) bridge.disconnect();
        super.onDestroy();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) {
            logLine(String.format(Locale.ROOT, "KEY %s (%d) scan %d\n    from %s",
                    KeyEvent.keyCodeToString(e.getKeyCode()), e.getKeyCode(), e.getScanCode(), device(e.getDevice())));
        }
        if (step >= 0) {
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0
                    && android.os.SystemClock.uptimeMillis() - lastLearnAt > 400) {
                if (pendingKey != e.getKeyCode()) {
                    pendingKey = e.getKeyCode();
                    prompt.setText("Step " + (step + 1) + ": got it once. Now do the same movement again.");
                    return true;
                }
                pendingKey = -1;
                lastLearnAt = android.os.SystemClock.uptimeMillis();
                Map<Integer, Integer> m = Knob.learned(this);
                history.addLast(new Object[]{"key", e.getKeyCode(), m.get(e.getKeyCode()), step});
                m.put(e.getKeyCode(), STEP_ACTION[step]);
                Knob.setLearned(this, m);
                advance();
            }
            return true; // swallow everything while teaching, including Back
        }
        KeyEvent t = Knob.translate(this, e, KeyEvent.KEYCODE_TAB, KeyEvent.KEYCODE_TAB, true);
        return super.dispatchKeyEvent(t != null ? t : e);
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent e) {
        float v = Knob.rawScroll(e);
        if (v != 0) {
            logLine(String.format(Locale.ROOT, "SCROLL %+.1f source 0x%x\n    from %s", v, e.getSource(), device(e.getDevice())));
            if (step == 0 || step == 1) {
                // Calibrate which way counts as clockwise.
                boolean positiveIsClockwise = (step == 0) == (v > 0);
                Knob.setInvertScroll(this, !positiveIsClockwise);
                advance();
                if (step == 1) advance(); // one direction is enough for scroll-style knobs
                return true;
            }
        } else if (e.getAction() == MotionEvent.ACTION_MOVE && e.isFromSource(InputDevice.SOURCE_JOYSTICK)) {
            logLine(String.format(Locale.ROOT, "JOYSTICK x %.1f y %.1f hat %.1f/%.1f\n    from %s",
                    e.getAxisValue(MotionEvent.AXIS_X), e.getAxisValue(MotionEvent.AXIS_Y),
                    e.getAxisValue(MotionEvent.AXIS_HAT_X), e.getAxisValue(MotionEvent.AXIS_HAT_Y), device(e.getDevice())));
        }
        return super.dispatchGenericMotionEvent(e);
    }
}
