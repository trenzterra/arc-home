package dev.arclauncher;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/** Dark background with a soft light pool and faint sweeping arcs. Drawn in code, no image assets. */
final class Backdrop extends Drawable {
    private final Paint base = new Paint();
    private final Paint pool = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint horizon = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int accent;
    private float horizonY = -1;
    private boolean line = true;

    /** The arc layout draws its own curved track, so the straight horizon line is hidden then. */
    void setLine(boolean on) {
        if (on == line) return;
        line = on;
        invalidateSelf();
    }

    Backdrop(int accent) {
        this.accent = accent;
        arc.setStyle(Paint.Style.STROKE);
    }

    /** Vertical position (in px from the top) of the line the tiles sit on. */
    void setHorizon(float y) {
        if (Math.abs(y - horizonY) < 0.5f) return;
        horizonY = y;
        onBoundsChange(getBounds());
        invalidateSelf();
    }

    private float horizon(Rect b) {
        return horizonY >= 0 ? b.top + horizonY : b.top + b.height() * 0.48f;
    }

    void setAccent(int accent) {
        this.accent = accent;
        onBoundsChange(getBounds());
        invalidateSelf();
    }

    @Override
    protected void onBoundsChange(Rect b) {
        if (b.isEmpty()) return;
        base.setShader(new LinearGradient(0, b.top, 0, b.bottom,
                new int[]{0xFF0B0E12, 0xFF10141A, 0xFF050608}, new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        float hy = horizon(b);
        pool.setShader(new RadialGradient(b.exactCenterX(), hy, b.width() * 0.55f,
                new int[]{Ui.withAlpha(accent, 0x26), Ui.withAlpha(accent, 0x0A), 0},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        horizon.setShader(new LinearGradient(b.left, 0, b.right, 0,
                new int[]{0, 0x55FFFFFF, 0}, null, Shader.TileMode.CLAMP));
    }

    @Override
    public void draw(Canvas c) {
        Rect b = getBounds();
        c.drawRect(b, base);
        c.drawRect(b, pool);

        // Faint concentric arcs sweeping in from the lower left.
        float s = b.height() / 720f;
        float ox = b.left - b.width() * 0.15f, oy = b.bottom + b.height() * 0.9f;
        for (int i = 0; i < 6; i++) {
            float rr = b.height() * (1.15f + i * 0.13f);
            arc.setStrokeWidth(Math.max(1f, 1.5f * s));
            arc.setColor(Ui.withAlpha(0xFFFFFFFF, 10 - i));
            c.drawArc(new RectF(ox - rr, oy - rr, ox + rr, oy + rr), 270, 75, false, arc);
        }

        // Thin horizon line the tiles sit on.
        float hy = horizon(b);
        if (line) c.drawRect(b.left, hy, b.right, hy + Math.max(1f, 1.5f * s), horizon);
    }

    @Override public void setAlpha(int a) {}
    @Override public void setColorFilter(ColorFilter cf) {}
    @Override public int getOpacity() { return PixelFormat.OPAQUE; }
}
