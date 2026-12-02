package com.mstw.misterwind.widget;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;

public class MonthWidgetProvider extends AppWidgetProvider {
    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        MisterWindWidgetUpdater.updateMonth(context, appWidgetManager, appWidgetIds);
    }
}
