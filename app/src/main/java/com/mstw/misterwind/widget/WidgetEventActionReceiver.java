package com.mstw.misterwind.widget;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.mstw.misterwind.data.MstwdDatabase;
import com.mstw.misterwind.model.Event;
import com.mstw.misterwind.reminder.ReminderScheduler;

public class WidgetEventActionReceiver extends BroadcastReceiver {
    public static final String ACTION_COMPLETE_EVENT = "com.mstw.misterwind.ACTION_COMPLETE_EVENT";
    public static final String ACTION_DELAY_EVENT = "com.mstw.misterwind.ACTION_DELAY_EVENT";
    public static final String ACTION_TOMORROW_EVENT = "com.mstw.misterwind.ACTION_TOMORROW_EVENT";
    public static final String EXTRA_EVENT_ID = "extra_event_id";

    @Override
    public void onReceive(Context context, Intent intent) {
        long eventId = intent.getLongExtra(EXTRA_EVENT_ID, 0);
        if (eventId <= 0 || intent.getAction() == null) {
            return;
        }
        MstwdDatabase database = new MstwdDatabase(context);
        if (ACTION_COMPLETE_EVENT.equals(intent.getAction())) {
            ReminderScheduler.cancel(context, eventId);
            database.setEventCompleted(eventId, true);
        } else if (ACTION_DELAY_EVENT.equals(intent.getAction())) {
            ReminderScheduler.cancel(context, eventId);
            Event shifted = database.postponeEvent(eventId, 30);
            ReminderScheduler.schedule(context, shifted);
        } else if (ACTION_TOMORROW_EVENT.equals(intent.getAction())) {
            ReminderScheduler.cancel(context, eventId);
            Event shifted = database.postponeEvent(eventId, 1440);
            ReminderScheduler.schedule(context, shifted);
        }
        MisterWindWidgetUpdater.updateAll(context);
    }
}
