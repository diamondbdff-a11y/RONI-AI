package com.roni.ai;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.graphics.Color;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.view.WindowManager;
import android.widget.ImageView;

// Keeps the call alive in other apps and shows a floating logo while it lasts.
public class CallService extends Service {
    private ImageView bubble;

    @Override
    public IBinder onBind(Intent intent) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Intent open = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        Notification.Builder n;
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager.class).createNotificationChannel(
                    new NotificationChannel("call", "RONI কল", NotificationManager.IMPORTANCE_LOW));
            n = new Notification.Builder(this, "call");
        } else {
            n = new Notification.Builder(this);
        }
        Notification note = n.setSmallIcon(R.drawable.ic_roni).setContentTitle("RONI লাইনে আছে")
                .setContentText("মাইক চালু। থামাতে এখানে চাপো।").setOngoing(true)
                .setContentIntent(PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE))
                .build();
        if (Build.VERSION.SDK_INT >= 30) startForeground(1, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
        else startForeground(1, note);

        if (bubble == null && Build.VERSION.SDK_INT >= 26 && Settings.canDrawOverlays(this)) addBubble(open);
        return START_NOT_STICKY;
    }

    private static int x = -1, y = 200;
    private static String state = "শুনছি…";
    private static TextView label;
    private LinearLayout panel;

    static void show(String text) {
        state = text;
        if (label != null) label.setText(text);
    }

    private WindowManager.LayoutParams place(int w, int h, int px, int py) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(w, h,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.START;
        p.x = px;
        p.y = py;
        return p;
    }

    // Drag to move it; tap to open the small panel.
    private void addBubble(Intent open) {
        WindowManager wm = getSystemService(WindowManager.class);
        float d = getResources().getDisplayMetrics().density;
        int size = (int) (52 * d);
        if (x < 0) x = getResources().getDisplayMetrics().widthPixels - size;
        bubble = new ImageView(this);
        bubble.setImageResource(R.drawable.ic_roni);
        WindowManager.LayoutParams p = place(size, size, x, y);
        bubble.setOnTouchListener(new View.OnTouchListener() {
            float downX, downY;
            boolean moved;
            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    downX = e.getRawX() - p.x;
                    downY = e.getRawY() - p.y;
                    moved = false;
                } else if (e.getAction() == MotionEvent.ACTION_MOVE) {
                    int nx = (int) (e.getRawX() - downX), ny = (int) (e.getRawY() - downY);
                    if (moved || Math.abs(nx - p.x) + Math.abs(ny - p.y) > 12 * d) {
                        moved = true;
                        x = p.x = nx;
                        y = p.y = ny;
                        wm.updateViewLayout(bubble, p);
                    }
                } else if (e.getAction() == MotionEvent.ACTION_UP && !moved) {
                    togglePanel(open);
                }
                return true;
            }
        });
        wm.addView(bubble, p);
    }

    private void togglePanel(Intent open) {
        if (panel != null) { closePanel(); return; }
        float d = getResources().getDisplayMetrics().density;
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundColor(Color.parseColor("#F203140F"));
        int pad = (int) (14 * d);
        panel.setPadding(pad, pad, pad, pad);
        label = new TextView(this);
        label.setTextColor(Color.WHITE);
        label.setMaxLines(5);
        label.setText(state);
        panel.addView(label);
        button("RONI খোলো", () -> { closePanel(); startActivity(open); });
        button("কল কাটো", () -> {
            if (MainActivity.current != null) MainActivity.current.endCall();
            stopSelf();
        });
        button("ছোট করো", this::closePanel);
        getSystemService(WindowManager.class).addView(panel, place((int) (220 * d),
                WindowManager.LayoutParams.WRAP_CONTENT, (int) (20 * d), (int) (140 * d)));
    }

    private void button(String text, Runnable action) {
        Button b = new Button(this);
        b.setText(text);
        b.setOnClickListener(v -> action.run());
        panel.addView(b);
    }

    private void closePanel() {
        if (panel != null) getSystemService(WindowManager.class).removeView(panel);
        panel = null;
        label = null;
    }

    @Override
    public void onDestroy() {
        closePanel();
        if (bubble != null) getSystemService(WindowManager.class).removeView(bubble);
        bubble = null;
        super.onDestroy();
    }
}
