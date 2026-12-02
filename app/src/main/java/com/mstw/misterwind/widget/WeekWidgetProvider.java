package com.mstw.misterwind.widget;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;

public class WeekWidgetProvider extends AppWidgetProvider {
    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        MisterWindWidgetUpdater.updateWeek(context, appWidgetManager, appWidgetIds);
    }
}
