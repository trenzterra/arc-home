package dev.arclauncher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/** Turns the bottom swipe bar on or off and chooses what each gesture on it does. */
public class SwipeBarActivity extends Activity implements SyuKeys.Target {
    private int accent;
    private TextView toggle;
    private LinearLayout rows;
    private AlertDialog dialog;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        CrashLog.install(this);
        getWindow().setStatusBarColor(Ui.BG);
        accent = Prefs.accent(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);
        int p = Ui.px(this, 40);
        root.setPadding(p, Ui.px(this, 24), p, Ui.px(this, 24));

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(Ui.text(this, "Floating button", 34, Ui.TEXT, true), new LinearLayout.LayoutParams(0, -2, 1f));
        toggle = Ui.button(this, "", accent);
        toggle.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggle();
            }
        });
        top.addView(toggle);
        TextView done = Ui.button(this, "Done", accent);
        done.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-2, -2);
        dlp.leftMargin = Ui.px(this, 14);
        top.addView(done, dlp);
        root.addView(top);

        TextView sub = Ui.text(this, "A round button that floats on top of every app. Hold it until it grows, then drag it anywhere. Choose what each gesture on it does.", 22, Ui.TEXT_DIM, false);
        sub.setPadding(0, Ui.px(this, 12), 0, Ui.px(this, 16));
        root.addView(sub);

        ScrollView sv = new ScrollView(this);
        rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        sv.addView(rows);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);
        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        GestureBarService.sync(this);
        render();
        SyuKeys.attach(this, this);
    }

    @Override
    protected void onPause() {
        SyuKeys.detach(this);
        super.onPause();
    }

    private void toggle() {
        boolean on = !Prefs.swipeBar(this);
        Prefs.setSwipeBar(this, on);
        if (on && !GestureBarService.canShow(this)) {
            Toast.makeText(this, "Allow Arc Home to display over other apps, then come back", Toast.LENGTH_LONG).show();
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
            } catch (RuntimeException e) {
                Toast.makeText(this, "Couldn't open the permission screen", Toast.LENGTH_LONG).show();
            }
        }
        GestureBarService.sync(this);
        render();
    }

    private void render() {
        boolean on = Prefs.swipeBar(this);
        toggle.setText(!on ? "Off: tap to turn on" : GestureBarService.canShow(this) ? "On" : "Needs permission");
        rows.removeAllViews();
        addChoiceRow("Button size", SwipeActions.SIZE_NAMES[SwipeActions.sizeIndex(this)], new Runnable() {
            public void run() { pickLook(true); }
        });
        addChoiceRow("Transparency", SwipeActions.OPACITY_NAMES[SwipeActions.opacityIndex(this)], new Runnable() {
            public void run() { pickLook(false); }
        });
        addChoiceRow("Quick menu items", SwipeActions.ringItems(this).size() + " of " + SwipeActions.MAX_RING, new Runnable() {
            public void run() { editRing(); }
        });
        for (int i = 0; i < SwipeActions.GESTURES.length; i++) {
            final String g = SwipeActions.GESTURES[i];
            LinearLayout r = new LinearLayout(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            int p = Ui.px(this, 14);
            r.setPadding(Ui.px(this, 24), p, p, p);
            r.setBackground(Ui.pill(Ui.PANEL, Ui.LINE, Ui.px(this, 1), Ui.px(this, 18)));
            r.addView(Ui.text(this, SwipeActions.GESTURE_NAMES[i], 28, Ui.TEXT, false), new LinearLayout.LayoutParams(0, -2, 1f));
            TextView b = Ui.button(this, SwipeActions.describe(this, SwipeActions.get(this, g)), accent);
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    pickAction(g);
                }
            });
            r.addView(b);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = Ui.px(this, 10);
            rows.addView(r, lp);
        }
    }

    private void addChoiceRow(String title, String value, final Runnable onClick) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        int p = Ui.px(this, 14);
        r.setPadding(Ui.px(this, 24), p, p, p);
        r.setBackground(Ui.pill(Ui.PANEL, Ui.LINE, Ui.px(this, 1), Ui.px(this, 18)));
        r.addView(Ui.text(this, title, 28, Ui.TEXT, false), new LinearLayout.LayoutParams(0, -2, 1f));
        TextView b = Ui.button(this, value, accent);
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onClick.run();
            }
        });
        r.addView(b);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = Ui.px(this, 10);
        rows.addView(r, lp);
    }

    private void pickLook(final boolean size) {
        dialog = new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(size ? "Button size" : "Transparency")
                .setSingleChoiceItems(size ? SwipeActions.SIZE_NAMES : SwipeActions.OPACITY_NAMES,
                        size ? SwipeActions.sizeIndex(this) : SwipeActions.opacityIndex(this),
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int which) {
                                if (size) SwipeActions.setSizeIndex(SwipeBarActivity.this, which);
                                else SwipeActions.setOpacityIndex(SwipeBarActivity.this, which);
                                GestureBarService.restart(SwipeBarActivity.this);
                                render();
                                d.dismiss();
                            }
                        })
                .create();
        Knob.attach(dialog);
        dialog.show();
    }

    private interface Chosen {
        void chosen(String action);
    }

    private void pickAction(final String gesture) {
        choose(gestureName(gesture), true, new Chosen() {
            public void chosen(String a) {
                SwipeActions.set(SwipeBarActivity.this, gesture, a);
                render();
            }
        });
    }

    /** Picks an action or an app. forGesture: offer "Quick menu" and "Do nothing" too. */
    private void choose(final String title, final boolean forGesture, final Chosen done) {
        final List<String> acts = new java.util.ArrayList<>();
        final List<String> names = new java.util.ArrayList<>();
        for (int i = 0; i < SwipeActions.ACTIONS.length; i++) {
            String a = SwipeActions.ACTIONS[i];
            if (!forGesture && (a.equals(SwipeActions.MENU) || a.equals(SwipeActions.NONE))) continue;
            acts.add(a);
            names.add(SwipeActions.ACTION_NAMES[i]);
        }
        names.add("Open an app…");
        dialog = new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(title)
                .setItems(names.toArray(new String[0]), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        if (which < acts.size()) {
                            String a = acts.get(which);
                            done.chosen(a);
                            if ((a.equals(SwipeActions.OPEN_APPS) || a.equals(SwipeActions.BACK) || a.equals(SwipeActions.LAST_APP))
                                    && !ArcAccessibility.enabled(SwipeBarActivity.this)) {
                                ArcAccessibility.askToEnable(SwipeBarActivity.this);
                            }
                        } else {
                            pickApp(title, done);
                        }
                    }
                })
                .create();
        Knob.attach(dialog);
        dialog.show();
    }

    private void pickApp(String title, final Chosen done) {
        final List<AppEntry> apps = Apps.all(this);
        String[] names = new String[apps.size()];
        for (int i = 0; i < names.length; i++) names[i] = Prefs.label(this, apps.get(i));
        dialog = new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(title + ": open which app?")
                .setItems(names, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        done.chosen("app:" + apps.get(which).key());
                    }
                })
                .create();
        Knob.attach(dialog);
        dialog.show();
    }

    /** Lists the quick menu items: tap one to remove it, or add, or reset to the suggested set. */
    private void editRing() {
        final List<String> items = SwipeActions.ringItems(this);
        final List<String> names = new java.util.ArrayList<>();
        for (String a : items) names.add("\u2212  " + SwipeActions.describe(this, a).replaceFirst("^Open ", ""));
        final boolean canAdd = items.size() < SwipeActions.MAX_RING;
        if (canAdd) names.add("+  Add an item…");
        names.add("Reset to suggested");
        dialog = new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Quick menu (hold the button). Tap an item to remove it.")
                .setItems(names.toArray(new String[0]), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        if (which < items.size()) {
                            items.remove(which);
                            SwipeActions.setRingItems(SwipeBarActivity.this, items);
                            render();
                            editRing();
                        } else if (canAdd && which == items.size()) {
                            choose("Add to quick menu", false, new Chosen() {
                                public void chosen(String a) {
                                    items.add(a);
                                    SwipeActions.setRingItems(SwipeBarActivity.this, items);
                                    render();
                                    editRing();
                                }
                            });
                        } else {
                            SwipeActions.resetRingItems(SwipeBarActivity.this);
                            render();
                            editRing();
                        }
                    }
                })
                .setPositiveButton("Done", null)
                .create();
        Knob.attach(dialog);
        dialog.show();
    }

    private static String gestureName(String g) {
        for (int i = 0; i < SwipeActions.GESTURES.length; i++) {
            if (SwipeActions.GESTURES[i].equals(g)) return SwipeActions.GESTURE_NAMES[i];
        }
        return g;
    }

    @Override
    public void onKnobAction(int action) {
        if (dialog != null && dialog.isShowing()) {
            Knob.toDialog(dialog, null, action);
            return;
        }
        Knob.moveFocus(this, action);
    }
}
