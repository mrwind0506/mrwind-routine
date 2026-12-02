package com.mstw.misterwind.reminder;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import com.mstw.misterwind.MainActivity;
import com.mstw.misterwind.MisterWindApplication;
import com.mstw.misterwind.R;

public class ReminderReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        long eventId = intent.getLongExtra(ReminderScheduler.EXTRA_EVENT_ID, 0);
        String title = intent.getStringExtra(ReminderScheduler.EXTRA_TITLE);
        String notes = intent.getStringExtra(ReminderScheduler.EXTRA_NOTES);
        String timeText = intent.getStringExtra(ReminderScheduler.EXTRA_TIME_TEXT);
        String cleanTitle = title == null ? "米斯特温德提醒" : title;
        StringBuilder detail = new StringBuilder();
        if (timeText != null && !timeText.isEmpty()) {
            detail.append(timeText);
        }
        if (notes != null && !notes.isEmpty()) {
            if (detail.length() > 0) {
                detail.append(" · ");
            }
            detail.append(notes);
        }
        if (detail.length() == 0) {
            detail.append("重要日程快到了");
        }

        Intent openIntent = new Intent(context, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openPendingIntent = PendingIntent.getActivity(
                context,
                (int) eventId,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(context, MisterWindApplication.REMINDER_CHANNEL_ID)
                : new Notification.Builder(context);
        builder.setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("⏰ " + cleanTitle)
                .setContentText(detail.toString())
                .setContentIntent(openPendingIntent)
                .setAutoCancel(true)
                .setShowWhen(true)
                .setPriority(Notification.PRIORITY_HIGH);
        builder.setStyle(new Notification.BigTextStyle().bigText(detail.toString()));

        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager != null) {
            manager.notify((int) eventId, builder.build());
        }
    }
}
