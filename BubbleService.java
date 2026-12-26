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
import android.webkit.WebViewClient;
import android.content.SharedPreferences;
import java.io.InputStream;
import java.io.File;
import android.content.ContentValues;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.MediaRecorder;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.provider.MediaStore;
import android.util.DisplayMetrics;
import java.util.Scanner;
import android.widget.Toast;
import java.util.Locale;
import java.util.Random;

public class BubbleService extends Service {
    private static BubbleService live;

    // تسجيل الشاشة مع صوت الميكروفون
    public static class Recorder extends Service {
        static Recorder running;
        private MediaRecorder recorder;
        private MediaProjection projection;
        private VirtualDisplay display;
        private ParcelFileDescriptor file;
        private boolean started;

        @Override
        public int onStartCommand(Intent intent, int flags, int id) {
            if (intent == null || "stop".equals(intent.getAction()) || running != null) {
                stopSelf();
                return START_NOT_STICKY;
            }
            running = this;
            getSystemService(NotificationManager.class).createNotificationChannel(
                    new NotificationChannel("rec", "تسجيل الشاشة", NotificationManager.IMPORTANCE_LOW));
            PendingIntent stop = PendingIntent.getService(this, 0, new Intent(this, Recorder.class).setAction("stop"),
                    PendingIntent.FLAG_IMMUTABLE);
            Notification n = new Notification.Builder(this, "rec").setSmallIcon(R.drawable.robot)
                    .setContentTitle("جارٍ تسجيل الشاشة").setContentText("اضغط هنا للإيقاف").setContentIntent(stop).build();
            if (Build.VERSION.SDK_INT >= 30) startForeground(2, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                    | ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            else startForeground(2, n);
            try {
                DisplayMetrics m = new DisplayMetrics();
                getSystemService(WindowManager.class).getDefaultDisplay().getRealMetrics(m);
                float scale = Math.min(1f, 1080f / Math.min(m.widthPixels, m.heightPixels));
                int w = (int) (m.widthPixels * scale) / 2 * 2, h = (int) (m.heightPixels * scale) / 2 * 2;
                String name = "robot-" + System.currentTimeMillis() + ".mp4";
                recorder = new MediaRecorder();
                recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
                recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE);
                recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
                if (Build.VERSION.SDK_INT >= 29) {
                    ContentValues v = new ContentValues();
                    v.put(MediaStore.Video.Media.DISPLAY_NAME, name);
                    v.put(MediaStore.Video.Media.MIME_TYPE, "video/mp4");
                    v.put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/Robot");
                    file = getContentResolver().openFileDescriptor(
                            getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, v), "w");
                    recorder.setOutputFile(file.getFileDescriptor());
                } else {
                    recorder.setOutputFile(new File(getExternalFilesDir(null), name).getPath());
                }
                recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
                recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
                recorder.setVideoSize(w, h);
                recorder.setVideoFrameRate(30);
                recorder.setVideoEncodingBitRate(10_000_000);
                recorder.setAudioSamplingRate(44100);
                recorder.setAudioEncodingBitRate(128_000);
                recorder.prepare();
                projection = getSystemService(MediaProjectionManager.class)
                        .getMediaProjection(intent.getIntExtra("code", 0), intent.getParcelableExtra("data"));
                projection.registerCallback(new MediaProjection.Callback() {
                    @Override
                    public void onStop() { stopSelf(); }
                }, new Handler(Looper.getMainLooper()));
                display = projection.createVirtualDisplay("robot", w, h, m.densityDpi,
                        DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, recorder.getSurface(), null, null);
                recorder.start();
                started = true;
            } catch (Exception e) {
                Toast.makeText(this, "تعذر بدء التسجيل", Toast.LENGTH_LONG).show();
                stopSelf();
            }
            return START_NOT_STICKY;
        }

        @Override
        public void onDestroy() {
            running = null;
            if (started) {
                started = false;
                try {
                    recorder.stop();
                    Toast.makeText(this, "حُفظ التسجيل في Movies/Robot", Toast.LENGTH_LONG).show();
                } catch (RuntimeException e) {
                    Toast.makeText(this, "التسجيل قصير جداً ولم يُحفظ", Toast.LENGTH_LONG).show();
                }
            }
            if (recorder != null) recorder.release();
            if (display != null) display.release();
            if (projection != null) projection.stop();
            try { if (file != null) file.close(); } catch (java.io.IOException ignored) { }
            super.onDestroy();
        }

        @Override
        public IBinder onBind(Intent i) { return null; }
    }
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

    static void refresh() {
        if (live != null) live.applyLook();
    }

    private String look = "";

    private void applyLook() {
        SharedPreferences s = getSharedPreferences("look", MODE_PRIVATE);
        look = s.getString("classes", "") + ("still".equals(s.getString("mode", "calm")) ? " still" : "");
        robot.evaluateJavascript("document.documentElement.setAttribute('style','" + s.getString("style", "") + "')", null);
        float dp = getResources().getDisplayMetrics().density;
        width = (int) (s.getInt("size", 100) * dp);
        height = width * 132 / 116;
        p.width = width;
        p.height = height;
        if (robot.isAttachedToWindow()) windows.updateViewLayout(robot, p);
        act("");
    }

    private int step;

    static void speak(String text) {
        if (live == null || !live.ready) return;
        SharedPreferences s = live.getSharedPreferences("look", MODE_PRIVATE);
        live.voice.setSpeechRate(s.getFloat("rate", 1));
        live.voice.setPitch(s.getFloat("pitch", 1));
        live.voice.speak(text.substring(0, Math.min(text.length(), 3900)), TextToSpeech.QUEUE_FLUSH, null, "answer");
    }

    private void show() {
        robot.setVisibility(hidden && !speaking ? View.GONE : View.VISIBLE);
    }

    private void act(String name) {
        robot.evaluateJavascript("document.documentElement.setAttribute('class','" + look + " " + name + "')", null);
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

    // حركة هادئة: أغلب الوقت في المكان، وأحياناً يتمسك بحافة الشاشة
    private final Runnable play = new Runnable() {
        @Override
        public void run() {
            SharedPreferences s = getSharedPreferences("look", MODE_PRIVATE);
            String mode = s.getString("mode", "calm");
            boolean active = mode.equals("active");
            if (!speaking && !hidden && !mode.equals("still") && getSystemService(PowerManager.class).isInteractive()) {
                stopMove();
                int maxX = Math.max(1, getResources().getDisplayMetrics().widthPixels - width);
                int maxY = Math.max(1, getResources().getDisplayMetrics().heightPixels - height);
                String[] path = s.getString("path", "").split(";");
                String[] still = {"wink", "smile", "laugh", "wave", "dance", ""};
                int pick = random.nextInt(10);
                if (mode.equals("path") && path.length > 1) {
                    try {
                        String[] point = path[step++ % path.length].split(",");
                        if (point.length == 2) moveTo((int) (Float.parseFloat(point[0]) * maxX),
                                (int) (Float.parseFloat(point[1]) * maxY), false, "");
                    } catch (RuntimeException ignored) { act("smile"); }
                } else if (pick < (active ? 7 : 4)) {
                    int targetX = random.nextInt(maxX + 1);
                    int targetY = active ? random.nextInt(maxY + 1) : Math.max(0, Math.min(maxY, p.y + random.nextInt(181) - 90));
                    moveTo(targetX, targetY, active && pick == 1, "");
                } else if (pick == 9) {
                    moveTo(p.x < maxX / 2 ? 0 : maxX, p.y, false, "hang");
                } else {
                    act(still[random.nextInt(still.length)]);
                }
            }
            handler.postDelayed(this, active ? 6000 : 11000);
        }
    };

    private void stopMove() {
        if (move != null) move.cancel();
    }

    private void moveTo(int x1, int y1, boolean jump, String after) {
        int x0 = p.x, y0 = p.y;
        act(jump ? "jump" : "walk");
        move = ValueAnimator.ofFloat(0, 1);
        move.setDuration(jump ? 900 : 3500);
        move.addUpdateListener(a -> {
            float t = (float) a.getAnimatedValue();
            p.x = x0 + (int) ((x1 - x0) * t);
            p.y = y0 + (int) ((y1 - y0) * t - (jump ? Math.sin(Math.PI * t) * height / 2 : 0));
            windows.updateViewLayout(robot, p);
        });
        move.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator a) { if (!speaking) act(after); }
        });
        move.start();
    }

    @Override
    public void onCreate() {
        super.onCreate();
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel("bot", "الروبوت العائم", NotificationManager.IMPORTANCE_LOW));
        Notification n = new Notification.Builder(this, "bot").setSmallIcon(R.drawable.robot)
                .setContentTitle("روبوتي يعمل").setContentText("اضغط للمحادثة، ومطولاً للإعدادات").build();
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(1, n);

        windows = getSystemService(WindowManager.class);
        p = new WindowManager.LayoutParams(1, 1, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.LEFT;
        p.y = 400;

        robot = new WebView(this);
        robot.setBackgroundColor(Color.TRANSPARENT);
        robot.getSettings().setJavaScriptEnabled(true);
        robot.setContentDescription("فتح المساعد");
        robot.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView v, String url) { act(""); }
        });
        // الرسم داخل صفحة بمقاس النافذة حتى يظهر كاملاً
        try (InputStream in = getAssets().open("icon.svg")) {
            String svg = new Scanner(in, "UTF-8").useDelimiter("\\A").next();
            robot.loadDataWithBaseURL(null, "<meta name=viewport content='width=device-width'><style>body{margin:0}"
                    + "body>svg{display:block;width:100vw;height:100vh}</style>" + svg, "text/html", "UTF-8", null);
        } catch (java.io.IOException e) {
            stopSelf();
        }
        applyLook();
        GestureDetector gestures = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            private int x, y;
            private float downX, downY;
            @Override
            public boolean onDown(MotionEvent e) { stopMove(); x = p.x; y = p.y; downX = e.getRawX(); downY = e.getRawY(); return true; }
            @Override
            public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) {
                int maxX = Math.max(0, getResources().getDisplayMetrics().widthPixels - width);
                int maxY = Math.max(0, getResources().getDisplayMetrics().heightPixels - height);
                p.x = Math.max(0, Math.min(maxX, x + (int) (b.getRawX() - downX)));
                p.y = Math.max(0, Math.min(maxY, y + (int) (b.getRawY() - downY)));
                windows.updateViewLayout(robot, p);
                return true;
            }
            @Override
            public boolean onSingleTapUp(MotionEvent e) {
                startActivity(new Intent(BubbleService.this, MainActivity.Quick.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return true;
            }
            @Override
            public void onLongPress(MotionEvent e) {
                startActivity(new Intent(BubbleService.this, MainActivity.class)
                        .putExtra("tab", "set").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            }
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
