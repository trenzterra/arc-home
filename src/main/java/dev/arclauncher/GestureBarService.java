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
        anywhere(rl);
        ring = new RingView(this, items, lp.x + lp.width / 2f, lp.y + lp.height / 2f);
        try {
            wm.addView(ring, rl);
        } catch (RuntimeException e) {
            ring = null;
        }
    }

    // ---- volume & brightness panel ----

    private View panel;

    static void showControls(Context c) {
        if (instance == null || instance.bar == null) {
            android.widget.Toast.makeText(c, "Turn on the floating button to use quick controls", android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        instance.openControls();
    }

    private final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable autoClose = new Runnable() {
        @Override
        public void run() {
            closeControls();
        }
    };

    private void touchedControls() {
        handler.removeCallbacks(autoClose);
        handler.postDelayed(autoClose, 8000);
    }

    private void openControls() {
        closeRing();
        closeControls();
        final Context c = this;
        int accent = Prefs.accent(c);
        android.widget.FrameLayout shade = new android.widget.FrameLayout(c) {
            @Override
            public boolean onTouchEvent(MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_UP) closeControls();
                return true; // tap outside the card closes it
            }
        };
        shade.setBackgroundColor(0x80000000);
        android.widget.LinearLayout card = new android.widget.LinearLayout(c);
        card.setOrientation(android.widget.LinearLayout.VERTICAL);
        int p = Ui.px(c, 28);
        card.setPadding(p, p, p, p);
        card.setBackground(Ui.pill(0xF01C2128, Ui.LINE, Ui.px(c, 1), Ui.px(c, 28)));
        card.setClickable(true); // touches on the card don't close it

        // Volume: the unit keeps volume in its own sound module. Slider + level, and - / + (hold to repeat).
        android.widget.LinearLayout vhead = new android.widget.LinearLayout(c);
        vhead.setGravity(Gravity.CENTER_VERTICAL);
        vhead.addView(Ui.text(c, "Volume", 24, Ui.TEXT_DIM, false), new android.widget.LinearLayout.LayoutParams(0, -2, 1f));
        final android.widget.TextView level = Ui.text(c, "", 34, Ui.TEXT, true);
        vhead.addView(level);
        card.addView(vhead);
        final android.widget.SeekBar vs = new android.widget.SeekBar(c);
        vs.setMax(SyuVolume.max());
        vs.setProgressTintList(android.content.res.ColorStateList.valueOf(accent));
        vs.setThumbTintList(android.content.res.ColorStateList.valueOf(accent));
        final boolean[] dragging = {false};
        final int[] lastPos = {SyuVolume.known() ? SyuVolume.level : SyuVolume.max() / 2};
        vs.setProgress(lastPos[0]);
        final Runnable showLevel = new Runnable() {
            @Override
            public void run() {
                vs.setMax(SyuVolume.max());
                if (!SyuVolume.known()) {
                    level.setText("\u2013");
                    return;
                }
                level.setText(SyuVolume.muted ? "Muted" : String.valueOf(SyuVolume.level));
                if (!dragging[0]) {
                    vs.setProgress(SyuVolume.level);
                    lastPos[0] = SyuVolume.level;
                }
            }
        };
        showLevel.run();
        SyuVolume.setListener(new SyuVolume.Listener() {
            @Override
            public void onVolume(int l, boolean m) {
                showLevel.run();
            }
        });
        // Each notch the slider moves sends one volume step, so it works even before the level is known.
        vs.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(android.widget.SeekBar s, int v, boolean fromUser) {
                if (!fromUser) return;
                touchedControls();
                SyuVolume.nudge(c, v - lastPos[0]);
                lastPos[0] = v;
                if (SyuVolume.known()) level.setText(String.valueOf(SyuVolume.level));
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar s) { dragging[0] = true; touchedControls(); }
            @Override public void onStopTrackingTouch(android.widget.SeekBar s) { dragging[0] = false; touchedControls(); }
        });
        android.widget.LinearLayout vol = new android.widget.LinearLayout(c);
        vol.setGravity(Gravity.CENTER_VERTICAL);
        vol.setPadding(0, Ui.px(c, 6), 0, Ui.px(c, 22));
        vol.addView(repeatButton(c, "\u2212", SwipeActions.VOL_DOWN, accent), big(c));
        android.widget.LinearLayout.LayoutParams vslp = new android.widget.LinearLayout.LayoutParams(0, Ui.px(c, 72), 1f);
        vol.addView(vs, vslp);
        vol.addView(repeatButton(c, "+", SwipeActions.VOL_UP, accent), big(c));
        android.widget.TextView mute = Ui.button(c, "\u00D7", accent);
        mute.setTextSize(0, Ui.px(c, 34));
        mute.setGravity(Gravity.CENTER);
        mute.setContentDescription("Mute");
        mute.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                touchedControls();
                SwipeActions.runAction(c, SwipeActions.MUTE);
            }
        });
        android.widget.LinearLayout.LayoutParams mlp = big(c);
        mlp.leftMargin = Ui.px(c, 12);
        vol.addView(mute, mlp);
        card.addView(vol);

        // Brightness: Android's screen brightness (needs "Modify system settings").
        card.addView(Ui.text(c, "Brightness", 24, Ui.TEXT_DIM, false));
        if (Settings.System.canWrite(c)) {
            android.widget.LinearLayout br = new android.widget.LinearLayout(c);
            br.setGravity(Gravity.CENTER_VERTICAL);
            br.setPadding(0, Ui.px(c, 10), 0, 0);
            br.addView(Ui.text(c, "\u263C", 30, Ui.TEXT_DIM, false));
            android.widget.SeekBar sb = new android.widget.SeekBar(c);
            sb.setMax(255);
            sb.setProgress(Settings.System.getInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, 128));
            sb.setProgressTintList(android.content.res.ColorStateList.valueOf(accent));
            sb.setThumbTintList(android.content.res.ColorStateList.valueOf(accent));
            sb.setMinimumHeight(Ui.px(c, 64));
            sb.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(android.widget.SeekBar s, int v, boolean fromUser) {
                    if (!fromUser) return;
                    touchedControls();
                    try {
                        Settings.System.putInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE,
                                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
                        Settings.System.putInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, Math.max(1, v));
                    } catch (RuntimeException ignored) {
                    }
                }
                @Override public void onStartTrackingTouch(android.widget.SeekBar s) { touchedControls(); }
                @Override public void onStopTrackingTouch(android.widget.SeekBar s) { touchedControls(); }
            });
            br.addView(sb, new android.widget.LinearLayout.LayoutParams(0, Ui.px(c, 64), 1f));
            br.addView(Ui.text(c, "\u2600", 38, Ui.TEXT, false));
            card.addView(br);
        } else {
            android.widget.TextView allow = Ui.button(c, "Allow brightness control", accent);
            allow.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    closeControls();
                    try {
                        startActivity(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                                android.net.Uri.parse("package:" + getPackageName())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                        android.widget.Toast.makeText(c, "Turn on \u201cModify system settings\u201d for Arc Home", android.widget.Toast.LENGTH_LONG).show();
                    } catch (RuntimeException e) {
                        android.widget.Toast.makeText(c, "Couldn't open the permission screen", android.widget.Toast.LENGTH_LONG).show();
                    }
                }
            });
            android.widget.LinearLayout.LayoutParams alp = new android.widget.LinearLayout.LayoutParams(-1, -2);
            alp.topMargin = Ui.px(c, 10);
            card.addView(allow, alp);
        }

        // Put the card beside the floating button (on whichever side has room), within easy reach.
        int cw = Ui.px(c, 620);
        card.measure(View.MeasureSpec.makeMeasureSpec(cw, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED);
        int ch = card.getMeasuredHeight();
        android.graphics.Point scr = screen();
        int gap = Ui.px(c, 16);
        int bx = lp.x, by = lp.y, bw = lp.width;
        int x = bx + bw / 2 > scr.x / 2 ? bx - gap - cw : bx + bw + gap;
        if (x < gap) x = gap;
        if (x + cw > scr.x - gap) x = scr.x - gap - cw;
        int y = by + lp.height / 2 - ch / 2;
        y = Math.max(gap, Math.min(scr.y - gap - ch, y));
        android.widget.FrameLayout.LayoutParams clp = new android.widget.FrameLayout.LayoutParams(cw, -2, Gravity.TOP | Gravity.LEFT);
        clp.leftMargin = x;
        clp.topMargin = y;
        shade.addView(card, clp);
        WindowManager.LayoutParams pl = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        anywhere(pl);
        panel = shade;
        try {
            wm.addView(panel, pl);
            touchedControls();
        } catch (RuntimeException e) {
            panel = null;
        }
    }

    private static android.widget.LinearLayout.LayoutParams big(Context c) {
        return new android.widget.LinearLayout.LayoutParams(Ui.px(c, 84), Ui.px(c, 84));
    }

    /** A button that runs `action` once when pressed and keeps repeating while held. */
    private android.widget.TextView repeatButton(final Context c, String label, final String action, int accent) {
        final android.widget.TextView b = Ui.button(c, label, accent);
        b.setTextSize(0, Ui.px(c, 40));
        b.setGravity(Gravity.CENTER);
        final Runnable repeat = new Runnable() {
            @Override
            public void run() {
                SwipeActions.runAction(c, action);
                touchedControls();
                b.postDelayed(this, 180);
            }
        };
        b.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        v.setPressed(true);
                        SwipeActions.runAction(c, action);
                        touchedControls();
                        v.postDelayed(repeat, 450);
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        v.setPressed(false);
                        v.removeCallbacks(repeat);
                        return true;
                }
                return true;
            }
        });
        return b;
    }

    private void closeControls() {
        handler.removeCallbacks(autoClose);
        SyuVolume.setListener(null);
        if (panel == null) return;
        try {
            wm.removeView(panel);
        } catch (RuntimeException ignored) {
        }
        panel = null;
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
        SyuKeys.ensure(this); // follows the unit's volume for the quick controls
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
        anywhere(lp);
        android.graphics.Point scr = screen();
        android.content.SharedPreferences sp = getSharedPreferences("swipe_bar", MODE_PRIVATE);
        lp.x = sp.getInt("bubble_x", scr.x - size - Ui.px(this, 24));
        lp.y = sp.getInt("bubble_y", scr.y / 2 - size / 2);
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
        android.graphics.Point s = screen();
        lp.x = Math.max(0, Math.min(s.x - lp.width, lp.x));
        lp.y = Math.max(0, Math.min(s.y - lp.height, lp.y));
    }

    /** The whole screen, including any area the unit's own bars take up. */
    private android.graphics.Point screen() {
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            android.graphics.Rect b = wm.getMaximumWindowMetrics().getBounds();
            return new android.graphics.Point(b.width(), b.height());
        }
        android.util.DisplayMetrics dm = new android.util.DisplayMetrics();
        wm.getDefaultDisplay().getRealMetrics(dm);
        return new android.graphics.Point(dm.widthPixels, dm.heightPixels);
    }

    /** Overlay windows may cover the system bars: otherwise Android keeps them clear of the bars. */
    private static void anywhere(WindowManager.LayoutParams p) {
        p.flags |= WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS;
        if (android.os.Build.VERSION.SDK_INT >= 30) p.setFitInsetsTypes(0);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        if (instance == this) instance = null;
        closeRing();
        closeControls();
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
        private final float cx, cy, itemR, labelW;
        private final Paint dim = new Paint(), disc = new Paint(Paint.ANTI_ALIAS_FLAG), edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.text.TextPaint label = new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG), glyph = new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG);
        private float open = 0f;
        private int pressed = -1;

        RingView(Context c, java.util.List<String> items, float bx, float by) {
            super(c);
            this.items = items;
            int n = items.size();
            float u = Ui.scale(c);
            itemR = 54 * u;
            labelW = 150 * u;
            // Big enough that neighbouring labels never touch.
            float r = Math.max(200 * u, (labelW + 16 * u) * n / (float) (2 * Math.PI));
            android.graphics.Point scr = screen();
            float mx = r + Math.max(itemR, labelW / 2f) + 8 * u; // keep the whole ring, labels included, on screen
            float my = r + itemR + 40 * u;
            cx = Math.max(mx, Math.min(scr.x - mx, bx));
            cy = Math.max(r + itemR + 8 * u, Math.min(scr.y - my, by));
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
            label.setTextSize(23 * u);
            label.setColor(0xFFE8ECF1);
            glyph.setTextAlign(Paint.Align.CENTER);
            glyph.setTextSize(50 * u);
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
            glyph.setTextSize(50 * u);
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
                    c.drawText(SwipeActions.glyph(items.get(i)), x, y + 17 * u, glyph);
                }
                String name = SwipeActions.shortName(getContext(), items.get(i));
                CharSequence shown = android.text.TextUtils.ellipsize(name, label, labelW, android.text.TextUtils.TruncateAt.END);
                label.setAlpha(Math.round(255 * open));
                c.drawText(shown, 0, shown.length(), x, y + r + 28 * u, label);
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
