package dev.arclauncher;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.drawable.Icon;
import android.os.IBinder;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;

/**
 * A movable floating button that stays on top of every app.
 * Each gesture (swipe left/right/up/down, tap, hold) runs the action chosen in SwipeBarActivity.
 * Needs the "Display over other apps" permission.
 */
public class GestureBarService extends Service {
    private static final String CHANNEL = "swipe_bar";

    private WindowManager wm;
    private View bar;
    private View ring;
    private static GestureBarService instance;

    /** Opens the quick menu ring around the floating button. */
    static void showRing(Context c) {
        if (instance == null || instance.bar == null) {
            android.widget.Toast.makeText(c, "Turn on the floating button to use the quick menu", android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        instance.openRing();
    }

    private void openRing() {
        closeRing();
        java.util.List<String> items = SwipeActions.ringItems(this);
        if (items.isEmpty()) {
            android.widget.Toast.makeText(this, "The quick menu is empty: add items in Floating button settings", android.widget.Toast.LENGTH_LONG).show();
            return;
        }
        WindowManager.LayoutParams rl = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        rl.gravity = Gravity.TOP | Gravity.LEFT;
        ring = new RingView(this, items, lp.x + lp.width / 2f, lp.y + lp.height / 2f);
        try {
            wm.addView(ring, rl);
        } catch (RuntimeException e) {
            ring = null;
        }
    }

    private void closeRing() {
        if (ring == null) return;
        try {
            wm.removeView(ring);
        } catch (RuntimeException ignored) {
        }
        ring = null;
    }

    static boolean canShow(Context c) {
        return Settings.canDrawOverlays(c);
    }

    /** Starts or stops the bar to match the setting. Safe to call often. */
    static void sync(Context c) {
        Intent i = new Intent(c, GestureBarService.class);
        if (Prefs.swipeBar(c) && canShow(c)) {
            try {
                c.startForegroundService(i);
            } catch (RuntimeException ignored) {
            }
        } else {
            c.stopService(i);
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Floating button", NotificationManager.IMPORTANCE_MIN));
        Notification n = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(Icon.createWithBitmap(dot()))
                .setContentTitle("Floating button is on")
                .setOngoing(true)
                .build();
        startForeground(1, n);

        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        int size = Ui.px(this, SwipeActions.SIZES[SwipeActions.sizeIndex(this)]);
        lp = new WindowManager.LayoutParams(size, size,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        android.content.SharedPreferences sp = getSharedPreferences("swipe_bar", MODE_PRIVATE);
        lp.x = sp.getInt("bubble_x", dm.widthPixels - size - Ui.px(this, 24));
        lp.y = sp.getInt("bubble_y", dm.heightPixels / 2 - size / 2);
        clamp();
        bar = new BubbleView(this);
        bar.setAlpha(idleAlpha());
        try {
            wm.addView(bar, lp);
        } catch (RuntimeException e) {
            bar = null; // permission was withdrawn
            stopSelf();
        }
    }

    private WindowManager.LayoutParams lp;

    private float idleAlpha() {
        return SwipeActions.OPACITIES[SwipeActions.opacityIndex(this)] / 100f;
    }

    /** Re-creates the button so a new size or transparency takes effect. */
    static void restart(Context c) {
        c.stopService(new Intent(c, GestureBarService.class));
        sync(c);
    }

    private void clamp() {
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        lp.x = Math.max(0, Math.min(dm.widthPixels - lp.width, lp.x));
        lp.y = Math.max(0, Math.min(dm.heightPixels - lp.height, lp.y));
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        if (instance == this) instance = null;
        closeRing();
        if (bar != null) {
            try {
                wm.removeView(bar);
            } catch (RuntimeException ignored) {
            }
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private static Bitmap dot() {
        Bitmap b = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xFFFFFFFF);
        new Canvas(b).drawRoundRect(6, 20, 42, 28, 4, 4, p);
        return b;
    }

    /**
     * A floating circle, like a phone's assistive button. Tap or flick it for the chosen actions.
     * Hold it until it grows, then drag to move it; let go without dragging to run the Hold action.
     */
    private final class BubbleView extends View {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float downX, downY;
        private int startX, startY;
        private boolean moving, dragged;
        private final Runnable armMove = new Runnable() {
            @Override
            public void run() {
                moving = true;
                performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                invalidate();
            }
        };

        BubbleView(Context c) {
            super(c);
            fill.setColor(0xB0181C22);
            ring.setStyle(Paint.Style.STROKE);
            ring.setStrokeWidth(Ui.px(c, 3));
            dot.setColor(0xDDFFFFFF);
        }

        @Override
        protected void onDraw(Canvas c) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f;
            float r = Math.min(cx, cy) - Ui.px(getContext(), 4);
            if (!moving) r *= 0.86f;
            ring.setColor(moving ? Prefs.accent(getContext()) : (isPressed() ? 0xFFFFFFFF : 0x80FFFFFF));
            c.drawCircle(cx, cy, r, fill);
            c.drawCircle(cx, cy, r, ring);
            c.drawCircle(cx, cy, r * 0.42f, dot);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            Context c = getContext();
            float t = Ui.px(c, 40);
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = e.getRawX();
                    downY = e.getRawY();
                    startX = lp.x;
                    startY = lp.y;
                    moving = false;
                    dragged = false;
                    setPressed(true);
                    setAlpha(1f); // solid while your finger is on it
                    invalidate();
                    postDelayed(armMove, 500);
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
                    if (moving) {
                        if (Math.abs(dx) > Ui.px(c, 6) || Math.abs(dy) > Ui.px(c, 6)) dragged = true;
                        lp.x = startX + Math.round(dx);
                        lp.y = startY + Math.round(dy);
                        clamp();
                        try {
                            wm.updateViewLayout(this, lp);
                        } catch (RuntimeException ignored) {
                        }
                    } else if (Math.abs(dx) > Ui.px(c, 12) || Math.abs(dy) > Ui.px(c, 12)) {
                        removeCallbacks(armMove); // it's a flick, not a hold
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP: {
                    removeCallbacks(armMove);
                    setPressed(false);
                    setAlpha(idleAlpha());
                    float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
                    if (moving) {
                        moving = false;
                        invalidate();
                        if (dragged) {
                            getSharedPreferences("swipe_bar", MODE_PRIVATE).edit()
                                    .putInt("bubble_x", lp.x).putInt("bubble_y", lp.y).apply();
                        } else {
                            SwipeActions.run(c, "hold");
                        }
                    } else if (Math.abs(dx) > t || Math.abs(dy) > t) {
                        if (Math.abs(dx) > Math.abs(dy)) SwipeActions.run(c, dx < 0 ? "left" : "right");
                        else SwipeActions.run(c, dy < 0 ? "up" : "down");
                    } else {
                        SwipeActions.run(c, "tap");
                    }
                    invalidate();
                    return true;
                }
                case MotionEvent.ACTION_CANCEL:
                    removeCallbacks(armMove);
                    setAlpha(idleAlpha());
                    moving = false;
                    setPressed(false);
                    invalidate();
                    return true;
                default:
                    return true;
            }
        }
    }

    /**
     * The quick menu: the chosen shortcuts laid out on a circle around the floating button. Tap one to
     * run it; tap anywhere else to close.
     */
    private final class RingView extends View {
        private final java.util.List<String> items;
        private final android.graphics.drawable.Drawable[] icons;
        private final float[] ix, iy;
        private final float cx, cy, itemR;
        private final Paint dim = new Paint(), disc = new Paint(Paint.ANTI_ALIAS_FLAG), edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.text.TextPaint label = new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG), glyph = new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG);
        private float open = 0f;
        private int pressed = -1;

        RingView(Context c, java.util.List<String> items, float bx, float by) {
            super(c);
            this.items = items;
            int n = items.size();
            float u = Ui.scale(c);
            itemR = 46 * u;
            float r = Math.max(150 * u, itemR * 2.5f * n / (float) (2 * Math.PI));
            android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
            float m = r + itemR + 34 * u; // keep the whole ring, labels included, on screen
            cx = Math.max(m, Math.min(dm.widthPixels - m, bx));
            cy = Math.max(r + itemR + 8 * u, Math.min(dm.heightPixels - m, by));
            ix = new float[n];
            iy = new float[n];
            icons = new android.graphics.drawable.Drawable[n];
            for (int i = 0; i < n; i++) {
                double a = Math.toRadians(-90 + 360.0 * i / n);
                ix[i] = cx + r * (float) Math.cos(a);
                iy[i] = cy + r * (float) Math.sin(a);
                icons[i] = SwipeActions.icon(c, items.get(i));
            }
            int accent = Prefs.accent(c);
            dim.setColor(0xA0000000);
            disc.setColor(0xF01C2128);
            edge.setStyle(Paint.Style.STROKE);
            edge.setStrokeWidth(3 * u);
            edge.setColor(accent);
            label.setTextAlign(Paint.Align.CENTER);
            label.setTextSize(20 * u);
            label.setColor(0xFFE8ECF1);
            glyph.setTextAlign(Paint.Align.CENTER);
            glyph.setTextSize(44 * u);
            glyph.setColor(0xFFFFFFFF);
            android.animation.ValueAnimator va = android.animation.ValueAnimator.ofFloat(0f, 1f);
            va.setDuration(180);
            va.setInterpolator(new android.view.animation.DecelerateInterpolator());
            va.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
                @Override
                public void onAnimationUpdate(android.animation.ValueAnimator a) {
                    open = (Float) a.getAnimatedValue();
                    invalidate();
                }
            });
            va.start();
        }

        @Override
        protected void onDraw(Canvas c) {
            int[] loc = new int[2];
            getLocationOnScreen(loc);
            c.translate(-loc[0], -loc[1]);
            dim.setAlpha(Math.round(0xA0 * open));
            c.drawRect(loc[0], loc[1], loc[0] + getWidth(), loc[1] + getHeight(), dim);
            float u = Ui.scale(getContext());
            // Centre: close.
            c.drawCircle(cx, cy, 30 * u * open, disc);
            glyph.setTextSize(30 * u);
            c.drawText("\u00D7", cx, cy + 10 * u, glyph);
            glyph.setTextSize(44 * u);
            for (int i = 0; i < items.size(); i++) {
                float x = cx + (ix[i] - cx) * open, y = cy + (iy[i] - cy) * open;
                float r = itemR * (i == pressed ? 1.08f : 1f) * (0.5f + 0.5f * open);
                c.drawCircle(x, y, r, disc);
                c.drawCircle(x, y, r, edge);
                if (icons[i] != null) {
                    int h = Math.round(r * 0.62f);
                    icons[i].setBounds(Math.round(x) - h, Math.round(y) - h, Math.round(x) + h, Math.round(y) + h);
                    icons[i].draw(c);
                } else {
                    c.drawText(SwipeActions.glyph(items.get(i)), x, y + 15 * u, glyph);
                }
                String name = SwipeActions.shortName(getContext(), items.get(i));
                CharSequence shown = android.text.TextUtils.ellipsize(name, label, itemR * 2.6f, android.text.TextUtils.TruncateAt.END);
                label.setAlpha(Math.round(255 * open));
                c.drawText(shown, 0, shown.length(), x, y + r + 24 * u, label);
            }
        }

        private int hit(float x, float y) {
            for (int i = 0; i < items.size(); i++) {
                float dx = x - ix[i], dy = y - iy[i];
                if (dx * dx + dy * dy <= itemR * itemR * 1.4f) return i;
            }
            return -1;
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            float x = e.getRawX(), y = e.getRawY();
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                case MotionEvent.ACTION_MOVE:
                    int h = hit(x, y);
                    if (h != pressed) {
                        pressed = h;
                        invalidate();
                    }
                    return true;
                case MotionEvent.ACTION_UP: {
                    int i = hit(x, y);
                    closeRing();
                    if (i >= 0) SwipeActions.runAction(getContext(), items.get(i));
                    return true;
                }
                case MotionEvent.ACTION_CANCEL:
                    closeRing();
                    return true;
            }
            return true;
        }
    }
}
