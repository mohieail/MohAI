package com.robot.app;

import android.app.*;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.IBinder;
import android.view.*;
import android.widget.ImageView;

public class BubbleService extends Service {
    private WindowManager windows;
    private static ImageView bubble;
    private static boolean hidden;

    // يختفي الروبوت ما دام التطبيق مفتوحاً حتى لا يغطي الأزرار
    static void setHidden(boolean value) {
        hidden = value;
        if (bubble != null) bubble.setVisibility(value ? View.GONE : View.VISIBLE);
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

        windows = getSystemService(WindowManager.class);
        int size = (int) (64 * getResources().getDisplayMetrics().density);
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(size, size,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.LEFT;
        p.y = size * 3;
        bubble = new ImageView(this);
        bubble.setImageResource(R.drawable.robot);
        bubble.setContentDescription("فتح المساعد");
        GestureDetector gestures = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            private int x, y;
            @Override
            public boolean onDown(MotionEvent e) { x = p.x; y = p.y; return true; }
            @Override
            public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) {
                p.x = x + (int) (b.getRawX() - a.getRawX());
                p.y = y + (int) (b.getRawY() - a.getRawY());
                windows.updateViewLayout(bubble, p);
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
        bubble.setOnTouchListener((v, e) -> gestures.onTouchEvent(e));
        setHidden(hidden);
        windows.addView(bubble, p);
    }

    @Override
    public void onDestroy() {
        if (bubble != null) windows.removeView(bubble);
        bubble = null;
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent i) { return null; }
}
