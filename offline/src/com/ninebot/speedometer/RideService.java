package com.ninebot.speedometer;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;

/**
 * 记录期间的前台服务：给出持续通知并保活进程，
 * 避免 App 退到后台/锁屏后 Activity 被系统回收、计时停止。
 */
public class RideService extends Service {

    private static final String CHANNEL = "ride_fg";
    private static final int NOTI_ID = 2001;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    public static final String EXTRA_STATE = "state";

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String state = intent != null ? intent.getStringExtra(EXTRA_STATE) : null;
        startForeground(NOTI_ID, buildNotification("bg".equals(state)));
        return START_STICKY;
    }

    private Notification buildNotification(boolean bg) {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm != null) {
            try {
                Class<?> chCls = Class.forName("android.app.NotificationChannel");
                Object ch = chCls.getConstructor(String.class, CharSequence.class, int.class)
                        .newInstance(CHANNEL, "骑行记录", 2);
                Class.forName("android.app.NotificationManager")
                        .getMethod("createNotificationChannel", chCls)
                        .invoke(nm, ch);
            } catch (Throwable ignored) {
            }
        }

        Intent intent = new Intent(this, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi = PendingIntent.getActivity(this, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT);

        Notification.Builder b = new Notification.Builder(this);
        if (Build.VERSION.SDK_INT >= 26) {
            try {
                b = (Notification.Builder) Notification.Builder.class
                        .getConstructor(android.content.Context.class, String.class)
                        .newInstance(this, CHANNEL);
            } catch (Throwable ignored) {
            }
        }
        b.setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("九号速度表")
                .setContentText(bg ? "后台常驻运行中" : "正在记录骑行数据")
                .setContentIntent(pi)
                .setOngoing(true)
                .setOnlyAlertOnce(true);
        return b.build();
    }
}
