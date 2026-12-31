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
import android.view.Gravity;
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

        if (bubble == null && Build.VERSION.SDK_INT >= 26 && Settings.canDrawOverlays(this)) {
            bubble = new ImageView(this);
            bubble.setImageResource(R.drawable.ic_roni);
            bubble.setOnClickListener(v -> startActivity(open));
            int size = (int) (52 * getResources().getDisplayMetrics().density);
            WindowManager.LayoutParams p = new WindowManager.LayoutParams(size, size,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
            p.gravity = Gravity.TOP | Gravity.END;
            p.y = size * 2;
            getSystemService(WindowManager.class).addView(bubble, p);
        }
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        if (bubble != null) getSystemService(WindowManager.class).removeView(bubble);
        bubble = null;
        super.onDestroy();
    }
}
