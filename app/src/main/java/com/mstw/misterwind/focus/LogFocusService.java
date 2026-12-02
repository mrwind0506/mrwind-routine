package com.mstw.misterwind.focus;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.os.*;
import android.provider.Settings;
import com.mstw.misterwind.MainActivity;
import com.mstw.misterwind.R;
import com.mstw.misterwind.data.MstwdDatabase;
import com.mstw.misterwind.model.LogSession;
import com.mstw.misterwind.widget.MisterWindWidgetUpdater;

/** Ongoing chronometer with no polling loop or wake lock. SQLite owns the stopwatch. */
public final class LogFocusService extends Service {
    public static final String CHANNEL="log_focus_lockscreen_v2";
    private static final int NOTICE=-9420;
    public static int bootCount(Context context) {
        return Settings.Global.getInt(context.getContentResolver(),Settings.Global.BOOT_COUNT,0);
    }
    public static void ensureRunning(Context context) {
        context.startForegroundService(new Intent(context,LogFocusService.class));
    }
    public static void cancelCompletedReminder(Context context,long id) {
        if(id<=0)return;
        try {
            com.mstw.misterwind.reminder.ReminderScheduler.cancel(context,id);
            NotificationManager manager=context.getSystemService(NotificationManager.class);
            if(manager!=null)manager.cancel((int)id);
        } catch(Exception ignored) { /* Completion was already committed to SQLite. */ }
    }
    @Override public IBinder onBind(Intent intent) { return null; }
    @Override public int onStartCommand(Intent intent,int flags,int startId) {
        try(MstwdDatabase db=new MstwdDatabase(this)) {
            LogSession session=db.getLogSession();
            if(session==null) {stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();return START_NOT_STICKY;}
            NotificationManager manager=getSystemService(NotificationManager.class);
            NotificationChannel channel=new NotificationChannel(CHANNEL,"Log 正向专注",NotificationManager.IMPORTANCE_DEFAULT);
            channel.setSound(null,null);channel.enableVibration(false);
            channel.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);manager.createNotificationChannel(channel);
            Intent open=new Intent(this,MainActivity.class).putExtra("open_log",true)
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent content=PendingIntent.getActivity(this,NOTICE,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            PendingIntent stop=PendingIntent.getService(this,NOTICE,new Intent(this,LogFocusService.class).setAction("STOP").putExtra("token",session.token),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            long elapsed=session.elapsed(System.currentTimeMillis(),SystemClock.elapsedRealtime(),bootCount(this));
            android.widget.RemoteViews compact=new android.widget.RemoteViews(getPackageName(),R.layout.notification_log_focus);
            compact.setTextViewText(R.id.log_notification_title,"正在专注 · "+session.title);
            compact.setChronometer(R.id.log_notification_clock,SystemClock.elapsedRealtime()-elapsed,"%s",true);
            compact.setOnClickPendingIntent(R.id.log_notification_stop,stop);
            android.widget.RemoteViews expanded=compact.clone();
            expanded.setViewVisibility(R.id.log_notification_stop,android.view.View.GONE);
            Notification.Action.Builder stopAction=new Notification.Action.Builder(null,"结束专注",stop);
            if(Build.VERSION.SDK_INT>=31)stopAction.setAuthenticationRequired(false);
            Notification notification=new Notification.Builder(this,CHANNEL)
                    .setSmallIcon(R.drawable.ic_notification).setContentTitle("正在专注 · "+session.title)
                    .setContentText("正向计时中 · 停止后保存到时间轴")
                    .setWhen(System.currentTimeMillis()-elapsed).setUsesChronometer(true)
                    .setVisibility(Notification.VISIBILITY_PUBLIC).setShowWhen(true)
                    .setStyle(new Notification.DecoratedCustomViewStyle())
                    .setCustomContentView(compact).setCustomBigContentView(expanded)
                    .setOnlyAlertOnce(true).setOngoing(true).setCategory(Notification.CATEGORY_STOPWATCH)
                    .setContentIntent(content).addAction(stopAction.build()).build();
            if(Build.VERSION.SDK_INT>=34) startForeground(NOTICE,notification,ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            else startForeground(NOTICE,notification);
            if(intent!=null && "STOP".equals(intent.getAction()) && session.token.equals(intent.getStringExtra("token"))) {
                long savedId;
                try {
                    savedId=db.finishLogSession(session.token,System.currentTimeMillis(),SystemClock.elapsedRealtime(),bootCount(this));
                } catch(RuntimeException error) {
                    android.widget.Toast.makeText(this,"保存失败，计时仍在继续，请打开应用重试",android.widget.Toast.LENGTH_LONG).show();
                    return START_STICKY;
                }
                cancelCompletedReminder(this,savedId);
                try {MisterWindWidgetUpdater.updateAll(this);}catch(RuntimeException ignored) { /* Refresh on next foreground resume. */ }
                stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();return START_NOT_STICKY;
            }
            return START_STICKY;
        }
    }
    @Override public void onTaskRemoved(Intent rootIntent) { /* Keep user-started focus alive. */ }
}
