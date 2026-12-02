package com.mstw.misterwind;

import android.app.Application;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.os.Build;

public class MisterWindApplication extends Application {
    public static final String REMINDER_CHANNEL_ID = "misterwind_reminders";

    @Override
    public void onCreate() {
        super.onCreate();
        com.mstw.misterwind.ui.UiKit.setLogMode(getSharedPreferences("log_mode",MODE_PRIVATE).getBoolean("enabled",false));
        createNotificationChannel();
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return;
        }
        NotificationManager manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) {
            return;
        }
        NotificationChannel channel = new NotificationChannel(
                REMINDER_CHANNEL_ID,
                getString(R.string.notification_channel_reminders),
                NotificationManager.IMPORTANCE_HIGH
        );
        channel.setDescription("日程到点前的本地提醒");
        manager.createNotificationChannel(channel);
    }
}
