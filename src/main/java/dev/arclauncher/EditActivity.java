package dev.arclauncher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Customise the home row: add apps, reorder, remove, pick an accent colour. Changes save immediately. */
public class EditActivity extends Activity implements SyuKeys.Target {
    private LinearLayout list;
    private List<String> keys;
    private int accent;
    private LinearLayout swatches;
    private AlertDialog picker;
    private TextView swipe, layoutBtn, sub;
    private ScrollView sv;
    // Drag-to-reorder state.
    private int dragFrom = -1, dragTo = -1, dragStep;
    private float dragDownY;
    private int dragDownScroll;
    private ListView pickerList;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        CrashLog.install(this);
        getWindow().setStatusBarColor(Ui.BG);
        accent = Prefs.accent(this);
        keys = new ArrayList<>();
        for (AppEntry e : Apps.homeEntries(this)) keys.add(e.key());

        LinearLayout rootRow = new LinearLayout(this);
        rootRow.setOrientation(LinearLayout.HORIZONTAL);
        rootRow.setBackgroundColor(Ui.BG);
        int p = Ui.px(this, 40);
        rootRow.setPadding(p, Ui.px(this, 28), p, Ui.px(this, 28));

        // Left: current shortcuts.
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.addView(Ui.text(this, "Home screen shortcuts", 34, Ui.TEXT, true));
        sub = Ui.text(this, "", 22, Ui.TEXT_DIM, false);
        sub.setPadding(0, Ui.px(this, 8), 0, Ui.px(this, 16));
        left.addView(sub);
        sv = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        sv.addView(list);
        left.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        rootRow.addView(left, new LinearLayout.LayoutParams(0, -1, 3f));

        // Right: actions.
        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setPadding(Ui.px(this, 40), Ui.px(this, 20), 0, 0);
        TextView add = Ui.button(this, "+  Add apps", accent);
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showPicker();
            }
        });
        right.addView(add, spaced());
        TextView reset = Ui.button(this, "Reset to suggested", accent);
        reset.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                keys = Apps.suggested(EditActivity.this);
                save();
            }
        });
        right.addView(reset, spaced());
        TextView knob = Ui.button(this, "Commander knob setup", accent);
        knob.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new android.content.Intent(EditActivity.this, KnobSetupActivity.class));
            }
        });
        right.addView(knob, spaced());
        layoutBtn = Ui.button(this, "", accent);
        layoutBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Prefs.setArc(EditActivity.this, !Prefs.arc(EditActivity.this));
                renderList();
            }
        });
        right.addView(layoutBtn, spaced());
        swipe = Ui.button(this, "", accent);
        swipe.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new android.content.Intent(EditActivity.this, SwipeBarActivity.class));
            }
        });
        right.addView(swipe, spaced());
        updateSwipe();

        TextView accentTitle = Ui.text(this, "Highlight colour", 24, Ui.TEXT_DIM, false);
        accentTitle.setPadding(0, Ui.px(this, 20), 0, Ui.px(this, 12));
        right.addView(accentTitle);
        swatches = new LinearLayout(this);
        swatches.setOrientation(LinearLayout.HORIZONTAL);
        right.addView(swatches);
        buildSwatches();

        View spacer = new View(this);
        right.addView(spacer, new LinearLayout.LayoutParams(1, 0, 1f));
        TextView done = Ui.button(this, "Done", accent);
        done.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        right.addView(done, spaced());
        rootRow.addView(right, new LinearLayout.LayoutParams(0, -1, 2f));

        setContentView(rootRow);
        renderList();
        add.requestFocus();
    }

    private LinearLayout.LayoutParams spaced() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = Ui.px(this, 16);
        return lp;
    }

    private void buildSwatches() {
        swatches.removeAllViews();
        for (int i = 0; i < Ui.ACCENTS.length; i++) {
            final int color = Ui.ACCENTS[i];
            FrameLayout f = new FrameLayout(this);
            int s = Ui.px(this, 60);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(color);
            g.setStroke(Ui.px(this, color == accent ? 5 : 2), color == accent ? Ui.TEXT : Ui.LINE);
            f.setBackground(g);
            f.setFocusable(true);
            f.setClickable(true);
            f.setContentDescription(Ui.ACCENT_NAMES[i]);
            f.setForeground(focusRing());
            f.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    accent = color;
                    Prefs.setAccent(EditActivity.this, color);
                    buildSwatches();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(s, s);
            lp.rightMargin = Ui.px(this, 14);
            swatches.addView(f, lp);
        }
    }

    private android.graphics.drawable.Drawable focusRing() {
        android.graphics.drawable.StateListDrawable s = new android.graphics.drawable.StateListDrawable();
        GradientDrawable ring = new GradientDrawable();
        ring.setShape(GradientDrawable.OVAL);
        ring.setColor(0x00000000);
        ring.setStroke(Ui.px(this, 4), 0xFFFFFFFF);
        s.addState(new int[]{android.R.attr.state_focused}, ring);
        return s;
    }

    private void save() {
        Prefs.setShortcuts(this, keys);
        renderList();
    }

    private void renderList() {
        boolean arc = Prefs.arc(this);
        layoutBtn.setText(arc ? "Home layout: arc" : "Home layout: row");
        sub.setText("1 is the rightmost icon on the home screen. Drag \u2261 here, or hold and drag an icon on the home screen, to reorder.");
        list.removeAllViews();
        Map<String, AppEntry> apps = Apps.byKey(this);
        List<String> live = new ArrayList<>();
        for (String k : keys) if (apps.containsKey(k)) live.add(k);
        keys = live;
        if (keys.isEmpty()) {
            TextView empty = Ui.text(this, "No shortcuts yet. Tap “Add apps”.", 26, Ui.TEXT_DIM, false);
            empty.setPadding(0, Ui.px(this, 30), 0, 0);
            list.addView(empty);
        }
        for (int i = 0; i < keys.size(); i++) {
            list.addView(rowFor(apps.get(keys.get(i)), i));
        }
    }

    private View rowFor(final AppEntry e, final int i) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        int p = Ui.px(this, 14);
        r.setPadding(p, p, p, p);
        // On the arc, mark the shortcut that sits in the middle (where the highlight starts).
        int tilesN = keys.size() + 1; // + All apps
        boolean centre = Prefs.arc(this) && i == tilesN - 1 - tilesN / 2;
        r.setBackground(centre
                ? Ui.pill(Ui.withAlpha(accent, 0x30), accent, Ui.px(this, 3), Ui.px(this, 18))
                : Ui.pill(Ui.PANEL, Ui.LINE, Ui.px(this, 1), Ui.px(this, 18)));

        // Drag handle: press and drag up or down to reorder.
        TextView handle = Ui.text(this, "\u2261", 40, Ui.TEXT_DIM, false);
        handle.setGravity(Gravity.CENTER);
        handle.setContentDescription("Drag to reorder");
        handle.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, android.view.MotionEvent ev) {
                return onDragHandle(i, ev);
            }
        });
        r.addView(handle, new LinearLayout.LayoutParams(Ui.px(this, 56), Ui.px(this, 64)));

        TextView num = Ui.text(this, String.valueOf(i + 1), 24, Ui.TEXT_DIM, true);
        num.setGravity(Gravity.CENTER);
        r.addView(num, new LinearLayout.LayoutParams(Ui.px(this, 40), -2));

        ImageView icon = new ImageView(this);
        icon.setImageDrawable(e.icon(getPackageManager()));
        int is = Ui.px(this, 60);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(is, is);
        ilp.rightMargin = Ui.px(this, 18);
        r.addView(icon, ilp);

        TextView name = Ui.text(this, Prefs.label(this, e), 28, Ui.TEXT, false);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        r.addView(name, new LinearLayout.LayoutParams(0, -2, 1f));
        if (centre) {
            TextView tag = Ui.text(this, "Centre", 20, accent, true);
            tag.setPadding(Ui.px(this, 8), 0, Ui.px(this, 4), 0);
            r.addView(tag);
        }

        r.addView(small("Rename", new Runnable() {
            public void run() {
                Rename.show(EditActivity.this, e, new Runnable() {
                    public void run() {
                        renderList();
                    }
                });
            }
        }));
        // Compact arrows for the knob (dragging needs touch). Keep both slots so rows line up.
        View up = small("\u25B2", new Runnable() { public void run() { swap(i, i - 1); } });
        up.setContentDescription("Move up");
        up.setVisibility(i > 0 ? View.VISIBLE : View.INVISIBLE);
        r.addView(up);
        View down = small("\u25BC", new Runnable() { public void run() { swap(i, i + 1); } });
        down.setContentDescription("Move down");
        down.setVisibility(i < keys.size() - 1 ? View.VISIBLE : View.INVISIBLE);
        r.addView(down);
        r.addView(small("Remove", new Runnable() {
            public void run() {
                keys.remove(i);
                save();
            }
        }));

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = Ui.px(this, 10);
        r.setLayoutParams(lp);
        return r;
    }

    /** Drags row `index` with the finger; the other rows slide out of the way; drop saves the new order. */
    private boolean onDragHandle(int index, android.view.MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case android.view.MotionEvent.ACTION_DOWN: {
                if (index >= list.getChildCount()) return false;
                View row = list.getChildAt(index);
                dragFrom = dragTo = index;
                dragStep = row.getHeight() + ((LinearLayout.LayoutParams) row.getLayoutParams()).bottomMargin;
                dragDownY = ev.getRawY();
                dragDownScroll = sv.getScrollY();
                sv.requestDisallowInterceptTouchEvent(true);
                row.setElevation(Ui.px(this, 12));
                row.setScaleX(1.02f);
                row.setScaleY(1.02f);
                row.setAlpha(0.92f);
                return true;
            }
            case android.view.MotionEvent.ACTION_MOVE: {
                if (dragFrom < 0 || dragStep <= 0) return false;
                // Scroll the list when dragging near its top or bottom edge.
                int[] loc = new int[2];
                sv.getLocationOnScreen(loc);
                float y = ev.getRawY(), edge = Ui.px(this, 70);
                if (y < loc[1] + edge) sv.scrollBy(0, -Ui.px(this, 14));
                else if (y > loc[1] + sv.getHeight() - edge) sv.scrollBy(0, Ui.px(this, 14));
                float dy = y - dragDownY + (sv.getScrollY() - dragDownScroll);
                int n = list.getChildCount();
                int to = Math.max(0, Math.min(n - 1, dragFrom + Math.round(dy / dragStep)));
                list.getChildAt(dragFrom).setTranslationY(dy);
                if (to != dragTo) {
                    dragTo = to;
                    for (int k = 0; k < n; k++) {
                        if (k == dragFrom) continue;
                        float shift = 0;
                        if (dragFrom < k && k <= to) shift = -dragStep;
                        else if (to <= k && k < dragFrom) shift = dragStep;
                        list.getChildAt(k).animate().translationY(shift).setDuration(120).start();
                    }
                }
                return true;
            }
            case android.view.MotionEvent.ACTION_UP:
            case android.view.MotionEvent.ACTION_CANCEL: {
                if (dragFrom < 0) return false;
                int from = dragFrom, to = dragTo;
                dragFrom = dragTo = -1;
                sv.requestDisallowInterceptTouchEvent(false);
                if (from != to && ev.getActionMasked() == android.view.MotionEvent.ACTION_UP) {
                    keys.add(to, keys.remove(from));
                }
                save(); // rebuilds the rows, clearing the drag offsets
                return true;
            }
        }
        return false;
    }

    private View small(String label, final Runnable action) {
        TextView b = Ui.button(this, label, accent);
        b.setTextSize(0, Ui.px(this, 22));
        b.setMinHeight(Ui.px(this, 56));
        b.setPadding(Ui.px(this, 20), 0, Ui.px(this, 20), 0);
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                action.run();
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, Ui.px(this, 56));
        lp.leftMargin = Ui.px(this, 10);
        b.setLayoutParams(lp);
        return b;
    }

    private void swap(int a, int b) {
        String t = keys.get(a);
        keys.set(a, keys.get(b));
        keys.set(b, t);
        save();
        // Keep the knob on the row that moved.
        final int target = b;
        list.post(new Runnable() {
            @Override
            public void run() {
                if (target < list.getChildCount()) {
                    ViewGroup row = (ViewGroup) list.getChildAt(target);
                    for (int c = 0; c < row.getChildCount(); c++) {
                        if (row.getChildAt(c).isFocusable()) {
                            row.getChildAt(c).requestFocus();
                            break;
                        }
                    }
                }
            }
        });
    }

    /** Lists installed apps that aren't on the home row yet. Tap to add; the list stays open. */
    private void showPicker() {
        final List<AppEntry> avail = new ArrayList<>();
        for (AppEntry e : Apps.all(this)) if (!keys.contains(e.key())) avail.add(e);
        if (avail.isEmpty()) {
            Toast.makeText(this, "Every app is already on the home screen", Toast.LENGTH_SHORT).show();
            return;
        }
        final Context ctx = this;
        final BaseAdapter adapter = new BaseAdapter() {
            @Override public int getCount() { return avail.size(); }
            @Override public Object getItem(int i) { return avail.get(i); }
            @Override public long getItemId(int i) { return i; }

            @Override
            public View getView(int i, View convert, ViewGroup parent) {
                LinearLayout r = new LinearLayout(ctx);
                r.setOrientation(LinearLayout.HORIZONTAL);
                r.setGravity(Gravity.CENTER_VERTICAL);
                int p = Ui.px(ctx, 14);
                r.setPadding(Ui.px(ctx, 24), p, Ui.px(ctx, 24), p);
                ImageView icon = new ImageView(ctx);
                icon.setImageDrawable(avail.get(i).icon(getPackageManager()));
                int s = Ui.px(ctx, 56);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(s, s);
                lp.rightMargin = Ui.px(ctx, 20);
                r.addView(icon, lp);
                r.addView(Ui.text(ctx, avail.get(i).label, 28, Ui.TEXT, false));
                return r;
            }
        };
        ListView lv = new ListView(this);
        lv.setAdapter(adapter);
        final AlertDialog d = new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Add to home screen")
                .setView(lv)
                .setPositiveButton("Done", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        dialog.dismiss();
                    }
                })
                .create();
        Knob.attach(d);
        picker = d;
        pickerList = lv;
        lv.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int pos, long id) {
                AppEntry e = avail.remove(pos);
                keys.add(e.key());
                save();
                adapter.notifyDataSetChanged();
                Toast.makeText(ctx, "Added " + e.label, Toast.LENGTH_SHORT).show();
                if (avail.isEmpty()) d.dismiss();
            }
        });
        d.show();
    }

    @Override
    public boolean dispatchKeyEvent(android.view.KeyEvent e) {
        android.view.KeyEvent t = Knob.translate(this, e, android.view.KeyEvent.KEYCODE_TAB, android.view.KeyEvent.KEYCODE_TAB, true);
        return super.dispatchKeyEvent(t != null ? t : e);
    }

    @Override
    public boolean dispatchGenericMotionEvent(android.view.MotionEvent e) {
        int a = Knob.scrollAction(this, e);
        if (a != Knob.NONE) {
            Knob.moveFocus(this, a);
            return true;
        }
        return super.dispatchGenericMotionEvent(e);
    }

    private void updateSwipe() {
        boolean on = Prefs.swipeBar(this);
        swipe.setText("Floating button: " + (!on ? "off" : GestureBarService.canShow(this) ? "on" : "needs permission"));
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateSwipe();
        GestureBarService.sync(this);
        SyuKeys.attach(this, this);
    }

    @Override
    protected void onPause() {
        SyuKeys.detach(this);
        super.onPause();
    }

    @Override
    public void onKnobAction(int action) {
        if (picker != null && picker.isShowing()) {
            Knob.toDialog(picker, pickerList, action);
            return;
        }
        if (action == Knob.MENU) {
            finish();
            return;
        }
        Knob.moveFocus(this, action);
    }
}
