package com.mstw.misterwind.reminder;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import com.mstw.misterwind.data.MstwdDatabase;
import com.mstw.misterwind.data.TimeKit;
import com.mstw.misterwind.model.Event;
import com.mstw.misterwind.model.TimeSegment;

import java.util.List;

public final class ReminderScheduler {
    public static final String EXTRA_EVENT_ID = "extra_event_id";
    public static final String EXTRA_TITLE = "extra_title";
    public static final String EXTRA_NOTES = "extra_notes";
    public static final String EXTRA_TIME_TEXT = "extra_time_text";

    private ReminderScheduler() {
    }

    public static void schedule(Context context, Event event) {
        if (event == null || event.reminderOffsetMinutes < 0) {
            return;
        }
        if (!event.segments.isEmpty()) {
            for (TimeSegment segment : event.segments) {
                long reminderAt = segment.startAt - event.reminderOffsetMinutes * 60_000L;
                scheduleOne(context, event, segment.id, reminderAt, TimeKit.segmentText(segment));
            }
            return;
        }
        scheduleOne(context, event, 0, event.reminderAt, TimeKit.eventTimeText(event.segments, event.startAt, event.endAt));
    }

    private static void scheduleOne(Context context, Event event, long segmentId, long reminderAt, String timeText) {
        if (reminderAt <= TimeKit.now()) {
            return;
        }
        AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null) {
            return;
        }
        PendingIntent pendingIntent = pendingIntent(context, event, segmentId, timeText);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
            alarmManager.set(AlarmManager.RTC_WAKEUP, reminderAt, pendingIntent);
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminderAt, pendingIntent);
        } else {
            alarmManager.setExact(AlarmManager.RTC_WAKEUP, reminderAt, pendingIntent);
        }
    }

    public static void cancel(Context context, long eventId) {
        AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null) {
            return;
        }
        MstwdDatabase database = new MstwdDatabase(context);
        Event event = database.getEvent(eventId);
        if (event != null && !event.segments.isEmpty()) {
            for (TimeSegment segment : event.segments) {
                alarmManager.cancel(pendingIntent(context, event, segment.id, TimeKit.segmentText(segment)));
            }
        }
        if (event != null) {
            alarmManager.cancel(pendingIntent(context, event, 0, TimeKit.eventTimeText(event.segments, event.startAt, event.endAt)));
        } else {
            Intent intent = new Intent(context, ReminderReceiver.class);
            intent.setAction(actionFor(eventId, 0));
            PendingIntent pendingIntent = PendingIntent.getBroadcast(
                    context,
                    (int) eventId,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );
            alarmManager.cancel(pendingIntent);
        }
    }

    public static void rescheduleAll(Context context) {
        MstwdDatabase database = new MstwdDatabase(context);
        List<Event> events = database.getEventsWithFutureReminders();
        for (Event event : events) {
            schedule(context, event);
        }
    }

    private static PendingIntent pendingIntent(Context context, Event event, long segmentId, String timeText) {
        Intent intent = new Intent(context, ReminderReceiver.class);
        intent.setAction(actionFor(event.id, segmentId));
        intent.putExtra(EXTRA_EVENT_ID, event.id);
        intent.putExtra(EXTRA_TITLE, event.title);
        intent.putExtra(EXTRA_NOTES, event.notes);
        intent.putExtra(EXTRA_TIME_TEXT, timeText);
        return PendingIntent.getBroadcast(
                context,
                requestCode(event.id, segmentId),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
    }

    private static String actionFor(long eventId, long segmentId) {
        return "com.mstw.misterwind.REMINDER." + eventId + "." + segmentId;
    }

    private static int requestCode(long eventId, long segmentId) {
        long value = eventId * 100_000L + segmentId;
        return (int) (value & 0x7fffffff);
    }
}
