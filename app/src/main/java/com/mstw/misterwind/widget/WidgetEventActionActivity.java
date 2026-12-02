package com.mstw.misterwind.widget;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;

import com.mstw.misterwind.MainActivity;
import com.mstw.misterwind.data.MstwdDatabase;
import com.mstw.misterwind.model.Event;
import com.mstw.misterwind.reminder.ReminderScheduler;

public class WidgetEventActionActivity extends Activity {
    private long eventId;
    private MstwdDatabase database;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        eventId = getIntent().getLongExtra(WidgetEventActionReceiver.EXTRA_EVENT_ID, 0);
        database = new MstwdDatabase(this);
        Event event = database.getEvent(eventId);
        if (event == null) {
            finish();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(event.title)
                .setItems(new CharSequence[]{"完成 ✓", "延后 30 分钟", "移至明天", "打开米斯特温德"}, (dialog, which) -> {
                    if (which == 0) {
                        ReminderScheduler.cancel(this, eventId);
                        database.setEventCompleted(eventId, true);
                        MisterWindWidgetUpdater.updateAll(this);
                        finish();
                    } else if (which == 1) {
                        ReminderScheduler.cancel(this, eventId);
                        ReminderScheduler.schedule(this, database.postponeEvent(eventId, 30));
                        MisterWindWidgetUpdater.updateAll(this);
                        finish();
                    } else if (which == 2) {
                        ReminderScheduler.cancel(this, eventId);
                        ReminderScheduler.schedule(this, database.postponeEvent(eventId, 1440));
                        MisterWindWidgetUpdater.updateAll(this);
                        finish();
                    } else {
                        Intent open = new Intent(this, MainActivity.class);
                        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                        startActivity(open);
                        finish();
                    }
                })
                .setOnCancelListener(dialog -> finish())
                .show();
    }
}
