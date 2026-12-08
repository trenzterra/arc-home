package dev.arclauncher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/** Every installed app in a grid. Tap to open; hold to add it to (or remove it from) the home row. */
public class AllAppsActivity extends Activity implements SyuKeys.Target {
    private List<AppEntry> apps;
    private int accent;
    private GridView grid;
    private AlertDialog dialog;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        CrashLog.install(this);
        getWindow().setStatusBarColor(Ui.BG);
        accent = Prefs.accent(this);
        apps = Apps.all(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);
        int p = Ui.px(this, 40);
        root.setPadding(p, Ui.px(this, 24), p, 0);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(Ui.text(this, "All apps", 34, Ui.TEXT, true), new LinearLayout.LayoutParams(0, -2, 1f));
        TextView edit = Ui.button(this, "Customise", accent);
        edit.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new android.content.Intent(AllAppsActivity.this, EditActivity.class));
            }
        });
        top.addView(edit);
        TextView back = Ui.button(this, "Back", accent);
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-2, -2);
        blp.leftMargin = Ui.px(this, 14);
        top.addView(back, blp);
        root.addView(top);

        grid = new GridView(this);
        grid.setNumColumns(GridView.AUTO_FIT);
        grid.setColumnWidth(Ui.px(this, 170));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setVerticalSpacing(Ui.px(this, 12));
        grid.setPadding(0, Ui.px(this, 20), 0, Ui.px(this, 20));
        grid.setClipToPadding(false);
        grid.setSelector(Ui.pill(Ui.withAlpha(accent, 0x40), accent, Ui.px(this, 3), Ui.px(this, 20)));
        grid.setDrawSelectorOnTop(false);
        final Context ctx = this;
        grid.setAdapter(new BaseAdapter() {
            @Override public int getCount() { return apps.size(); }
            @Override public Object getItem(int i) { return apps.get(i); }
            @Override public long getItemId(int i) { return i; }

            @Override
            public View getView(int i, View convert, ViewGroup parent) {
                LinearLayout cell = new LinearLayout(ctx);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER_HORIZONTAL);
                int pp = Ui.px(ctx, 12);
                cell.setPadding(pp, pp, pp, pp);
                ImageView icon = new ImageView(ctx);
                icon.setImageDrawable(apps.get(i).icon(getPackageManager()));
                int s = Ui.px(ctx, 84);
                cell.addView(icon, new LinearLayout.LayoutParams(s, s));
                TextView t = Ui.text(ctx, apps.get(i).label, 22, Ui.TEXT, false);
                t.setGravity(Gravity.CENTER);
                t.setSingleLine(true);
                t.setEllipsize(android.text.TextUtils.TruncateAt.END);
                t.setPadding(0, Ui.px(ctx, 10), 0, 0);
                cell.addView(t, new LinearLayout.LayoutParams(-1, -2));
                return cell;
            }
        });
        grid.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int pos, long id) {
                Apps.launch(AllAppsActivity.this, apps.get(pos).component);
            }
        });
        grid.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override
            public boolean onItemLongClick(AdapterView<?> parent, View view, int pos, long id) {
                toggleOnHome(apps.get(pos));
                return true;
            }
        });
        root.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);
        grid.requestFocus();
    }

    private void toggleOnHome(final AppEntry e) {
        final List<String> keys = Prefs.shortcuts(this);
        final java.util.List<String> list = keys == null ? new java.util.ArrayList<String>() : keys;
        final boolean onHome = list.contains(e.key());
        String[] items = {onHome ? "Remove from home" : "Add to home", "App info"};
        AlertDialog dlg = new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(e.label)
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        if (which == 0) {
                            if (onHome) list.remove(e.key());
                            else list.add(e.key());
                            Prefs.setShortcuts(AllAppsActivity.this, list);
                            Toast.makeText(AllAppsActivity.this,
                                    (onHome ? "Removed " : "Added ") + e.label, Toast.LENGTH_SHORT).show();
                        } else {
                            Apps.openAppInfo(AllAppsActivity.this, e.component);
                        }
                    }
                })
                .create();
        Knob.attach(dlg);
        dialog = dlg;
        dlg.show();
    }

    private void step(int delta) {
        if (apps.isEmpty()) return;
        int pos = grid.getSelectedItemPosition();
        pos = pos < 0 ? 0 : Math.max(0, Math.min(apps.size() - 1, pos + delta));
        if (grid.isInTouchMode()) grid.requestFocusFromTouch();
        else grid.requestFocus();
        grid.setSelection(pos);
    }

    @Override
    public boolean dispatchKeyEvent(android.view.KeyEvent e) {
        int a = Knob.learnedAction(this, e.getKeyCode());
        boolean down = e.getAction() == android.view.KeyEvent.ACTION_DOWN;
        if (a == Knob.NEXT || a == Knob.PREV) {
            if (down) step(a == Knob.NEXT ? 1 : -1);
            return true;
        }
        if (a == Knob.SELECT) {
            int pos = grid.getSelectedItemPosition();
            if (!down && pos >= 0) Apps.launch(this, apps.get(pos).component);
            return true;
        }
        if (a == Knob.MENU) {
            int pos = grid.getSelectedItemPosition();
            if (!down && pos >= 0) toggleOnHome(apps.get(pos));
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    @Override
    public boolean dispatchGenericMotionEvent(android.view.MotionEvent e) {
        int a = Knob.scrollAction(this, e);
        if (a != Knob.NONE) {
            step(a == Knob.NEXT ? 1 : -1);
            return true;
        }
        return super.dispatchGenericMotionEvent(e);
    }

    @Override
    protected void onResume() {
        super.onResume();
        SyuKeys.attach(this, this);
    }

    @Override
    protected void onPause() {
        SyuKeys.detach(this);
        super.onPause();
    }

    @Override
    public void onKnobAction(int action) {
        if (dialog != null && dialog.isShowing()) {
            Knob.toDialog(dialog, null, action);
            return;
        }
        int pos = grid.getSelectedItemPosition();
        if (action == Knob.NEXT) step(1);
        else if (action == Knob.PREV) step(-1);
        else if (action == Knob.SELECT && pos >= 0) Apps.launch(this, apps.get(pos).component);
        else if (action == Knob.MENU && pos >= 0) toggleOnHome(apps.get(pos));
    }
}
