package dev.arclauncher;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/**
 * A round home screen tile: dark disc, app icon, label underneath.
 * The selected tile grows, its ring lights up in the accent colour and a soft glow appears behind it.
 */
final class TileView extends View {
    static final float TILE_W = 200, TILE_H = 330, BASE_D = 150, GROW = 0.24f;

    final AppEntry entry; // null for the built-in "All apps" tile
    private final String label;
    private final Drawable icon;
    private int accent;
    private float sel; // 0 = normal, 1 = selected
    private ValueAnimator anim;

    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint disc = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();

    TileView(Context c, AppEntry entry, String label, Drawable icon, int accent) {
        super(c);
        this.entry = entry;
        this.label = label;
        this.icon = icon;
        this.accent = accent;
        ring.setStyle(Paint.Style.STROKE);
        sheen.setStyle(Paint.Style.STROKE);
        sheen.setStrokeCap(Paint.Cap.ROUND);
        text.setTextAlign(Paint.Align.CENTER);
        setClickable(true);
        setLongClickable(true);
        setContentDescription(label);
    }

    String label() {
        return label;
    }

    void setAccent(int accent) {
        this.accent = accent;
        invalidate();
    }

    void setSelectedTile(boolean on, boolean animate) {
        float target = on ? 1f : 0f;
        if (anim != null) anim.cancel();
        if (!animate) {
            sel = target;
            invalidate();
            return;
        }
        anim = ValueAnimator.ofFloat(sel, target);
        anim.setDuration(220);
        anim.setInterpolator(new DecelerateInterpolator());
        anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator a) {
                sel = (Float) a.getAnimatedValue();
                invalidate();
            }
        });
        anim.start();
    }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension(Ui.px(getContext(), TILE_W), Ui.px(getContext(), TILE_H));
    }

    @Override
    protected void onDraw(Canvas c) {
        Context ctx = getContext();
        float w = getWidth();
        float cx = w / 2f;
        float cy = Ui.px(ctx, 140);
        float r = Ui.px(ctx, BASE_D) / 2f * (1f + GROW * sel);
        if (isPressed()) r *= 0.96f;

        // Glow behind the selected tile.
        if (sel > 0.01f) {
            float gr = r * 1.35f;
            int a = Math.round(150 * sel);
            glow.setShader(new RadialGradient(cx, cy, gr,
                    new int[]{Ui.withAlpha(accent, a), Ui.withAlpha(accent, a / 3), 0},
                    new float[]{0.62f, 0.8f, 1f}, Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, gr, glow);
        }

        // Disc.
        int top = Ui.blend(0xFF2B3139, 0xFF353C46, sel);
        disc.setShader(new LinearGradient(cx, cy - r, cx, cy + r, top, 0xFF0D0F13, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, r, disc);

        // Ring.
        float rw = Ui.px(ctx, 2.5f + 2f * sel);
        ring.setStrokeWidth(rw);
        ring.setShader(null);
        ring.setColor(Ui.blend(0xFF3A414B, accent, sel));
        c.drawCircle(cx, cy, r - rw / 2f, ring);

        // Thin highlight along the top edge.
        sheen.setStrokeWidth(Ui.px(ctx, 2));
        sheen.setColor(Ui.withAlpha(0xFFFFFFFF, Math.round(28 + 40 * sel)));
        float ir = r - rw - Ui.px(ctx, 5);
        oval.set(cx - ir, cy - ir, cx + ir, cy + ir);
        c.drawArc(oval, 205, 130, false, sheen);

        // Icon.
        if (icon != null) {
            int half = Math.round(r * 0.56f);
            icon.setBounds(Math.round(cx) - half, Math.round(cy) - half, Math.round(cx) + half, Math.round(cy) + half);
            icon.setAlpha(Math.round(205 + 50 * sel));
            icon.draw(c);
        }

        // Label.
        float ts = Ui.px(ctx, 24 + 5 * sel);
        text.setTextSize(ts);
        text.setTypeface(Typeface.create(sel > 0.5f ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        text.setColor(Ui.blend(Ui.TEXT_DIM, Ui.TEXT, sel));
        CharSequence shown = TextUtils.ellipsize(label, text, w - Ui.px(ctx, 12), TextUtils.TruncateAt.END);
        float ly = cy + Ui.px(ctx, BASE_D) / 2f * (1f + GROW) + Ui.px(ctx, 26) + ts * 0.8f;
        c.drawText(shown, 0, shown.length(), cx, ly, text);

        // Small accent bar under the selected label.
        if (sel > 0.01f) {
            float bw = Ui.px(ctx, 36) * sel;
            float by = ly + Ui.px(ctx, 14);
            disc.setShader(null);
            disc.setColor(accent);
            c.drawRoundRect(cx - bw, by, cx + bw, by + Ui.px(ctx, 4), Ui.px(ctx, 2), Ui.px(ctx, 2), disc);
        }
    }

    @Override
    public void setPressed(boolean pressed) {
        super.setPressed(pressed);
        invalidate();
    }
}
