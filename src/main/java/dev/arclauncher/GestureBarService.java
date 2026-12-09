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
     * Holding runs the Hold action at 0.5 s; keep holding to 1.5 s and it grows so you can drag it.
     */
    private final class BubbleView extends View {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float downX, downY;
        private int startX, startY;
        private boolean moving, dragged, held;
        /** Fires the Hold action as soon as the hold threshold is reached, while the finger is still down. */
        private final Runnable armHold = new Runnable() {
            @Override
            public void run() {
                held = true;
                performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                SwipeActions.run(getContext(), "hold");
                postDelayed(armMove, 1000); // keep holding to pick the button up and move it
            }
        };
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
                    held = false;
                    setPressed(true);
                    setAlpha(1f); // solid while your finger is on it
                    invalidate();
                    if (SwipeActions.NONE.equals(SwipeActions.get(getContext(), "hold"))) {
                        postDelayed(armMove, 500); // no Hold action: holding just picks the button up
                    } else {
                        postDelayed(armHold, 500);
                    }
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
                        removeCallbacks(armHold); // it's a flick, not a hold
                        removeCallbacks(armMove);
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP: {
                    removeCallbacks(armHold);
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
                        }
                    } else if (held) {
                        // Hold already ran when the threshold was reached.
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
                    removeCallbacks(armHold);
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
}
