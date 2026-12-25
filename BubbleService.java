package com.robot.app;

import android.animation.*;
import android.app.*;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.os.*;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.view.*;
import android.webkit.WebView;
import android.widget.Toast;
import java.util.Locale;
import java.util.Random;

public class BubbleService extends Service {
    private static BubbleService live;
    private static boolean hidden;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();
    private WindowManager windows;
    private WindowManager.LayoutParams p;
    private WebView robot;
    private TextToSpeech voice;
    private boolean speaking, ready;
    private ValueAnimator move;
    private int width, height;

    // يختفي الروبوت ما دام التطبيق مفتوحاً، ويظهر أثناء الكلام
    static void setHidden(boolean value) {
        hidden = value;
        if (live != null) live.show();
    }

    static void speak(String text) {
        if (live == null || !live.ready) return;
        live.voice.speak(text.substring(0, Math.min(text.length(), 3900)), TextToSpeech.QUEUE_FLUSH, null, "answer");
    }

    private void show() {
        robot.setVisibility(hidden && !speaking ? View.GONE : View.VISIBLE);
    }

    private void act(String name) {
        robot.evaluateJavascript("document.documentElement.setAttribute('class','" + name + "')", null);
    }

    private void talking(boolean value) {
        handler.post(() -> {
            if (live == null) return;
            speaking = value;
            stopMove();
            act(value ? "talk" : "");
            show();
        });
    }

    private final Runnable play = new Runnable() {
        @Override
        public void run() {
            if (!speaking && !hidden && getSystemService(PowerManager.class).isInteractive()) {
                String[] actions = {"walk", "walk", "dance", "jump", "wave", ""};
                String next = actions[random.nextInt(actions.length)];
                stopMove();
                act(next);
                if (next.equals("walk") || next.equals("jump")) moveRobot(next.equals("jump"));
            }
            handler.postDelayed(this, 4000);
        }
    };

    private void stopMove() {
        if (move != null) move.cancel();
    }

    private void moveRobot(boolean jump) {
        int screenW = getResources().getDisplayMetrics().widthPixels;
        int screenH = getResources().getDisplayMetrics().heightPixels;
        int x0 = p.x, y0 = p.y;
        int x1 = random.nextInt(Math.max(1, screenW - width));
        int y1 = jump ? random.nextInt(Math.max(1, screenH - height * 2)) + height / 2 : y0;
        move = ValueAnimator.ofFloat(0, 1);
        move.setDuration(jump ? 900 : 2800);
        move.addUpdateListener(a -> {
            float t = (float) a.getAnimatedValue();
            p.x = x0 + (int) ((x1 - x0) * t);
            p.y = y0 + (int) ((y1 - y0) * t - (jump ? Math.sin(Math.PI * t) * height : 0));
            windows.updateViewLayout(robot, p);
        });
        move.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator a) { if (!speaking) act(""); }
        });
        move.start();
    }

    @Override
    public void onCreate() {
        super.onCreate();
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel("bot", "الروبوت العائم", NotificationManager.IMPORTANCE_LOW));
        Notification n = new Notification.Builder(this, "bot").setSmallIcon(R.drawable.robot)
                .setContentTitle("روبوتي يعمل").setContentText("اضغط مطولاً على الروبوت لإخفائه").build();
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(1, n);

        float dp = getResources().getDisplayMetrics().density;
        width = (int) (80 * dp);
        height = (int) (96 * dp);
        windows = getSystemService(WindowManager.class);
        p = new WindowManager.LayoutParams(width, height, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.LEFT;
        p.y = height * 3;

        robot = new WebView(this);
        robot.setBackgroundColor(Color.TRANSPARENT);
        robot.getSettings().setJavaScriptEnabled(true);
        robot.getSettings().setLoadWithOverviewMode(true);
        robot.getSettings().setUseWideViewPort(true);
        robot.setContentDescription("فتح المساعد");
        robot.loadUrl("file:///android_asset/icon.svg");
        GestureDetector gestures = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            private int x, y;
            @Override
            public boolean onDown(MotionEvent e) { stopMove(); x = p.x; y = p.y; return true; }
            @Override
            public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) {
                p.x = x + (int) (b.getRawX() - a.getRawX());
                p.y = y + (int) (b.getRawY() - a.getRawY());
                windows.updateViewLayout(robot, p);
                return true;
            }
            @Override
            public boolean onSingleTapUp(MotionEvent e) {
                startActivity(new Intent(BubbleService.this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return true;
            }
            @Override
            public void onLongPress(MotionEvent e) { stopSelf(); }
        });
        robot.setOnTouchListener((v, e) -> { gestures.onTouchEvent(e); return true; });
        windows.addView(robot, p);
        live = this;
        show();

        voice = new TextToSpeech(this, status -> {
            if (status != TextToSpeech.SUCCESS) return;
            ready = voice.setLanguage(new Locale("ar")) >= TextToSpeech.LANG_AVAILABLE;
            if (!ready) Toast.makeText(this, "الصوت العربي غير مثبت على الهاتف", Toast.LENGTH_LONG).show();
        });
        voice.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String id) { talking(true); }
            @Override public void onDone(String id) { talking(false); }
            @Override public void onError(String id) { talking(false); }
        });
        handler.postDelayed(play, 3000);
    }

    @Override
    public void onDestroy() {
        live = null;
        handler.removeCallbacksAndMessages(null);
        stopMove();
        if (voice != null) voice.shutdown();
        if (robot != null) { windows.removeView(robot); robot.destroy(); }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent i) { return null; }
}
