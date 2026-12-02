package com.mstw.misterwind.widget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.widget.RemoteViews;

import com.mstw.misterwind.MainActivity;
import com.mstw.misterwind.R;
import com.mstw.misterwind.data.MstwdDatabase;
import com.mstw.misterwind.data.TimeKit;
import com.mstw.misterwind.model.Event;
import com.mstw.misterwind.model.TimeSegment;

import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.time.DayOfWeek;
import java.util.List;

public final class MisterWindWidgetUpdater {
    private MisterWindWidgetUpdater() {
    }

    public static void updateAll(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        ComponentName month = new ComponentName(context, MonthWidgetProvider.class);
        ComponentName week = new ComponentName(context, WeekWidgetProvider.class);
        updateMonth(context, manager, manager.getAppWidgetIds(month));
        updateWeek(context, manager, manager.getAppWidgetIds(week));
    }

    public static void updateMonth(Context context, AppWidgetManager manager, int[] appWidgetIds) {
        for (int id : appWidgetIds) {
            manager.updateAppWidget(id, buildMonthViews(context));
        }
    }

    public static void updateWeek(Context context, AppWidgetManager manager, int[] appWidgetIds) {
        for (int id : appWidgetIds) {
            manager.updateAppWidget(id, buildWeekViews(context));
        }
    }

    private static RemoteViews buildMonthViews(Context context) {
        MstwdDatabase db = new MstwdDatabase(context);
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_month);
        LocalDate today = LocalDate.now();
        long start = TimeKit.startOfMonth(today);
        long end = TimeKit.endOfMonth(today);
        List<Event> monthEvents = db.getEventsBetween(start, end, 120);
        views.setTextViewText(R.id.widget_title, "米斯特温德 · " + today.getMonthValue() + "月 ✨");
        bindMonthGrid(context, views, today, monthEvents);
        bindScheduleActions(context, views, db.getUpcomingSchedules(2));
        bindTodos(context, views, db.getOpenTodos(3));
        views.setOnClickPendingIntent(R.id.widget_root, openAppIntent(context, 20001));
        return views;
    }

    private static RemoteViews buildWeekViews(Context context) {
        MstwdDatabase db = new MstwdDatabase(context);
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_week);
        LocalDate today = LocalDate.now();
        long start = TimeKit.startOfWeek(today);
        long end = TimeKit.endOfWeek(today);
        List<Event> weekEvents = db.getEventsBetween(start, end, 80);
        views.setTextViewText(R.id.widget_title, "米斯特温德 · 本周 ☁️");
        bindWeekGrid(context, views, today, weekEvents);
        bindScheduleActions(context, views, db.getEventsBetween(start, end, 3));
        bindTodos(context, views, db.getOpenTodos(3));
        views.setOnClickPendingIntent(R.id.widget_root, openAppIntent(context, 20002));
        return views;
    }

    private static void bindMonthGrid(Context context, RemoteViews parent, LocalDate focus, List<Event> events) {
        parent.removeAllViews(R.id.month_grid);
        LocalDate first = focus.withDayOfMonth(1);
        LocalDate cursor = first.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        for (int rowIndex = 0; rowIndex < 6; rowIndex++) {
            RemoteViews row = new RemoteViews(context.getPackageName(), R.layout.widget_calendar_row);
            for (int col = 0; col < 7; col++) {
                RemoteViews cell = dayCell(context, cursor, cursor.getMonthValue() == focus.getMonthValue(), events);
                row.addView(R.id.calendar_row, cell);
                cursor = cursor.plusDays(1);
            }
            parent.addView(R.id.month_grid, row);
        }
    }

    private static void bindWeekGrid(Context context, RemoteViews parent, LocalDate focus, List<Event> events) {
        parent.removeAllViews(R.id.week_grid);
        LocalDate cursor = focus.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        for (int i = 0; i < 7; i++) {
            RemoteViews cell = dayCell(context, cursor, true, events);
            parent.addView(R.id.week_grid, cell);
            cursor = cursor.plusDays(1);
        }
    }

    private static RemoteViews dayCell(Context context, LocalDate date, boolean activeMonth, List<Event> events) {
        RemoteViews cell = new RemoteViews(context.getPackageName(), R.layout.widget_day_cell);
        boolean today = LocalDate.now().equals(date);
        String label = today ? "● " + date.getDayOfMonth() : String.valueOf(date.getDayOfMonth());
        cell.setTextViewText(R.id.day_number, label);
        cell.setTextColor(R.id.day_number, activeMonth ? Color.rgb(28, 28, 30) : Color.rgb(174, 174, 178));
        Event firstEvent = firstEventOn(date, events);
        cell.setTextViewText(R.id.day_event, firstEvent == null ? "" : "• " + firstEvent.title);
        return cell;
    }

    private static Event firstEventOn(LocalDate date, List<Event> events) {
        for (Event event : events) {
            if (eventHasDate(event, date)) {
                return event;
            }
        }
        return null;
    }

    private static boolean eventHasDate(Event event, LocalDate date) {
        if (event.segments != null && !event.segments.isEmpty()) {
            for (TimeSegment segment : event.segments) {
                if (TimeKit.dateOf(segment.startAt).equals(date)) {
                    return true;
                }
            }
            return false;
        }
        return event.startAt > 0 && TimeKit.dateOf(event.startAt).equals(date);
    }

    private static void bindScheduleActions(Context context, RemoteViews parent, List<Event> events) {
        parent.removeAllViews(R.id.widget_events);
        if (events.isEmpty()) {
            return;
        }
        for (Event event : events) {
            RemoteViews row = new RemoteViews(context.getPackageName(), R.layout.widget_event_row);
            row.setTextViewText(R.id.event_title, TimeKit.formatShortDate(event.startAt) + " " + TimeKit.formatTime(event.startAt) + " " + event.title);
            row.setOnClickPendingIntent(R.id.event_row, eventOptionsIntent(context, event.id));
            row.setOnClickPendingIntent(R.id.event_done, eventActionIntent(context, event.id, WidgetEventActionReceiver.ACTION_COMPLETE_EVENT, 30000));
            row.setOnClickPendingIntent(R.id.event_delay, eventActionIntent(context, event.id, WidgetEventActionReceiver.ACTION_DELAY_EVENT, 40000));
            parent.addView(R.id.widget_events, row);
        }
    }

    private static void bindTodos(Context context, RemoteViews parent, List<Event> todos) {
        parent.removeAllViews(R.id.todo_container);
        if (todos.isEmpty()) {
            RemoteViews empty = new RemoteViews(context.getPackageName(), R.layout.widget_todo_row);
            empty.setTextViewText(R.id.todo_check, "·");
            empty.setTextViewText(R.id.todo_title, "Todo 清空啦 ✨");
            parent.addView(R.id.todo_container, empty);
            return;
        }
        for (Event todo : todos) {
            RemoteViews row = new RemoteViews(context.getPackageName(), R.layout.widget_todo_row);
            row.setTextViewText(R.id.todo_check, "□");
            row.setTextViewText(R.id.todo_title, todo.title);
            PendingIntent pendingIntent = toggleTodoIntent(context, todo.id);
            row.setOnClickPendingIntent(R.id.todo_row, pendingIntent);
            row.setOnClickPendingIntent(R.id.todo_check, pendingIntent);
            parent.addView(R.id.todo_container, row);
        }
    }

    private static PendingIntent toggleTodoIntent(Context context, long todoId) {
        Intent intent = new Intent(context, TodoToggleReceiver.class);
        intent.setAction(TodoToggleReceiver.ACTION_TOGGLE_TODO);
        intent.putExtra(TodoToggleReceiver.EXTRA_TODO_ID, todoId);
        return PendingIntent.getBroadcast(
                context,
                (int) todoId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
    }

    private static PendingIntent eventActionIntent(Context context, long eventId, String action, int salt) {
        Intent intent = new Intent(context, WidgetEventActionReceiver.class);
        intent.setAction(action);
        intent.putExtra(WidgetEventActionReceiver.EXTRA_EVENT_ID, eventId);
        return PendingIntent.getBroadcast(
                context,
                (int) (eventId + salt),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
    }

    private static PendingIntent eventOptionsIntent(Context context, long eventId) {
        Intent intent = new Intent(context, WidgetEventActionActivity.class);
        intent.putExtra(WidgetEventActionReceiver.EXTRA_EVENT_ID, eventId);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(
                context,
                (int) (eventId + 50000),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
    }

    private static PendingIntent openAppIntent(Context context, int requestCode) {
        Intent intent = new Intent(context, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
    }
}
