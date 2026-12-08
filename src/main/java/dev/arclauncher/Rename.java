package dev.arclauncher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.text.InputType;
import android.util.TypedValue;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;

/** Dialog for giving a home screen icon a custom name. */
final class Rename {
    private Rename() {}

    static void show(final Activity a, final AppEntry e, final Runnable onDone) {
        final EditText input = new EditText(a);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        input.setText(Prefs.label(a, e));
        input.setSelectAllOnFocus(true);
        input.setTextSize(TypedValue.COMPLEX_UNIT_PX, Ui.px(a, 28));
        input.setTextColor(Ui.TEXT);
        input.setHint(e.label);
        FrameLayout box = new FrameLayout(a);
        int p = Ui.px(a, 24);
        box.setPadding(p, Ui.px(a, 8), p, 0);
        box.addView(input);

        AlertDialog.Builder b = new AlertDialog.Builder(a, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Rename " + e.label)
                .setView(box)
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        Prefs.setLabel(a, e, input.getText().toString());
                        onDone.run();
                    }
                })
                .setNegativeButton("Cancel", null);
        if (Prefs.hasCustomLabel(a, e)) {
            b.setNeutralButton("Use app's name", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int which) {
                    Prefs.setLabel(a, e, null);
                    onDone.run();
                }
            });
        }
        AlertDialog d = b.create();
        if (d.getWindow() != null) d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        d.show();
        input.requestFocus();
    }
}
