package com.mstw.misterwind.focus;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.mstw.misterwind.data.MstwdDatabase;
import com.mstw.misterwind.model.Event;
import com.mstw.misterwind.model.FocusTimerState;
import com.mstw.misterwind.widget.MisterWindWidgetUpdater;

public class FocusTimerReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        MstwdDatabase database = new MstwdDatabase(context);
        FocusTimerState state = database.getFocusTimerState();
        if (!state.running) return;
        if (state.endAt > System.currentTimeMillis()) {
            FocusTimerScheduler.schedule(context, state);
            return;
        }
        Event linked = state.todoId > 0 ? database.getEvent(state.todoId) : null;
        if (linked != null) {
            if (!linked.completed) database.setEventCompleted(linked.id, true);
        } else {
            long id = database.createTodo("专注 " + state.durationMinutes + " 分钟", "由专注计时自动归档",
                    state.tagId > 0 ? state.tagId : database.getDefaultTagId());
            database.setEventCompleted(id, true);
        }
        state.running = false;
        state.endAt = 0;
        state.remaining = 0;
        state.todoId = 0;
        database.saveFocusTimerState(state);
        MisterWindWidgetUpdater.updateAll(context);
    }
}
