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
import android.widget.Toast;

import java.util.List;

/**
 * A thin bar along the bottom of the screen that stays on top of every app.
 * Swipe left or right on it to step through your home screen apps in order; tap it, or swipe up,
 * to go straight home. Needs the "Display over other apps" permission.
 */
public class GestureBarService extends Service {
    private static final String CHANNEL = "swipe_bar";
    /** Position in the swipe order: 0 = home, 1..n = home screen shortcuts. */
    static int position = 0;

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
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Swipe bar", NotificationManager.IMPORTANCE_MIN));
        Notification n = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(Icon.createWithBitmap(dot()))
                .setContentTitle("Swipe bar is on")
                .setOngoing(true)
                .build();
        startForeground(1, n);

        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        bar = new BarView(this);
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, Ui.px(this, 34),
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.BOTTOM;
        try {
            wm.addView(bar, lp);
        } catch (RuntimeException e) {
            bar = null; // permission was withdrawn
            stopSelf();
        }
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

    // ---- swiping ----

    private void step(int delta) {
        List<AppEntry> apps = Apps.homeEntries(this);
        int next = Math.max(0, Math.min(apps.size(), position + delta));
        if (next == position) return;
        position = next;
        if (next == 0) {
            goHome();
        } else {
            AppEntry e = apps.get(next - 1);
            Intent i = new Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_LAUNCHER)
                    .setComponent(e.component)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            try {
                startActivity(i);
                Toast.makeText(this, Prefs.label(this, e), Toast.LENGTH_SHORT).show();
            } catch (RuntimeException ex) {
                Toast.makeText(this, "Can't open " + Prefs.label(this, e), Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void goHome() {
        position = 0;
        startActivity(new Intent(this, HomeActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP));
    }

    private final class BarView extends View {
        private final Paint pill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float downX, downY;

        BarView(Context c) {
            super(c);
            pill.setColor(0x99FFFFFF);
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = Ui.px(getContext(), 140), h = Ui.px(getContext(), 6);
            float cx = getWidth() / 2f, cy = getHeight() / 2f;
            c.drawRoundRect(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2, h / 2, h / 2, pill);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = e.getRawX();
                    downY = e.getRawY();
                    pill.setColor(0xFFFFFFFF);
                    invalidate();
                    return true;
                case MotionEvent.ACTION_UP:
                    pill.setColor(0x99FFFFFF);
                    invalidate();
                    float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
                    float t = Ui.px(getContext(), 60);
                    if (Math.abs(dx) > t && Math.abs(dx) > Math.abs(dy)) {
                        // The home row runs right to left, so swiping left moves on to the next app.
                        step(dx < 0 ? 1 : -1);
                    } else if (dy < -t || (Math.abs(dx) < t / 2 && Math.abs(dy) < t / 2)) {
                        goHome(); // swipe up or tap
                    }
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    pill.setColor(0x99FFFFFF);
                    invalidate();
                    return true;
                default:
                    return true;
            }
        }
    }
}
