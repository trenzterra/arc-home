package dev.arclauncher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * The home screen: clock and date at the top, one large row of round shortcut tiles in the middle.
 * Touch a tile to open it, hold it to edit. Arrow keys, a rotary knob or steering wheel keys move
 * the highlight; Enter/centre opens it and a long press opens the edit menu.
 */
public class HomeActivity extends Activity implements SyuKeys.Target {
    private FrameLayout root;
    private Backdrop backdrop;
    private HorizontalScrollView scroller;
    private LinearLayout row;
    private ArcLayout arcView;
    private boolean arcMode;
    /** Left-to-right screen position of each tile (by shortcut order), and the reverse. */
    private int[] slotOf = new int[0], atSlot = new int[0];
    private final List<TileView> tiles = new ArrayList<>();
    private int selected = 0;
    private String builtSignature = "";
    private int accent;
    private AlertDialog menu;
    private boolean enterLongPressed;

    private final BroadcastReceiver packagesChanged = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            Apps.invalidate();
            rebuild(false);
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        CrashLog.install(this);
        Window w = getWindow();
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Ui.BG);
        accent = Prefs.accent(this);

        root = new FrameLayout(this);
        backdrop = new Backdrop(accent);
        root.setBackground(backdrop);
        root.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                openEditor();
                return true;
            }
        });

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));

        col.addView(buildTopBar(), new LinearLayout.LayoutParams(-1, Ui.px(this, 110)));

        scroller = new HorizontalScrollView(this);
        scroller.setHorizontalScrollBarEnabled(false);
        scroller.setFillViewport(true);
        scroller.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroller.setFocusable(false);
        scroller.setClipChildren(false);
        row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        row.setClipChildren(false);
        int pad = Ui.px(this, 16);
        row.setPadding(pad, 0, pad, 0);
        scroller.addView(row, new FrameLayout.LayoutParams(-2, -1));
        LinearLayout.LayoutParams mid = new LinearLayout.LayoutParams(-1, 0, 1f);
        col.addView(scroller, mid);
        col.setClipChildren(false);
        arcView = new ArcLayout(this);
        arcView.setPadding(pad, 0, pad, 0);
        arcView.setVisibility(View.GONE);
        col.addView(arcView, 2, new LinearLayout.LayoutParams(-1, 0, 1f));

        col.addView(buildBottomBar(), new LinearLayout.LayoutParams(-1, Ui.px(this, 90)));

        setContentView(root);

        // Keep the background's horizon line running through the middle of the tiles.
        row.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener() {
            @Override
            public void onGlobalLayout() {
                if (tiles.isEmpty() || arcMode) return;
                int[] a = new int[2], b = new int[2];
                tiles.get(0).getLocationInWindow(a);
                root.getLocationInWindow(b);
                backdrop.setHorizon(a[1] - b[1] + Ui.px(HomeActivity.this, 140));
            }
        });

        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_PACKAGE_ADDED);
        f.addAction(Intent.ACTION_PACKAGE_REMOVED);
        f.addAction(Intent.ACTION_PACKAGE_CHANGED);
        f.addAction(Intent.ACTION_PACKAGE_REPLACED);
        f.addDataScheme("package");
        registerReceiver(packagesChanged, f);
    }

    private View buildTopBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        int p = Ui.px(this, 48);
        bar.setPadding(p, Ui.px(this, 18), p, 0);

        TextClock date = new TextClock(this);
        date.setFormat12Hour("EEEE, d MMMM");
        date.setFormat24Hour("EEEE, d MMMM");
        style(date, 28, Ui.TEXT_DIM, false);
        bar.addView(date, new LinearLayout.LayoutParams(0, -2, 1f));

        // Kept at the top: some head units draw their own dock over the bottom edge of the screen.
        TextView edit = Ui.button(this, "Customise", accent);
        edit.setFocusable(false); // keys drive the tile row; this button is for touch
        edit.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openEditor();
            }
        });
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(-2, -2);
        elp.rightMargin = Ui.px(this, 36);
        bar.addView(edit, elp);

        TextClock time = new TextClock(this);
        time.setFormat12Hour("h:mm");
        time.setFormat24Hour("HH:mm");
        style(time, 56, Ui.TEXT, false);
        bar.addView(time, new LinearLayout.LayoutParams(-2, -2));

        TextClock ampm = new TextClock(this);
        ampm.setFormat12Hour(" a");
        ampm.setFormat24Hour("");
        style(ampm, 24, Ui.TEXT_DIM, false);
        bar.addView(ampm, new LinearLayout.LayoutParams(-2, -2));
        return bar;
    }

    private View buildBottomBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        int p = Ui.px(this, 48);
        bar.setPadding(p, 0, p, Ui.px(this, 18));

        return bar;
    }

    private void style(TextView t, float size, int color, boolean bold) {
        TextView ref = Ui.text(this, "", size, color, bold);
        t.setTextColor(color);
        t.setTextSize(0, ref.getTextSize());
        t.setTypeface(ref.getTypeface());
        t.setIncludeFontPadding(false);
    }

    @Override
    protected void onResume() {
        super.onResume();
        int a = Prefs.accent(this);
        if (a != accent) {
            accent = a;
            backdrop.setAccent(a);
            builtSignature = ""; // force tiles to pick up the new colour
        }
        rebuild(false);
        SyuKeys.attach(this, this);
        CrashLog.showIfAny(this);
        SwipeActions.position = 0;
        GestureBarService.sync(this);
    }

    @Override
    protected void onPause() {
        SyuKeys.detach(this);
        super.onPause();
    }

    @Override
    public void onKnobAction(int action) {
        if (menu != null && menu.isShowing()) {
            menuKey(action);
            return;
        }
        switch (action) {
            case Knob.NEXT: move(1); break; // clockwise moves right
            case Knob.PREV: move(-1); break;
            case Knob.FIRST: select(0, true); break;
            case Knob.SELECT: if (!tiles.isEmpty()) open(tiles.get(selected)); break;
            case Knob.MENU: if (tiles.isEmpty()) openEditor(); else showTileMenu(selected); break;
            default: break;
        }
    }

    /** Knob signals from the unit service while the tile menu is open. */
    private void menuKey(int action) {
        Knob.toDialog(menu, null, action);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        // Home pressed while already home: close menus and go back to the first tile.
        if (menu != null && menu.isShowing()) menu.dismiss();
        select(0, true);
    }

    @Override
    protected void onDestroy() {
        unregisterReceiver(packagesChanged);
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        // The home screen has nowhere to go back to.
    }

    /** Rebuilds the tile row if the saved shortcut list changed. */
    private void rebuild(boolean force) {
        List<AppEntry> entries = Apps.homeEntries(this);
        StringBuilder sig = new StringBuilder();
        for (AppEntry e : entries) sig.append(e.key()).append('|').append(Prefs.label(this, e)).append(';');
        boolean arc = Prefs.arc(this);
        sig.append(arc ? "arc" : "row");
        if (!force && sig.toString().equals(builtSignature)) return;
        builtSignature = sig.toString();
        arcMode = arc;
        scroller.setVisibility(arc ? View.GONE : View.VISIBLE);
        arcView.setVisibility(arc ? View.VISIBLE : View.GONE);
        backdrop.setLine(!arc);

        row.removeAllViews();
        arcView.removeAllViews();
        tiles.clear();
        for (AppEntry e : entries) {
            addTile(new TileView(this, e, Prefs.label(this, e), e.icon(getPackageManager()), accent));
        }
        addTile(new TileView(this, null, "All apps", new GridIcon(), accent));
        placeTiles();
        if (selected >= tiles.size()) selected = tiles.size() - 1;
        for (int i = 0; i < tiles.size(); i++) tiles.get(i).setSelectedTile(i == selected, false);
        row.post(new Runnable() {
            @Override
            public void run() {
                scrollToSelected(false);
            }
        });
    }

    private void addTile(final TileView t) {
        final int index = tiles.size();
        tiles.add(t);
        t.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                select(index, true);
                open(t);
            }
        });
        t.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                select(index, true);
                showTileMenu(index);
                return true;
            }
        });
    }

    /**
     * Puts the tiles on screen. Row: shortcut 1 on the right, nearest the driver, running right to left
     * with All apps at the left end. Arc: shortcut 1 in the centre, the rest alternating right then
     * left outwards (see Prefs.arcPosition), All apps at the far left end.
     */
    private void placeTiles() {
        int n = tiles.size();
        slotOf = new int[n];
        atSlot = new int[n];
        for (int i = 0; i < n; i++) {
            int slot;
            if (!arcMode) slot = n - 1 - i;
            else if (i == n - 1) slot = 0; // All apps
            else {
                int c = n / 2;
                slot = i % 2 == 1 ? c + (i + 1) / 2 : c - i / 2;
            }
            slotOf[i] = slot;
            atSlot[slot] = i;
        }
        if (arcMode) arcView.setCentre(n > 1 ? slotOf[0] : 0);
        int m = Ui.px(this, 4);
        for (int s = 0; s < n; s++) {
            TileView t = tiles.get(atSlot[s]);
            if (arcMode) {
                arcView.addView(t);
            } else {
                t.setScale(1f);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
                lp.setMargins(m, 0, m, 0);
                row.addView(t, lp);
            }
        }
    }

    /** Knob step: +1 moves the highlight one place right on screen (clockwise), -1 left. */
    private void move(int dir) {
        if (tiles.isEmpty() || slotOf.length != tiles.size()) return;
        int slot = Knob.step(this, slotOf[selected], dir, tiles.size());
        select(atSlot[slot], true);
    }

    private void select(int index, boolean animate) {
        if (tiles.isEmpty()) return;
        index = Math.max(0, Math.min(tiles.size() - 1, index));
        if (index != selected && selected < tiles.size()) tiles.get(selected).setSelectedTile(false, animate);
        selected = index;
        tiles.get(index).setSelectedTile(true, animate);
        scrollToSelected(animate);
    }

    private void scrollToSelected(boolean smooth) {
        if (tiles.isEmpty() || selected >= tiles.size() || arcMode) return;
        View t = tiles.get(selected);
        int target = t.getLeft() + t.getWidth() / 2 - scroller.getWidth() / 2;
        if (smooth) scroller.smoothScrollTo(target, 0);
        else scroller.scrollTo(target, 0);
    }

    private void open(TileView t) {
        if (t.entry == null) {
            startActivity(new Intent(this, AllAppsActivity.class));
        } else {
            Apps.launch(this, t.entry.component);
        }
    }

    private void openEditor() {
        Toast.makeText(this, "Opening Customise…", Toast.LENGTH_SHORT).show();
        try {
            startActivity(new Intent(this, EditActivity.class));
        } catch (RuntimeException e) {
            Toast.makeText(this, "Couldn't open Customise: " + e, Toast.LENGTH_LONG).show();
        }
    }

    private void showTileMenu(final int index) {
        final TileView t = tiles.get(index);
        final int appCount = tiles.size() - 1; // last tile is "All apps"
        final List<String> labels = new ArrayList<>();
        final List<Runnable> actions = new ArrayList<>();
        if (t.entry != null) {
            final String key = t.entry.key();
            labels.add("Open");
            actions.add(new Runnable() { public void run() { open(t); } });
            // The row runs right to left, so moving left means later in the list.
            if (index < appCount - 1) {
                labels.add(arcMode ? "Move further out" : "Move left");
                actions.add(new Runnable() { public void run() { move(key, +1); } });
            }
            if (index > 0) {
                labels.add(arcMode ? "Move towards centre" : "Move right");
                actions.add(new Runnable() { public void run() { move(key, -1); } });
            }
            labels.add("Rename");
            actions.add(new Runnable() { public void run() { rename(t.entry); } });
            labels.add("Remove from home");
            actions.add(new Runnable() { public void run() { remove(key); } });
            labels.add("App info");
            actions.add(new Runnable() { public void run() { Apps.openAppInfo(HomeActivity.this, t.entry.component); } });
        } else {
            labels.add("Open all apps");
            actions.add(new Runnable() { public void run() { open(t); } });
        }
        labels.add("Customise home screen…");
        actions.add(new Runnable() { public void run() { openEditor(); } });

        menu = new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(t.label())
                .setItems(labels.toArray(new String[0]), new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int which) {
                        actions.get(which).run();
                    }
                })
                .create();
        Knob.attach(menu);
        menu.show();
    }

    private List<String> currentKeys() {
        List<String> keys = new ArrayList<>();
        for (TileView t : tiles) if (t.entry != null) keys.add(t.entry.key());
        return keys;
    }

    private void move(String key, int delta) {
        List<String> keys = currentKeys();
        int i = keys.indexOf(key);
        int j = i + delta;
        if (i < 0 || j < 0 || j >= keys.size()) return;
        keys.set(i, keys.get(j));
        keys.set(j, key);
        Prefs.setShortcuts(this, keys);
        selected = j;
        rebuild(true);
    }

    private void rename(final AppEntry e) {
        Rename.show(this, e, new Runnable() {
            @Override
            public void run() {
                rebuild(true);
            }
        });
    }

    private void remove(String key) {
        List<String> keys = currentKeys();
        keys.remove(key);
        Prefs.setShortcuts(this, keys);
        rebuild(true);
    }

    // ---- Keys, knob and steering wheel input ----

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (menu != null && menu.isShowing()) return super.dispatchKeyEvent(e);
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        switch (Knob.action(this, e)) {
            case Knob.PREV:
                if (down) move(-1);
                return true;
            case Knob.NEXT:
                if (down) move(1);
                return true;
            case Knob.FIRST:
                if (down) select(0, true);
                return true;
            case Knob.MENU:
                if (!down) {
                    if (tiles.isEmpty()) openEditor();
                    else showTileMenu(selected);
                }
                return true;
            case Knob.SELECT:
                if (tiles.isEmpty()) return true;
                if (down) {
                    if (e.getRepeatCount() == 0) enterLongPressed = false;
                    else if (!enterLongPressed && e.getEventTime() - e.getDownTime() > 600) {
                        enterLongPressed = true;
                        showTileMenu(selected);
                    }
                } else if (!enterLongPressed && !e.isCanceled()) {
                    open(tiles.get(selected));
                }
                return true;
            default:
                return super.dispatchKeyEvent(e);
        }
    }

    /** Rotary encoders usually arrive as scroll events rather than key presses. */
    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent e) {
        int a = Knob.scrollAction(this, e);
        if (a != Knob.NONE && (menu == null || !menu.isShowing())) {
            move(a == Knob.NEXT ? 1 : -1);
            return true;
        }
        return super.dispatchGenericMotionEvent(e);
    }
}
