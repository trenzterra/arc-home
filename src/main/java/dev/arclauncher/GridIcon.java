package dev.arclauncher;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/** Original 3x3 rounded-square glyph used for the "All apps" tile. */
final class GridIcon extends Drawable {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

    GridIcon() {
        p.setColor(0xFFE8ECF1);
    }

    @Override
    public void draw(Canvas c) {
        Rect b = getBounds();
        float size = b.width() * 0.62f;
        float cell = size / 3f, dot = cell * 0.62f, rad = dot * 0.28f;
        float x0 = b.exactCenterX() - size / 2f, y0 = b.exactCenterY() - size / 2f;
        for (int r = 0; r < 3; r++) {
            for (int col = 0; col < 3; col++) {
                float x = x0 + col * cell + (cell - dot) / 2f, y = y0 + r * cell + (cell - dot) / 2f;
                c.drawRoundRect(x, y, x + dot, y + dot, rad, rad, p);
            }
        }
    }

    @Override public void setAlpha(int a) { p.setAlpha(a); }
    @Override public void setColorFilter(ColorFilter cf) { p.setColorFilter(cf); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
