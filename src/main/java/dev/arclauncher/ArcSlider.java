package dev.arclauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;

/**
 * A simple, chunky slider for use in the car: a track and a round thumb you can grab anywhere along
 * the track. Reports every change of value while dragging. Used instead of Android's SeekBar, which
 * didn't respond inside the floating panel on some units.
 */
final class ArcSlider extends View {
    interface Listener {
        void onChange(int value, int delta);
    }

    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG), fill = new Paint(Paint.ANTI_ALIAS_FLAG),
            thumb = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int max = 100, value;
    private boolean dragging;
    private Listener listener;

    ArcSlider(Context c, int accent) {
        super(c);
        track.setColor(0x40FFFFFF);
        fill.setColor(accent);
        thumb.setColor(0xFFFFFFFF);
    }

    void setListener(Listener l) {
        listener = l;
    }

    void setMax(int m) {
        max = Math.max(1, m);
        value = Math.min(value, max);
        invalidate();
    }

    int max() {
        return max;
    }

    /** Sets the value without reporting it (ignored while the finger is on the slider). */
    void setValue(int v) {
        if (dragging) return;
        value = Math.max(0, Math.min(max, v));
        invalidate();
    }

    boolean dragging() {
        return dragging;
    }

    private float pad() {
        return getHeight() / 2f;
    }

    @Override
    protected void onDraw(Canvas c) {
        float h = getHeight(), p = pad(), w = getWidth() - 2 * p;
        float cy = h / 2f, th = Math.max(6f, h * 0.14f);
        float x = p + w * value / max;
        c.drawRoundRect(p, cy - th / 2, p + w, cy + th / 2, th / 2, th / 2, track);
        c.drawRoundRect(p, cy - th / 2, x, cy + th / 2, th / 2, th / 2, fill);
        c.drawCircle(x, cy, h * (dragging ? 0.36f : 0.30f), thumb);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                dragging = true;
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                // fall through: jump to where the finger is
            case MotionEvent.ACTION_MOVE: {
                float p = pad(), w = getWidth() - 2 * p;
                int v = Math.round((e.getX() - p) / w * max);
                v = Math.max(0, Math.min(max, v));
                if (v != value) {
                    int d = v - value;
                    value = v;
                    if (listener != null) listener.onChange(v, d);
                }
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                invalidate();
                return true;
        }
        return true;
    }
}
