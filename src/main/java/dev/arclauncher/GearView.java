package dev.arclauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** A small original gear glyph, drawn dim and lighting up while pressed. */
final class GearView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

    GearView(Context c) {
        super(c);
        setClickable(true);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
    }

    @Override
    protected void onDraw(Canvas c) {
        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        float r = Math.min(cx, cy) * 0.46f;
        p.setColor(isPressed() ? 0xFFFFFFFF : 0x80E8ECF1);
        p.setStrokeWidth(r * 0.34f);
        c.drawCircle(cx, cy, r, p);
        p.setStrokeWidth(r * 0.42f);
        for (int i = 0; i < 8; i++) {
            double a = Math.PI / 4 * i;
            float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
            c.drawLine(cx + ca * r * 1.12f, cy + sa * r * 1.12f, cx + ca * r * 1.5f, cy + sa * r * 1.5f, p);
        }
    }

    @Override
    public void setPressed(boolean pressed) {
        super.setPressed(pressed);
        invalidate();
    }
}
