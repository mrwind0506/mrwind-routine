package com.mstw.misterwind.reminder;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.mstw.misterwind.data.MstwdDatabase;
import com.mstw.misterwind.focus.FocusTimerScheduler;

public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(action) || Intent.ACTION_LOCKED_BOOT_COMPLETED.equals(action)) {
            ReminderScheduler.rescheduleAll(context);
            FocusTimerScheduler.schedule(context, new MstwdDatabase(context).getFocusTimerState());
        }
    }
}
