package com.questdeck.launcher;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

/**
 * Lightweight foreground service: keeps a permanent "QuestDeck" notification for quick access
 * (like a VPN notification) and tries to bring the launcher up after boot.
 */
public class KeepAliveService extends Service {
    public static final String CHANNEL_ID = "questdeck_keepalive";
    public static final int NOTIF_ID = 1001;
    public static final String ACTION_BOOT = "com.questdeck.launcher.action.BOOT";

    @Override
    public void onCreate() {
        super.onCreate();
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null && Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "QuestDeck", NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("Быстрый доступ к QuestDeck");
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Intent open = new Intent(this, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        open.putExtra("open_voice", true);
        PendingIntent pi = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent piVoice = PendingIntent.getActivity(this, 1, new Intent(open),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL_ID) : new Notification.Builder(this);
        b.setSmallIcon(R.drawable.ic_launcher)
                .setContentTitle("QuestDeck · Джарвис")
                .setContentText("Нажмите, чтобы открыть приложение и голосового ассистента")
                .setContentIntent(pi)
                .addAction(android.R.drawable.ic_btn_speak_now, "Джарвис", piVoice)
                .setOngoing(true)
                .setShowWhen(false)
                .setCategory(Notification.CATEGORY_SERVICE);
        Notification n = b.build();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIF_ID, n);
        }
        if (intent != null && ACTION_BOOT.equals(intent.getAction())) {
            try {
                startActivity(open);
            } catch (Throwable ignored) {
            }
        }
        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
