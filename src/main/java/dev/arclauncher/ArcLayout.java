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
    private static final float DROP = 0.40f;
    /** Tiles at the very ends of the arc are this much smaller than the middle one. */
    private static final float END_SHRINK = 0.28f;
    private static final float MIN_SCALE = 0.40f;

    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stage = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private final android.graphics.Path stagePath = new android.graphics.Path();
    private int accent;
    private float radius, centreX, arcTop, halfSpan, spacing, baseScale;

    ArcLayout(Context c, int accent) {
        super(c);
        this.accent = accent;
        setClipChildren(false);
        setClipToPadding(false);
        setWillNotDraw(false);
        track.setStyle(Paint.Style.STROKE);
        glow.setStyle(Paint.Style.STROKE);
        glow.setStrokeCap(Paint.Cap.ROUND);
    }

    void setAccent(int a) {
        accent = a;
        requestLayout();
        invalidate();
    }

    /** Tiles on either side of the middle (half a tile for an even count). */
    private float reach() {
        return (getChildCount() - 1) / 2f;
    }

    private float unit() {
        return Ui.scale(getContext());
    }

    private float dxOf(int i) {
        return (i - reach()) * spacing;
    }

    /** Scale for a tile `dx` from the middle: full size at the top, smaller towards the ends. */
    private float scaleAt(float dx) {
        float f = halfSpan > 0 ? Math.min(1f, Math.abs(dx) / halfSpan) : 0f;
        return baseScale * (1f - END_SHRINK * f * f);
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int w = MeasureSpec.getSize(wSpec), h = MeasureSpec.getSize(hSpec);
        setMeasuredDimension(w, h);
        int n = getChildCount();
        if (n == 0) return;
        float u = unit();
        float avail = w - getPaddingLeft() - getPaddingRight();
        halfSpan = avail / 2f;
        float drop = h * DROP;
        // A circle through the top centre and both screen edges `drop` lower.
        radius = (halfSpan * halfSpan + drop * drop) / (2f * drop);
        centreX = getPaddingLeft() + halfSpan;
        float slot = halfSpan / (reach() + 0.5f);
        float s = Math.min(1f, slot / (TileView.TILE_W * u));
        s = Math.min(s, (h - drop) / (TileView.TILE_H * u));
        baseScale = Math.max(MIN_SCALE, s);
        spacing = Math.min(slot, TileView.TILE_W * u * baseScale * 1.08f);
        for (int i = 0; i < n; i++) {
            View c = getChildAt(i);
            if (c instanceof TileView) ((TileView) c).setScale(scaleAt(dxOf(i)));
            c.measure(MeasureSpec.UNSPECIFIED, MeasureSpec.UNSPECIFIED);
        }
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int n = getChildCount();
        if (n == 0) return;
        int w = r - l, h = b - t;
        // Fit the middle tile (top) and the lowest end tile actually used into the height.
        View mid = getChildAt(n / 2);
        float midOffset = TileView.discCentre(getContext(), scaleAt(dxOf(n / 2)));
        float endDx = Math.min(halfSpan, reach() * spacing);
        float endScale = scaleAt(endDx);
        float endBelow = TileView.TILE_H * unit() * endScale - TileView.discCentre(getContext(), endScale);
        float total = midOffset + dropAt(endDx) + endBelow;
        arcTop = Math.max(midOffset, (h - total) / 2f + midOffset);
        for (int i = 0; i < n; i++) {
            View c = getChildAt(i);
            float dx = dxOf(i);
            float sc = c instanceof TileView ? ((TileView) c).scale() : 1f;
            float discY = arcTop + dropAt(Math.abs(dx));
            int cw = c.getMeasuredWidth(), ch = c.getMeasuredHeight();
            int x = Math.round(centreX + dx - cw / 2f);
            int y = Math.round(discY - TileView.discCentre(getContext(), sc));
            c.layout(x, y, x + cw, y + ch);
        }
        float u = unit();
        track.setShader(new LinearGradient(0, 0, w, 0,
                new int[]{0x10FFFFFF, 0xB0FFFFFF, 0x10FFFFFF}, null, Shader.TileMode.CLAMP));
        track.setStrokeWidth(Math.max(1.5f, 2.5f * u));
        glow.setShader(new LinearGradient(0, 0, w, 0,
                new int[]{0, Ui.withAlpha(accent, 0x70), 0}, null, Shader.TileMode.CLAMP));
        glow.setStrokeWidth(18 * u);
        glow.setMaskFilter(new android.graphics.BlurMaskFilter(14 * u, android.graphics.BlurMaskFilter.Blur.NORMAL));
        stage.setShader(new LinearGradient(0, arcTop, 0, h,
                new int[]{Ui.withAlpha(accent, 0x22), 0x00000000}, null, Shader.TileMode.CLAMP));
        if (mid == null) return;
    }

    private float dropAt(float dx) {
        dx = Math.min(dx, radius);
        return radius - (float) Math.sqrt(radius * radius - dx * dx);
    }

    @Override
    protected void onDraw(Canvas c) {
        if (getChildCount() == 0 || radius <= 0) return;
        // A soft lit "stage" under the arc, a glow along it and a bright track through the disc centres,
        // running off both sides of the screen.
        float cy = arcTop + radius;
        float left = getPaddingLeft() > 0 ? -getPaddingLeft() : 0;
        oval.set(centreX - radius, cy - radius, centreX + radius, cy + radius);
        float sweep = (float) Math.toDegrees(Math.asin(Math.min(1f, (halfSpan + getPaddingLeft()) / radius))) * 2f;
        stagePath.reset();
        stagePath.arcTo(oval, 270 - sweep / 2f, sweep, true);
        stagePath.lineTo(getWidth(), getHeight());
        stagePath.lineTo(left, getHeight());
        stagePath.close();
        c.drawPath(stagePath, stage);
        c.drawArc(oval, 270 - sweep / 2f, sweep, false, glow);
        c.drawArc(oval, 270 - sweep / 2f, sweep, false, track);
    }
}
