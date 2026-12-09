package dev.arclauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import android.view.ViewGroup;

/**
 * Lays the home tiles out on a gentle arc, like a dial seen from above, so every shortcut fits on
 * screen without scrolling. Children are placed left to right in the order they were added; tiles
 * shrink as more are added. A faint track is drawn through the middle of the discs.
 */
final class ArcLayout extends ViewGroup {
    /** How far the ends of the arc drop below its centre, as a share of the height. */
    private static final float DROP = 0.20f;
    private static final float MIN_SCALE = 0.45f;

    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private int centre = -1; // child index that sits at the top of the arc
    private float radius, centreX, circleTop, discOffset, halfSpan;

    ArcLayout(Context c) {
        super(c);
        setClipChildren(false);
        setClipToPadding(false);
        setWillNotDraw(false);
        track.setStyle(Paint.Style.STROKE);
    }

    /** Puts this child at the top of the arc (the rest spread out to either side). */
    void setCentre(int index) {
        centre = index;
        requestLayout();
    }

    private int centreIndex() {
        int n = getChildCount();
        return centre >= 0 && centre < n ? centre : n / 2;
    }

    /** Most tiles on either side of the centre one. */
    private int reach() {
        int c = centreIndex();
        return Math.max(c, getChildCount() - 1 - c);
    }

    private float unit() {
        return Ui.scale(getContext());
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int w = MeasureSpec.getSize(wSpec), h = MeasureSpec.getSize(hSpec);
        setMeasuredDimension(w, h);
        int n = getChildCount();
        if (n == 0) return;
        float u = unit();
        float avail = w - getPaddingLeft() - getPaddingRight();
        float drop = h * DROP;
        float s = Math.min(1f, avail / 2f / (reach() + 0.5f) / (TileView.TILE_W * u));
        s = Math.min(s, (h - drop) / (TileView.TILE_H * u));
        s = Math.max(MIN_SCALE, s);
        for (int i = 0; i < n; i++) {
            View c = getChildAt(i);
            if (c instanceof TileView) ((TileView) c).setScale(s);
            c.measure(MeasureSpec.UNSPECIFIED, MeasureSpec.UNSPECIFIED);
        }
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int n = getChildCount();
        if (n == 0) return;
        int w = r - l, h = b - t;
        View first = getChildAt(0);
        int tw = first.getMeasuredWidth(), th = first.getMeasuredHeight();
        float scale = first instanceof TileView ? ((TileView) first).scale() : 1f;
        float avail = w - getPaddingLeft() - getPaddingRight();
        float spacing = Math.min(avail / 2f / (reach() + 0.5f), tw * 1.08f);
        float drop = h * DROP;
        halfSpan = avail / 2f;
        // A circle through the centre top and both screen edges at `drop` below it.
        radius = (halfSpan * halfSpan + drop * drop) / (2f * drop);
        centreX = getPaddingLeft() + avail / 2f;
        // Centre the whole arc (top tile to the lowest end tile actually used) vertically.
        float used = Math.min(halfSpan, reach() * spacing);
        float usedDrop = dropAt(used);
        circleTop = Math.max(0, (h - th - usedDrop) / 2f);
        discOffset = TileView.discCentre(getContext(), scale);
        for (int i = 0; i < n; i++) {
            View c = getChildAt(i);
            float dx = (i - centreIndex()) * spacing;
            float cx = centreX + dx;
            float top = circleTop + dropAt(Math.abs(dx));
            int x = Math.round(cx - tw / 2f), y = Math.round(top);
            c.layout(x, y, x + tw, y + th);
        }
        track.setShader(new LinearGradient(0, 0, w, 0, new int[]{0, 0x55FFFFFF, 0}, null, Shader.TileMode.CLAMP));
        track.setStrokeWidth(Math.max(1f, 1.5f * unit()));
    }

    private float dropAt(float dx) {
        dx = Math.min(dx, radius);
        return radius - (float) Math.sqrt(radius * radius - dx * dx);
    }

    @Override
    protected void onDraw(Canvas c) {
        if (getChildCount() == 0 || radius <= 0) return;
        // Track through the disc centres, running off both sides of the screen.
        float cy = circleTop + discOffset + radius;
        oval.set(centreX - radius, cy - radius, centreX + radius, cy + radius);
        float sweep = (float) Math.toDegrees(Math.asin(Math.min(1f, (halfSpan + getPaddingLeft()) / radius))) * 2f;
        c.drawArc(oval, 270 - sweep / 2f, sweep, false, track);
    }
}
