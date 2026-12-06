package com.codyedwin.runelitemobile.utils;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import androidx.core.app.NotificationCompat;

import com.codyedwin.runelitemobile.R;

public class NotificationUtils {

    public static final int NOTIFICATION_ID_PROGRESS_SERVICE = 1;
    public static final int NOTIFICATION_ID_GAME_SERVICE = 2;
    public static final int NOTIFICATION_ID_DOWNLOAD_LISTENER = 3;
    public static final int NOTIFICATION_ID_SHOW_ERROR = 4;
    public static final int NOTIFICATION_ID_GAME_START = 5;
    public static final int NOTIFICATION_ID_GAME_EVENT = 6;
    public static final String CHANNEL_GAME_EVENTS = "game_events";
    public static final int PENDINGINTENT_CODE_KILL_PROGRESS_SERVICE = 1;
    public static final int PENDINGINTENT_CODE_KILL_GAME_SERVICE = 2;
    public static final int PENDINGINTENT_CODE_DOWNLOAD_SERVICE = 3;
    public static final int PENDINGINTENT_CODE_SHOW_ERROR = 4;
    public static final int PENDINGINTENT_CODE_GAME_START = 5;
    public static final int PENDINGINTENT_CODE_GAME_EVENT = 6;

    private static Context appContext;

    /** Called from Application.onCreate so the RuneLite JVM bridge can post notifications. */
    public static void init(Context context) {
        appContext = context.getApplicationContext();
    }

    /**
     * Notification for an in-game event forwarded by the RuneLite notification bridge.
     * Safe to call from the RuneLite JVM thread.
     */
    public static void sendGameNotification(String title, String text) {
        Context context = appContext;
        if (context == null || text == null || text.isEmpty()) return;
        try {
            NotificationManager notificationManager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (notificationManager == null) return;
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel channel = new NotificationChannel(CHANNEL_GAME_EVENTS,
                        context.getString(R.string.notif_channel_name), NotificationManager.IMPORTANCE_DEFAULT);
                notificationManager.createNotificationChannel(channel);
            }

            int immutable = Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0;
            Intent intent = new Intent(context, com.codyedwin.runelitemobile.launcher.PlayRuneLiteActivity.class)
                    .setAction(com.codyedwin.runelitemobile.launcher.PlayRuneLiteActivity.ACTION_PLAY)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            PendingIntent pendingIntent = PendingIntent.getActivity(context, PENDINGINTENT_CODE_GAME_EVENT,
                    intent, immutable);

            NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_GAME_EVENTS)
                    .setContentTitle(title == null || title.isEmpty() ? "RuneLite" : title)
                    .setContentText(text)
                    .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                    .setContentIntent(pendingIntent)
                    .setSmallIcon(R.drawable.notif_icon)
                    .setAutoCancel(true);
            notificationManager.notify(NOTIFICATION_ID_GAME_EVENT, builder.build());
        } catch (Throwable e) {
            android.util.Log.w("RuneLiteNotify", "Unable to send in-game notification", e);
        }
    }

    public static void sendBasicNotification(Context context, int contentTitle, int contentText, Intent actionIntent,
                                             int pendingIntentCode, int notificationId) {

        PendingIntent pendingIntent = PendingIntent.getActivity(context, pendingIntentCode, actionIntent,
                Build.VERSION.SDK_INT >=23 ? PendingIntent.FLAG_IMMUTABLE : 0);

        NotificationManager notificationManager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        NotificationCompat.Builder notificationBuilder = new NotificationCompat.Builder(context, context.getString(R.string.notif_channel_id));
        if(contentTitle != -1) notificationBuilder.setContentTitle(context.getString(contentTitle));
        if(contentText != -1) notificationBuilder.setContentText(context.getString(contentText));
        if(actionIntent != null) notificationBuilder.setContentIntent(pendingIntent);
        notificationBuilder.setSmallIcon(R.drawable.notif_icon);

        notificationManager.notify(notificationId, notificationBuilder.build());
    }
}
