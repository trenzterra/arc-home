package dev.arclauncher;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Open-apps switcher in the home screen's style: recently used apps in a row, newest on the right
 * and selected. Tap one, or turn and click the knob, to switch to it.
 */
public class OpenAppsActivity extends Activity implements SyuKeys.Target {
    private final List<TileView> tiles = new ArrayList<>();
    private final List<AppEntry> apps = new ArrayList<>();
    private int selected;
    private LinearLayout row;
    private HorizontalScrollView scroller;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        CrashLog.install(this);
        getWindow().setStatusBarColor(Ui.BG);
        int accent = Prefs.accent(this);

        FrameLayout root = new FrameLayout(this);
        root.setBackground(new Backdrop(accent));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        int p = Ui.px(this, 48);
        top.setPadding(p, Ui.px(this, 24), p, 0);
        top.addView(Ui.text(this, "Open apps", 34, Ui.TEXT, true), new LinearLayout.LayoutParams(0, -2, 1f));
        TextView close = Ui.button(this, "Close", accent);
        close.setFocusable(false);
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        top.addView(close);
        col.addView(top);

        scroller = new HorizontalScrollView(this);
        scroller.setHorizontalScrollBarEnabled(false);
        scroller.setFillViewport(true);
        scroller.setClipChildren(false);
        row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER);
        row.setClipChildren(false);
        scroller.addView(row, new FrameLayout.LayoutParams(-2, -1));
        col.addView(scroller, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        build();
        SyuKeys.attach(this, this);
    }

    @Override
    protected void onPause() {
        SyuKeys.detach(this);
        super.onPause();
        finish(); // the switcher is a one-shot screen
    }

    private void build() {
        row.removeAllViews();
        tiles.clear();
        apps.clear();
        java.util.Map<String, AppEntry> byPkg = Recents.byPackage(this);
        for (String p : Recents.packages(this)) {
            AppEntry e = byPkg.get(p);
            if (e != null) apps.add(e); // Arc Home itself isn't in byPkg, so it's skipped
        }
        if (apps.size() > 10) apps.subList(10, apps.size()).clear();
        if (apps.isEmpty()) {
            TextView t = Ui.text(this, "No open apps yet", 28, Ui.TEXT_DIM, false);
            row.addView(t);
            return;
        }
        int accent = Prefs.accent(this);
        for (int i = 0; i < apps.size(); i++) {
            final AppEntry e = apps.get(i);
            final int index = i;
            TileView t = new TileView(this, e, Prefs.label(this, e), e.icon(getPackageManager()), accent);
            t.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Recents.switchTo(OpenAppsActivity.this, e);
                }
            });
            tiles.add(t);
            int m = Ui.px(this, 4);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.setMargins(m, 0, m, 0);
            row.addView(t, 0, lp); // newest on the right, like the home screen
        }
        // Opened from an app: the rightmost tile is that app, so pre-select the one before it
        // (one click to swap back and forth). Opened from home: pre-select the newest.
        boolean fromHome = getIntent().getBooleanExtra("from_home", true);
        selected = !fromHome && tiles.size() > 1 ? 1 : 0;
        for (int i = 0; i < tiles.size(); i++) tiles.get(i).setSelectedTile(i == selected, false);
        row.post(new Runnable() {
            @Override
            public void run() {
                scrollTo(false);
            }
        });
    }

    private void select(int i) {
        if (tiles.isEmpty()) return;
        i = Math.max(0, Math.min(tiles.size() - 1, i));
        tiles.get(selected).setSelectedTile(false, true);
        selected = i;
        tiles.get(i).setSelectedTile(true, true);
        scrollTo(true);
    }

    private void scrollTo(boolean smooth) {
        if (tiles.isEmpty()) return;
        View t = tiles.get(selected);
        int x = t.getLeft() + t.getWidth() / 2 - scroller.getWidth() / 2;
        if (smooth) scroller.smoothScrollTo(x, 0);
        else scroller.scrollTo(x, 0);
    }

    @Override
    public void onKnobAction(int action) {
        if (action == Knob.NEXT) select(selected - 1); // clockwise moves right
        else if (action == Knob.PREV) select(selected + 1);
        else if (action == Knob.SELECT && !apps.isEmpty()) Recents.switchTo(this, apps.get(selected));
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int a = Knob.action(this, e);
        if (a == Knob.NEXT || a == Knob.PREV || a == Knob.SELECT) {
            if (e.getAction() == KeyEvent.ACTION_DOWN) onKnobAction(a);
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        build();
    }
}
