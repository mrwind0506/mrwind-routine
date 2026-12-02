package com.mstw.misterwind.widget;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.mstw.misterwind.data.MstwdDatabase;

public class TodoToggleReceiver extends BroadcastReceiver {
    public static final String ACTION_TOGGLE_TODO = "com.mstw.misterwind.ACTION_TOGGLE_TODO";
    public static final String EXTRA_TODO_ID = "extra_todo_id";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!ACTION_TOGGLE_TODO.equals(intent.getAction())) {
            return;
        }
        long todoId = intent.getLongExtra(EXTRA_TODO_ID, 0);
        if (todoId <= 0) {
            return;
        }
        MstwdDatabase db = new MstwdDatabase(context);
        db.setEventCompleted(todoId, true);
        MisterWindWidgetUpdater.updateAll(context);
    }
}
