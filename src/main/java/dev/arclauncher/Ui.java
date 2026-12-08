package dev.arclauncher;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.TextView;

/** Layout helpers. All sizes are written for a 720px-tall screen and scaled to the real one. */
final class Ui {
    static final int BG = 0xFF07090C;
    static final int TEXT = 0xFFF2F4F7;
    static final int TEXT_DIM = 0xFF8F99A4;
    static final int PANEL = 0xFF151920;
    static final int PANEL_HI = 0xFF232932;
    static final int LINE = 0xFF2C333C;

    /** Accent colours the user can choose from. Index 0 is the default. */
    static final int[] ACCENTS = {0xFFE23B3B, 0xFF4FB3FF, 0xFFFFB23F, 0xFF2ED3B7, 0xFFD9DEE6};
    static final String[] ACCENT_NAMES = {"Red", "Blue", "Amber", "Teal", "Silver"};

    private Ui() {}

    static float scale(Context c) {
        DisplayMetrics dm = c.getResources().getDisplayMetrics();
        int shortSide = Math.min(dm.widthPixels, dm.heightPixels);
        return shortSide / 720f;
    }

    static int px(Context c, float v) {
        return Math.round(v * scale(c));
    }

    static TextView text(Context c, String s, float size, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextColor(color);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(c, size));
        t.setTypeface(Typeface.create("sans-serif" + (bold ? "-medium" : "-light"), Typeface.NORMAL));
        t.setIncludeFontPadding(false);
        return t;
    }

    static GradientDrawable pill(int fill, int stroke, int strokeW, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(radius);
        if (strokeW > 0) g.setStroke(strokeW, stroke);
        return g;
    }

    /** A knob- and touch-friendly pill button that lights up in the accent colour when focused or pressed. */
    static TextView button(Context c, String label, int accent) {
        TextView b = text(c, label, 26, TEXT, true);
        b.setGravity(Gravity.CENTER);
        int padH = px(c, 28), padV = px(c, 16);
        b.setPadding(padH, padV, padH, padV);
        b.setMinHeight(px(c, 64));
        float r = px(c, 32);
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed}, pill(withAlpha(accent, 0x55), accent, px(c, 3), r));
        s.addState(new int[]{android.R.attr.state_focused}, pill(withAlpha(accent, 0x33), accent, px(c, 3), r));
        s.addState(new int[]{}, pill(PANEL_HI, LINE, px(c, 2), r));
        b.setBackground(s);
        b.setFocusable(true);
        b.setClickable(true);
        return b;
    }

    static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    static int blend(int a, int b, float t) {
        int ar = Color.red(a), ag = Color.green(a), ab = Color.blue(a), aa = Color.alpha(a);
        return Color.argb(
                Math.round(aa + (Color.alpha(b) - aa) * t),
                Math.round(ar + (Color.red(b) - ar) * t),
                Math.round(ag + (Color.green(b) - ag) * t),
                Math.round(ab + (Color.blue(b) - ab) * t));
    }
}
