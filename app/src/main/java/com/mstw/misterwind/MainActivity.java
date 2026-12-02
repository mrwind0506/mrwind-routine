package com.mstw.misterwind;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.animation.DecelerateInterpolator;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CalendarView;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.NumberPicker;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import com.mstw.misterwind.data.MstwdDatabase;
import com.mstw.misterwind.sync.SyncCoordinator;
import com.mstw.misterwind.data.MstwdPaths;
import com.mstw.misterwind.data.TimeKit;
import com.mstw.misterwind.focus.FocusTimerScheduler;
import com.mstw.misterwind.focus.LogFocusService;
import com.mstw.misterwind.model.LogSession;
import com.mstw.misterwind.ui.LogModeSwitch;
import com.mstw.misterwind.ui.CalendarScreen;
import com.mstw.misterwind.calendar.CalendarViewport;
import com.mstw.misterwind.model.Bookmark;
import com.mstw.misterwind.model.CheckinRecord;
import com.mstw.misterwind.model.CheckinTextCount;
import com.mstw.misterwind.model.CheckinType;
import com.mstw.misterwind.model.Countdown;
import com.mstw.misterwind.model.Event;
import com.mstw.misterwind.model.FocusTimerState;
import com.mstw.misterwind.model.QuickNote;
import com.mstw.misterwind.model.Tag;
import com.mstw.misterwind.model.TimeSegment;
import com.mstw.misterwind.reminder.ReminderScheduler;
import com.mstw.misterwind.security.SecureVault;
import com.mstw.misterwind.ui.JournalIconView;
import com.mstw.misterwind.ui.UiKit;
import com.mstw.misterwind.ui.DotGridDrawable;
import com.mstw.misterwind.ui.TimelineDayView;
import com.mstw.misterwind.widget.MisterWindWidgetUpdater;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int REQUEST_NOTIFICATIONS = 710;
    private static final int REQUEST_CHECKIN_IMAGE = 711;
    private static final int REQUEST_QUICK_NOTE_IMAGE = 712;

    private FrameLayout calendarHost;
    private CalendarScreen calendarScreen;
    private CalendarViewport.Mode calendarMode = CalendarViewport.Mode.THREE_DAYS;
    private int calendarMinute = 8 * 60;
    private boolean anyTimelineGestureActive() {
        return calendarScreen != null && calendarScreen.isGestureActive();
    }
    private boolean logMode;
    private boolean logModeTransition;
    private LinearLayout logPanel;
    private TextView logClock;
    private String renderedLogToken="";
    private final Runnable logTicker=this::tickLogClock;

    private void tickLogClock() {
        LogSession session=database.getLogSession();
        String token=session==null?"":session.token;
        if(!token.equals(renderedLogToken) && timelineDragCapture==null && !anyTimelineGestureActive()) {refreshLogPanel();renderActiveTab();}
        if(session!=null && logClock!=null) logClock.setText(LogSession.formatDuration(
                session.elapsed(TimeKit.now(),SystemClock.elapsedRealtime(),LogFocusService.bootCount(this))));
        focusHandler.postDelayed(logTicker,1000);
    }

    private void refreshLogPanel() {
        if(logPanel==null)return;
        logPanel.removeAllViews(); logClock=null;
        LogSession session=database.getLogSession();renderedLogToken=session==null?"":session.token;
        logPanel.setVisibility(logMode || session!=null?View.VISIBLE:View.GONE);
        if(session==null) {
            logPanel.addView(UiKit.text(this,"LOG · 选择日程/打卡，或点下方 ＋ 自定义专注",12,UiKit.SEPIA,Typeface.NORMAL));return;
        }
        TextView title=UiKit.text(this,"● 正在专注 · "+session.title,14,UiKit.SAGE,Typeface.BOLD);
        title.setMaxLines(1);title.setEllipsize(android.text.TextUtils.TruncateAt.END);logPanel.addView(title);
        LinearLayout row=UiKit.horizontal(this);
        logClock=UiKit.text(this,LogSession.formatDuration(session.elapsed(TimeKit.now(),SystemClock.elapsedRealtime(),LogFocusService.bootCount(this))),30,UiKit.INK,Typeface.BOLD);
        logClock.setTypeface(Typeface.MONOSPACE,Typeface.BOLD);
        row.addView(logClock,new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1f));
        row.addView(actionButton("结束并保存",v->stopLogFocus()));logPanel.addView(row);
        Tag tag=findTag(session.tagId);
        logPanel.addView(UiKit.text(this,(tag==null?"默认":tag.name)+" · "+TimeKit.formatDate(session.startedAt)+" "+TimeKit.formatTime(session.startedAt)+" 开始 · 后台持续计时",11,UiKit.SEPIA,Typeface.NORMAL));
        TextView lockSettings=UiKit.text(this,"锁屏看不到计时？查看通知设置 ›",11,UiKit.SAGE,Typeface.NORMAL);
        lockSettings.setPadding(0,UiKit.dp(this,6),0,UiKit.dp(this,6));lockSettings.setOnClickListener(v->openFocusNotificationSettings());logPanel.addView(lockSettings);
    }

    private void openFocusNotificationSettings() {
        android.app.NotificationManager manager=getSystemService(android.app.NotificationManager.class);
        Intent settings=new Intent(manager!=null && manager.areNotificationsEnabled()?android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS:android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS);
        settings.putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,getPackageName());
        settings.putExtra(android.provider.Settings.EXTRA_CHANNEL_ID,LogFocusService.CHANNEL);
        startActivity(settings);
    }

    private void changeLogMode(boolean enabled) {
        if(logMode==enabled || logModeTransition)return;
        logModeTransition=true;
        int previousScroll=mainScrollView==null?0:mainScrollView.getScrollY();
        logMode=enabled;getSharedPreferences("log_mode",MODE_PRIVATE).edit().putBoolean("enabled",enabled).apply();
        UiKit.setLogMode(enabled);setTheme(enabled?R.style.AppThemeLog:R.style.AppTheme);setWindowColors();
        View previous=appRoot;
        if(previous.getParent() instanceof ViewGroup)((ViewGroup)previous.getParent()).removeView(previous);
        navButtons.clear();navIcons.clear();navLabels.clear();
        setContentView(buildMainView());selectTab(activeTab);
        mainScrollView.post(()->mainScrollView.scrollTo(0,previousScroll));
        FrameLayout target=appRoot;
        target.addView(previous,new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT));
        previous.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        previous.animate().alpha(0f).setDuration(340).withEndAction(()->{target.removeView(previous);logModeTransition=false;}).start();
    }

    private void showLogFocusDialog(Event event) {
        if(database.getLogSession()!=null) {toast("已有专注正在进行，请先结束当前计时");return;}
        if(event!=null && ((event.completed && !event.isCheckin()) || event.deletedAt>0)) {toast("请选择未完成的日程");return;}
        Dialog dialog=baseDialog();LinearLayout body=dialogBody();body.addView(dialogTitle(event==null?"自定义专注":event.isCheckin()?"专注打卡":"专注此日程"));
        EditText title=singleLineInput("专注事件名称");title.setText(event==null?"":event.title);title.setEnabled(event==null);
        body.addView(title,matchWrapWithTop(12));body.addView(label("Tag"),wrapWithTop(12));
        Spinner tag=tagSpinner(event==null?database.getDefaultTagId():event.tagId);tag.setEnabled(event==null);
        body.addView(tag,matchWrapWithTop(4));
        body.addView(UiKit.text(this,event==null?"从 00:00:00 正向计时。结束后按实际起止时间保存为已完成日程。":event.isCheckin()?"结束后记录一次打卡及实际专注时段，归入开始专注当天，不额外创建普通日程。照片、数值等仍可通过手动打卡记录。":"结束后直接将这条日程标记完成，并记录实际专注起止时间，保留原计划时间。",13,UiKit.SEPIA,Typeface.NORMAL),matchWrapWithTop(12));
        body.addView(actionButton("开始专注",v->{
            try {
                if(event!=null && event.isCheckin()) database.startCheckinLogSession(event.checkinTypeId,TimeKit.now(),SystemClock.elapsedRealtime(),LogFocusService.bootCount(this));
                else database.startLogSession(required(title,"专注事件名称"),event==null?0:event.id,selectedTagId(tag),TimeKit.now(),SystemClock.elapsedRealtime(),LogFocusService.bootCount(this));
                try {LogFocusService.ensureRunning(this);}catch(Exception unavailable){toast("计时已开始，但后台通知暂不可用，请保持应用打开");}
                dialog.dismiss();refreshLogPanel();
                focusHandler.removeCallbacks(logTicker);focusHandler.post(logTicker);
            }catch(Exception error){toast("无法开始专注："+error.getMessage());refreshLogPanel();}
        }),matchWrapWithTop(16));finishDialog(dialog,body);
    }

    private void stopLogFocus() {
        LogSession session=database.getLogSession();if(session==null){refreshLogPanel();return;}
        try {
            long id=database.finishLogSession(session.token,TimeKit.now(),SystemClock.elapsedRealtime(),LogFocusService.bootCount(this));
            stopService(new Intent(this,LogFocusService.class));LogFocusService.cancelCompletedReminder(this,id);MisterWindWidgetUpdater.updateAll(this);
            Event saved=id>0?database.getEvent(id):null;if(saved!=null)timelineDate=TimeKit.dateOf(saved.startAt);
            else if(session.checkinTypeId>0)timelineDate=TimeKit.dateOf(session.startedAt);
            calendarMode=CalendarViewport.Mode.THREE_DAYS;visualMonth=timelineDate.withDayOfMonth(1);refreshLogPanel();selectTab(1);toast(id<0?"已完成打卡 · 已保存专注时段":"已完成 · 已记录实际专注起止时间");
        }catch(Exception error){toast("保存失败，计时仍在继续："+error.getMessage());}
    }

    private MstwdDatabase database;
    private SyncCoordinator desktopSync;
    private final Runnable syncTicker = this::tickDesktopSync;
    private boolean desktopSyncRefreshPending;

    private void tickDesktopSync() {
        if (desktopSyncRefreshPending && timelineDragCapture == null
                && !anyTimelineGestureActive()) {
            desktopSyncRefreshPending = false;
            renderActiveTab();
        }
        if (desktopSync != null && desktopSync.configured()) desktopSync.sync((success,changed,message) -> {
            if (success && !isFinishing() && !isDestroyed()) {
                MisterWindWidgetUpdater.updateAll(this);
                if (changed) desktopSyncRefreshPending = true;
            }
        });
        focusHandler.postDelayed(syncTicker, 15000);
    }

    private void showDesktopConnectionDialog() {
        Dialog dialog = baseDialog();
        LinearLayout body = dialogBody();
        body.addView(dialogTitle("连接网页 / Windows"));
        body.addView(UiKit.text(this,"网页同步：在浏览器打开你的日程网站，创建同步空间，从“连接手机”复制网址与配对密钥。Windows 局域网同步：手机和电脑连接同一 Wi-Fi，填写电脑显示的地址与配对码。同步 Todo、日程和专注时段。",13,UiKit.MUTED,Typeface.NORMAL),matchWrapWithTop(8));
        EditText address = singleLineInput("网页网址或电脑地址，如 https://你的日程网址");
        EditText key = singleLineInput("网页密钥或电脑配对码");
        address.setText(desktopSync.address()); key.setText(desktopSync.pairingKey());
        body.addView(address,matchWrapWithTop(12));body.addView(key,matchWrapWithTop(8));
        TextView status = UiKit.text(this,"离线改动会保留，应用打开时每 15 秒自动同步。",12,UiKit.MUTED,Typeface.NORMAL);
        body.addView(status,matchWrapWithTop(8));
        body.addView(actionButton("保存并同步",v -> {
            try {
                desktopSync.configure(address.getText().toString(),key.getText().toString());
                status.setText("正在连接同步服务…");
                desktopSync.sync((success,changed,message) -> {
                    status.setText(message);
                    if (success && !isFinishing() && !isDestroyed()) {MisterWindWidgetUpdater.updateAll(this);renderActiveTab();}
                });
            } catch (Exception error) {status.setText(error.getMessage());}
        }),matchWrapWithTop(12));
        if (desktopSync.configured()) body.addView(subtleButton("断开同步连接",v -> {desktopSync.disconnect();dialog.dismiss();}),matchWrapWithTop(6));
        finishDialog(dialog,body);
    }
    private SecureVault vault;
    private FrameLayout appRoot;
    private LinearLayout content;
    private LinearLayout bottomNav;
    private ScrollView mainScrollView;
    private FrameLayout timelineInboxHost;
    private LinearLayout timelineInboxSheet;
    private View timelineSnackbar;
    private View timelineDragCapture;
    private boolean timelineInboxExpanded;
    private final List<LinearLayout> navButtons = new ArrayList<>();
    private final List<JournalIconView> navIcons = new ArrayList<>();
    private final List<TextView> navLabels = new ArrayList<>();
    private int activeTab = 0;
    private LocalDate timelineDate = LocalDate.now();
    private int timelineScaleMinutes = 30;
    private LocalDate visualMonth = LocalDate.now().withDayOfMonth(1);
    private long selectedCheckinTypeId = 0;
    private String selectedCheckinImagePath;
    private TextView pendingImageLabel;
    private String selectedQuickNoteImagePath;
    private TextView quickNoteAttachmentLabel;
    private EditText quickNoteInput;
    private LinearLayout quickNotesList;
    private final Handler focusHandler = new Handler(Looper.getMainLooper());
    private final Runnable focusTicker = this::tickFocusTimer;
    private final Runnable dayTicker = () -> {
        // Browsing context and unfinished tasks stay on their chosen dates at midnight.
        MisterWindWidgetUpdater.updateAll(this);
        renderActiveTab();
        scheduleDayRefresh();
    };

    private void scheduleDayRefresh() {
        focusHandler.removeCallbacks(dayTicker);
        long nextDay = TimeKit.startOfDay(LocalDate.now().plusDays(1));
        focusHandler.postDelayed(dayTicker, Math.max(1000, nextDay - TimeKit.now() + 1000));
    }
    private TextView focusTimeView;
    private TextView focusStatusView;
    private Button focusPrimaryButton;
    private View focusProgressFill;
    private boolean homeReviewMode;
    private boolean homeCompletedExpanded;

    private interface DatePicked {
        void onPicked(LocalDate date);
    }

    private interface TimePicked {
        void onPicked(LocalTime time);
    }

    private interface ReminderPicked {
        void onPicked(int minutes);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        logMode=getSharedPreferences("log_mode",MODE_PRIVATE).getBoolean("enabled",false) || getIntent().getBooleanExtra("open_log",false);
        getSharedPreferences("log_mode",MODE_PRIVATE).edit().putBoolean("enabled",logMode).apply();
        UiKit.setLogMode(logMode);
        setTheme(logMode?R.style.AppThemeLog:R.style.AppTheme);
        database = new MstwdDatabase(this);
        desktopSync = new SyncCoordinator(this);
        migrateLegacyFocusPreferences();
        vault = new SecureVault();
        requestNotificationPermission();
        setWindowColors();
        setContentView(buildMainView());
        if(savedInstanceState!=null){
            try { calendarMode=CalendarViewport.Mode.valueOf(savedInstanceState.getString("calendar_mode","THREE_DAYS")); } catch(Exception ignored) {}
            calendarMinute=savedInstanceState.getInt("calendar_minute",8*60);
            try {timelineDate=LocalDate.parse(savedInstanceState.getString("calendar_date",LocalDate.now().toString()));visualMonth=LocalDate.parse(savedInstanceState.getString("calendar_month",timelineDate.withDayOfMonth(1).toString()));}catch(Exception ignored){}
            timelineScaleMinutes=savedInstanceState.getInt("calendar_scale",30);
        }
        selectTab(savedInstanceState==null?(getIntent().getBooleanExtra("open_log",false)?1:0):savedInstanceState.getInt("active_tab",0));
    }

    @Override protected void onSaveInstanceState(Bundle state){
        if(calendarScreen!=null) {calendarMinute=calendarScreen.currentMinutePosition();timelineScaleMinutes=calendarScreen.currentScale();}
        state.putInt("active_tab",activeTab);state.putString("calendar_mode",calendarMode.name());state.putInt("calendar_minute",calendarMinute);
        state.putString("calendar_date",timelineDate.toString());state.putString("calendar_month",visualMonth.toString());
        state.putInt("calendar_scale",timelineScaleMinutes);super.onSaveInstanceState(state);
    }

    @Override
    protected void onResume() {
        super.onResume();
        MisterWindWidgetUpdater.updateAll(this);
        scheduleDayRefresh();
        focusHandler.removeCallbacks(syncTicker);
        focusHandler.post(syncTicker);
        refreshLogPanel();
        focusHandler.removeCallbacks(logTicker);focusHandler.post(logTicker);
        if(database.getLogSession()!=null)try{LogFocusService.ensureRunning(this);}catch(Exception error){toast("后台计时服务未启动，请保持应用打开："+error.getMessage());}
        reconcileFinishedFocus();
        if (content != null) {
            renderActiveTab();
        }
    }

    @Override
    protected void onPause() {
        focusHandler.removeCallbacks(focusTicker);
        focusHandler.removeCallbacks(dayTicker);
        focusHandler.removeCallbacks(logTicker);
        focusHandler.removeCallbacks(syncTicker);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        focusHandler.removeCallbacks(focusTicker);
        focusHandler.removeCallbacks(dayTicker);
        focusHandler.removeCallbacks(logTicker);
        focusHandler.removeCallbacks(syncTicker);
        super.onDestroy();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);setIntent(intent);
        if(intent.getBooleanExtra("open_log",false)){if(!logMode)changeLogMode(true);selectTab(1);}
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_CHECKIN_IMAGE && resultCode == RESULT_OK && data != null && data.getData() != null) {
            try {
                selectedCheckinImagePath = copyCheckinImage(data.getData());
                if (pendingImageLabel != null) {
                    pendingImageLabel.setText("已选择图片 📸");
                }
            } catch (Exception exception) {
                toast("图片保存失败：" + exception.getMessage());
            }
        } else if (requestCode == REQUEST_QUICK_NOTE_IMAGE && resultCode == RESULT_OK && data != null && data.getData() != null) {
            try {
                if (notBlank(selectedQuickNoteImagePath)) {
                    //noinspection ResultOfMethodCallIgnored
                    new File(selectedQuickNoteImagePath).delete();
                }
                selectedQuickNoteImagePath = copyQuickNoteImage(data.getData());
                if (quickNoteAttachmentLabel != null) {
                    quickNoteAttachmentLabel.setText("已附加图片 · 点击发送保存");
                    quickNoteAttachmentLabel.setTextColor(UiKit.SAGE);
                }
            } catch (Exception exception) {
                toast("图片保存失败：" + exception.getMessage());
            }
        }
    }

    private View buildMainView() {
        FrameLayout frame = new FrameLayout(this);
        appRoot = frame;
        frame.setBackgroundColor(UiKit.PAPER);
        frame.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
        frame.setOnApplyWindowInsetsListener((view, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets safe = insets.getInsets(android.view.WindowInsets.Type.systemBars()
                        | android.view.WindowInsets.Type.displayCutout());
                view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            } else {
                view.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                        insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            }
            return insets;
        });

        LinearLayout root = UiKit.vertical(this);root.setLayoutTransition(null);
        root.setBackgroundColor(UiKit.PAPER);
        root.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        LinearLayout modeBar=UiKit.horizontal(this);modeBar.setPadding(UiKit.dp(this,16),UiKit.dp(this,3),UiKit.dp(this,16),UiKit.dp(this,3));
        modeBar.addView(UiKit.text(this,logMode?"☾  LOG 模式":"☀  日程模式",15,UiKit.INK,Typeface.BOLD),new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1f));
        modeBar.addView(new LogModeSwitch(this,logMode,this::changeLogMode),new LinearLayout.LayoutParams(UiKit.dp(this,66),UiKit.dp(this,44)));
        root.addView(modeBar);
        logPanel=UiKit.vertical(this);logPanel.setPadding(UiKit.dp(this,16),UiKit.dp(this,6),UiKit.dp(this,16),UiKit.dp(this,8));
        logPanel.setBackgroundColor(UiKit.FILL);root.addView(logPanel);refreshLogPanel();
        ScrollView scrollView = new ScrollView(this);
        mainScrollView = scrollView;
        content = UiKit.vertical(this);
        content.setPadding(UiKit.dp(this, 16), UiKit.dp(this, 4), UiKit.dp(this, 16), UiKit.dp(this, 24));
        content.setBackground(new DotGridDrawable(getResources().getDisplayMetrics().density));
        scrollView.addView(content);
        FrameLayout pageHost = new FrameLayout(this);
        pageHost.addView(scrollView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        calendarHost = new FrameLayout(this); calendarHost.setVisibility(View.GONE);
        pageHost.addView(calendarHost, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(pageHost, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        bottomNav = UiKit.horizontal(this);
        bottomNav.setGravity(Gravity.CENTER);
        bottomNav.setPadding(UiKit.dp(this, 6), UiKit.dp(this, 5), UiKit.dp(this, 6), UiKit.dp(this, 8));
        bottomNav.setBackgroundColor(UiKit.SURFACE);
        bottomNav.setElevation(UiKit.dp(this, 10));
        addBottomTab("首页", JournalIconView.Icon.HOME, 0);
        addBottomTab("日历", JournalIconView.Icon.CALENDAR, 1);
        addCenterCreateButton();
        addBottomTab("小工具", JournalIconView.Icon.MORE, 2);
        addBottomTab("打卡", JournalIconView.Icon.CHECK, 3);
        root.addView(bottomNav, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        frame.addView(root);
        return frame;
    }

    private void addBottomTab(String label, JournalIconView.Icon iconType, int index) {
        LinearLayout item = UiKit.vertical(this);
        item.setGravity(Gravity.CENTER);
        item.setMinimumHeight(UiKit.dp(this, 58));
        item.setPadding(UiKit.dp(this, 2), UiKit.dp(this, 4), UiKit.dp(this, 2), UiKit.dp(this, 2));
        JournalIconView icon = new JournalIconView(this, iconType);
        icon.setContentDescription(label);
        item.addView(icon, new LinearLayout.LayoutParams(UiKit.dp(this, 25), UiKit.dp(this, 25)));
        TextView text = centerText(label, 10, UiKit.MUTED, Typeface.BOLD);
        item.addView(text, matchWrapWithTop(2));
        item.setOnClickListener(v -> selectTab(index));
        UiKit.makePressable(item);
        bottomNav.addView(item, compactWeight());
        navButtons.add(item);
        navIcons.add(icon);
        navLabels.add(text);
    }

    private void addCenterCreateButton() {
        FrameLayout holder = new FrameLayout(this);
        TextView circle = centerText("＋", 27, UiKit.SURFACE, Typeface.NORMAL);
        circle.setBackground(UiKit.background(UiKit.INK, 0, 28, this));
        circle.setElevation(UiKit.dp(this, 6));
        circle.setContentDescription("新建");
        circle.setOnClickListener(v -> {if(logMode)showLogFocusDialog(null);else showCreateSheet();});
        UiKit.makePressable(circle);
        FrameLayout.LayoutParams circleParams = new FrameLayout.LayoutParams(UiKit.dp(this, 52), UiKit.dp(this, 52),
                Gravity.CENTER);
        holder.addView(circle, circleParams);
        bottomNav.addView(holder, new LinearLayout.LayoutParams(0, UiKit.dp(this, 62), 1f));
    }

    private void selectTab(int index) {
        activeTab = index;
        for (int i = 0; i < navButtons.size(); i++) {
            int color = i == index ? UiKit.SAGE : UiKit.MUTED;
            navIcons.get(i).setColor(color);
            navLabels.get(i).setTextColor(color);
            navButtons.get(i).setBackgroundColor(Color.TRANSPARENT);
        }
        renderActiveTab();
    }

    private void renderActiveTab() {
        if(calendarScreen!=null) { calendarMinute=calendarScreen.currentMinutePosition(); timelineScaleMinutes=calendarScreen.currentScale(); }
        calendarHost.removeAllViews();calendarScreen=null;
        calendarHost.setVisibility(activeTab==1?View.VISIBLE:View.GONE);
        mainScrollView.setVisibility(activeTab==1?View.GONE:View.VISIBLE);
        removeTimelineOverlays();
        boolean timelineMode = activeTab == 1;
        content.setPadding(UiKit.dp(this, 12), UiKit.dp(this, 4), UiKit.dp(this, 12),
                UiKit.dp(this, timelineMode ? 102 : 24));
        content.removeAllViews();
        if (activeTab == 0) {
            renderHomeTab();
        } else if (activeTab == 1) {
            renderUnifiedCalendar();
        } else if (activeTab == 2) {
            renderToolsTab();
        } else if (activeTab == 3) {
            renderCheckinTab();
        } else {
            renderHomeTab();
        }
        if (!timelineMode) {
            mainScrollView.post(() -> mainScrollView.scrollTo(0, 0));
        }
        if (!timelineMode) UiKit.animateIn(content);
    }

    private void removeTimelineOverlays() {
        if (timelineInboxHost != null && timelineInboxHost.getParent() instanceof ViewGroup) {
            ((ViewGroup) timelineInboxHost.getParent()).removeView(timelineInboxHost);
        }
        timelineInboxHost = null;
        timelineInboxSheet = null;
        timelineInboxExpanded = false;
        removeTimelineDragCapture();
        if (timelineSnackbar != null && timelineSnackbar.getParent() instanceof ViewGroup) {
            ((ViewGroup) timelineSnackbar.getParent()).removeView(timelineSnackbar);
        }
        timelineSnackbar = null;
    }

    private void renderHomeTab() {
        List<Event> openTodos = database.getOpenTodos(100);
        List<Event> completedTodos = database.getCompletedTodos(100);
        LocalDate today = LocalDate.now();
        content.addView(journalTopBar(today));
        content.addView(homeWeekStrip(today), matchWrapWithTop(2));

        LinearLayout focusTabs = UiKit.horizontal(this);
        Button focusTab = journalTabButton("今日焦点", !homeReviewMode);
        focusTab.setOnClickListener(v -> {
            homeReviewMode = false;
            renderActiveTab();
        });
        Button reviewTab = journalTabButton("日记随笔", homeReviewMode);
        reviewTab.setOnClickListener(v -> {
            homeReviewMode = true;
            renderActiveTab();
        });
        focusTabs.addView(focusTab, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        focusTabs.addView(reviewTab, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        content.addView(focusTabs, matchWrapWithTop(10));
        content.addView(journalFocusCard(today), matchWrapWithTop(7));

        LinearLayout inbox = UiKit.vertical(this);
        inbox.setPadding(UiKit.dp(this, 15), UiKit.dp(this, 13), UiKit.dp(this, 15), UiKit.dp(this, 13));
        inbox.setBackground(UiKit.background(UiKit.SURFACE, UiKit.PAPER_DEEP, 18, this));
        inbox.setElevation(UiKit.dp(this, 2));
        LinearLayout inboxHead = UiKit.horizontal(this);
        JournalIconView inboxIcon = new JournalIconView(this, JournalIconView.Icon.INBOX);
        inboxIcon.setColor(UiKit.SEPIA);
        inboxHead.addView(inboxIcon, new LinearLayout.LayoutParams(UiKit.dp(this, 22), UiKit.dp(this, 22)));
        TextView inboxTitle = UiKit.text(this, "  收集箱", 15, UiKit.INK, Typeface.BOLD);
        inboxHead.addView(inboxTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView inboxCount = centerText(String.valueOf(openTodos.size()), 11, UiKit.SAGE, Typeface.BOLD);
        inboxCount.setBackground(UiKit.background(UiKit.SUCCESS_LIGHT, 0, 12, this));
        inboxHead.addView(inboxCount, new LinearLayout.LayoutParams(UiKit.dp(this, 32), UiKit.dp(this, 25)));
        inbox.addView(inboxHead);
        LinearLayout capture = UiKit.horizontal(this);
        EditText input = UiKit.input(this, "快速记下一件事…");
        input.setSingleLine(true);
        capture.addView(input, new LinearLayout.LayoutParams(0, UiKit.dp(this, 48), 1f));
        TextView send = centerText("↑", 18, UiKit.SURFACE, Typeface.BOLD);
        send.setBackground(UiKit.background(UiKit.INK, 0, 10, this));
        send.setContentDescription("加入收集箱");
        send.setOnClickListener(v -> {
            String value = input.getText().toString().trim();
            if (value.isEmpty()) {
                toast("先写下一件事");
                return;
            }
            database.createTodo(value, "");
            MisterWindWidgetUpdater.updateAll(this);
            renderActiveTab();
        });
        UiKit.makePressable(send);
        capture.addView(send, new LinearLayout.LayoutParams(UiKit.dp(this, 42), UiKit.dp(this, 42)));
        inbox.addView(capture, matchWrapWithTop(10));
        inbox.addView(UiKit.text(this, "这里与首页 Todo、时间轴收集箱使用同一份数据", 11,
                UiKit.MUTED, Typeface.NORMAL), matchWrapWithTop(5));
        content.addView(inbox, matchWrapWithTop(16));

        LinearLayout sectionHeader = UiKit.horizontal(this);
        sectionHeader.addView(UiKit.text(this, "进行中", 17, UiKit.INK, Typeface.BOLD),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        sectionHeader.addView(UiKit.text(this, openTodos.size() + " 项", 11, UiKit.MUTED, Typeface.BOLD));
        content.addView(sectionHeader, matchWrapWithTop(22));
        addCategorizedTodos(openTodos);

        LinearLayout completedHeader = UiKit.horizontal(this);
        completedHeader.setMinimumHeight(UiKit.dp(this, 48));
        completedHeader.addView(UiKit.text(this, "已完成 " + (homeCompletedExpanded ? "⌃" : "⌄"), 15,
                UiKit.SEPIA, Typeface.BOLD), new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        completedHeader.addView(UiKit.text(this, completedTodos.size() + "", 11, UiKit.MUTED, Typeface.BOLD));
        completedHeader.setOnClickListener(v -> {
            homeCompletedExpanded = !homeCompletedExpanded;
            renderActiveTab();
        });
        content.addView(completedHeader, matchWrapWithTop(14));
        if (homeCompletedExpanded) {
            for (Event todo : completedTodos) {
                content.addView(journalTodoRow(todo, true), matchWrapWithTop(4));
            }
        }
    }

    private View journalTopBar(LocalDate date) {
        LinearLayout bar = UiKit.horizontal(this);
        bar.setPadding(0, UiKit.dp(this, 8), 0, UiKit.dp(this, 4));
        View menu = journalIconButton(JournalIconView.Icon.MORE, "小工具", v -> showToolsSheet());
        bar.addView(menu, new LinearLayout.LayoutParams(UiKit.dp(this, 44), UiKit.dp(this, 44)));
        LinearLayout copy = UiKit.vertical(this);
        copy.setGravity(Gravity.CENTER);
        copy.addView(centerText(date.getMonthValue() + "月，今天", 19, UiKit.INK, Typeface.BOLD));
        copy.addView(centerText(weekdayText(date) + " · " + date.getDayOfMonth() + "日", 11,
                UiKit.SEPIA, Typeface.NORMAL));
        bar.addView(copy, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(journalIconButton(JournalIconView.Icon.SEARCH, "全局搜索", v -> showGlobalSearchDialog()),
                new LinearLayout.LayoutParams(UiKit.dp(this, 44), UiKit.dp(this, 44)));
        bar.addView(journalIconButton(JournalIconView.Icon.MORE, "更多", v -> showCreateSheet()),
                new LinearLayout.LayoutParams(UiKit.dp(this, 44), UiKit.dp(this, 44)));
        return bar;
    }

    private View journalPageTopBar(String title, String subtitle) {
        LinearLayout bar = UiKit.horizontal(this);
        bar.setPadding(UiKit.dp(this, 4), UiKit.dp(this, 10), 0, UiKit.dp(this, 8));
        LinearLayout copy = UiKit.vertical(this);
        copy.addView(UiKit.text(this, title, 24, UiKit.INK, Typeface.BOLD));
        copy.addView(UiKit.text(this, subtitle, 11, UiKit.SEPIA, Typeface.NORMAL));
        bar.addView(copy, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(journalIconButton(JournalIconView.Icon.SEARCH, "全局搜索", v -> showGlobalSearchDialog()),
                new LinearLayout.LayoutParams(UiKit.dp(this, 44), UiKit.dp(this, 44)));
        bar.addView(journalIconButton(JournalIconView.Icon.MORE, "更多", v -> showCreateSheet()),
                new LinearLayout.LayoutParams(UiKit.dp(this, 44), UiKit.dp(this, 44)));
        return bar;
    }

    private View journalIconButton(JournalIconView.Icon iconType, String description, View.OnClickListener listener) {
        FrameLayout button = new FrameLayout(this);
        button.setContentDescription(description);
        JournalIconView icon = new JournalIconView(this, iconType);
        icon.setColor(UiKit.SEPIA);
        button.addView(icon, new FrameLayout.LayoutParams(UiKit.dp(this, 23), UiKit.dp(this, 23), Gravity.CENTER));
        button.setOnClickListener(listener);
        UiKit.makePressable(button);
        return button;
    }

    private View homeWeekStrip(LocalDate selectedDate) {
        LinearLayout week = UiKit.horizontal(this);
        LocalDate monday = selectedDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        String[] labels = {"一", "二", "三", "四", "五", "六", "日"};
        for (int i = 0; i < 7; i++) {
            LocalDate day = monday.plusDays(i);
            LinearLayout cell = UiKit.vertical(this);
            cell.setGravity(Gravity.CENTER);
            cell.addView(centerText(labels[i], 10, UiKit.MUTED, Typeface.BOLD));
            TextView number = centerText(String.valueOf(day.getDayOfMonth()), 13,
                    day.equals(selectedDate) ? UiKit.SURFACE : UiKit.SEPIA, Typeface.BOLD);
            number.setBackground(UiKit.background(day.equals(selectedDate) ? UiKit.SAGE : Color.TRANSPARENT,
                    0, 20, this));
            cell.addView(number, new LinearLayout.LayoutParams(UiKit.dp(this, 40), UiKit.dp(this, 40)));
            if (!day.equals(selectedDate)) {
                cell.setOnClickListener(v -> {
                    timelineDate = day;
                    selectTab(1);
                });
            }
            week.addView(cell, compactWeight());
        }
        return week;
    }

    private Button journalTabButton(String text, boolean active) {
        Button button = UiKit.button(this, text, Color.TRANSPARENT, active ? UiKit.INK : UiKit.MUTED);
        button.setTextSize(13);
        button.setPadding(UiKit.dp(this, 8), UiKit.dp(this, 7), UiKit.dp(this, 8), UiKit.dp(this, 7));
        if (active) button.setBackground(UiKit.background(UiKit.SUCCESS_LIGHT, 0, 12, this));
        return button;
    }

    private View journalFocusCard(LocalDate date) {
        LinearLayout card = UiKit.vertical(this);
        card.setPadding(UiKit.dp(this, 17), UiKit.dp(this, 15), UiKit.dp(this, 17), UiKit.dp(this, 15));
        card.setBackground(UiKit.background(homeReviewMode && !logMode ? Color.rgb(238, 246, 239) : UiKit.SUCCESS_LIGHT,
                0, 20, this));
        LinearLayout header = UiKit.horizontal(this);
        header.addView(UiKit.text(this, homeReviewMode ? "日记随笔" : "今日焦点", 15,
                UiKit.INK, Typeface.BOLD), new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        JournalIconView star = new JournalIconView(this, JournalIconView.Icon.STAR);
        star.setColor(UiKit.SAGE);
        header.addView(star, new LinearLayout.LayoutParams(UiKit.dp(this, 22), UiKit.dp(this, 22)));
        card.addView(header);
        SharedPreferences preferences = getSharedPreferences("journal_home", MODE_PRIVATE);
        String key = (homeReviewMode ? "review_" : "focus_") + dateText(date);
        EditText editor = UiKit.input(this, homeReviewMode ? "写下今天的感受与复盘…" : "今天最想完成什么？");
        editor.setText(preferences.getString(key, ""));
        editor.setMinLines(homeReviewMode ? 3 : 1);
        editor.setBackgroundColor(Color.TRANSPARENT);
        editor.setTextSize(homeReviewMode ? 17 : 14);
        if (homeReviewMode) editor.setTypeface(Typeface.create("cursive", Typeface.NORMAL));
        editor.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                preferences.edit().putString(key, String.valueOf(s)).apply();
            }
            @Override public void afterTextChanged(Editable s) { }
        });
        card.addView(editor, matchWrapWithTop(8));
        return card;
    }

    private void addCategorizedTodos(List<Event> todos) {
        List<Tag> tags = database.getTags();
        int section = 1;
        for (Tag tag : tags) {
            List<Event> tagged = new ArrayList<>();
            for (Event todo : todos) if (todo.tagId == tag.id) tagged.add(todo);
            if (tagged.isEmpty()) continue;
            content.addView(categoryChip(section + ". " + tag.name, tag.color), matchWrapWithTop(15));
            for (Event todo : tagged) content.addView(journalTodoRow(todo, false), matchWrapWithTop(3));
            section++;
        }
        List<Event> ungrouped = new ArrayList<>();
        for (Event todo : todos) {
            boolean found = false;
            for (Tag tag : tags) if (todo.tagId == tag.id) { found = true; break; }
            if (!found) ungrouped.add(todo);
        }
        if (!ungrouped.isEmpty()) {
            content.addView(categoryChip(section + ". 默认", "#CFE7D4"), matchWrapWithTop(15));
            for (Event todo : ungrouped) content.addView(journalTodoRow(todo, false), matchWrapWithTop(3));
        }
        if (todos.isEmpty()) addEmpty("今天还没有 Todo，先轻轻写下一件事。");
    }

    private View categoryChip(String text, String color) {
        TextView chip = UiKit.text(this, "  " + text + "  ", 12, UiKit.INK, Typeface.BOLD);
        chip.setGravity(Gravity.CENTER);
        chip.setBackground(UiKit.background(lighten(parseColor(color)), 0, 12, this));
        return chip;
    }

    private View journalTodoRow(Event todo, boolean completed) {
        LinearLayout row = UiKit.horizontal(this);
        row.setMinimumHeight(UiKit.dp(this, 46));
        row.setPadding(UiKit.dp(this, 5), UiKit.dp(this, 3), UiKit.dp(this, 5), UiKit.dp(this, 3));
        TextView check = centerText(completed ? "✓" : "", 12, completed ? UiKit.SURFACE : UiKit.SAGE, Typeface.BOLD);
        check.setBackground(UiKit.background(completed ? UiKit.SAGE : Color.TRANSPARENT,
                completed ? 0 : UiKit.MUTED, 12, this));
        row.addView(check, new LinearLayout.LayoutParams(UiKit.dp(this, 23), UiKit.dp(this, 23)));
        LinearLayout copy = UiKit.vertical(this);
        TextView title = UiKit.text(this, todo.title, 14, completed ? UiKit.MUTED : UiKit.INK,
                Typeface.NORMAL);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        if (completed) title.setPaintFlags(title.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
        copy.addView(title);
        if (!completed && todo.startAt > 0 && todo.endAt > todo.startAt) {
            copy.addView(UiKit.text(this, "已排程 " + TimeKit.formatTime(todo.startAt) + " – " +
                    TimeKit.formatTime(todo.endAt), 10, UiKit.SAGE, Typeface.BOLD));
        }
        row.addView(copy, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (!completed) {
            check.setOnClickListener(v -> {
                check.setText("✓");
                check.setTextColor(UiKit.SURFACE);
                check.setBackground(UiKit.background(UiKit.SAGE, 0, 12, this));
                row.animate().translationX(-UiKit.dp(this, 46)).alpha(0f).setDuration(220).withEndAction(() -> {
                    database.setEventCompleted(todo.id, true);
                    MisterWindWidgetUpdater.updateAll(this);
                    renderActiveTab();
                }).start();
            });
        }
        row.setOnClickListener(v -> showTodoDialog(todo));
        attachDeletionGestures(row, () -> showTodoDialog(todo), () -> confirmDeleteEvent(todo));
        return row;
    }

    private String greetingText() {
        int hour = LocalTime.now().getHour();
        if (hour < 6) return "夜深了，也要给自己留一点余地";
        if (hour < 11) return "早上好，新的节奏已经开始";
        if (hour < 14) return "中午好，记得稍微休息一下";
        if (hour < 19) return "下午好，稳稳推进就很好";
        return "晚上好，收好今天的进度";
    }

    private void migrateLegacyFocusPreferences() {
        SharedPreferences legacy = getSharedPreferences("focus_timer", MODE_PRIVATE);
        if (!legacy.contains("duration_minutes")) return;
        FocusTimerState state = database.getFocusTimerState();
        state.running = legacy.getBoolean("running", false);
        state.endAt = legacy.getLong("end_at", 0);
        state.durationMinutes = legacy.getInt("duration_minutes", 25);
        state.remaining = legacy.getLong("remaining", state.durationMinutes * 60_000L);
        state.tagId = legacy.getLong("tag_id", database.getDefaultTagId());
        state.todoId = legacy.getLong("todo_id", 0);
        database.saveFocusTimerState(state);
        legacy.edit().clear().apply();
    }

    private View focusTimerCard() {
        focusHandler.removeCallbacks(focusTicker);
        FocusTimerState state = database.getFocusTimerState();
        int duration = state.durationMinutes;
        long tagId = state.tagId > 0 ? state.tagId : database.getDefaultTagId();
        long todoId = state.todoId;
        Tag focusTag = findTag(tagId);
        Event focusTodo = todoId > 0 ? database.getEvent(todoId) : null;

        LinearLayout panel = UiKit.vertical(this);
        panel.setPadding(UiKit.dp(this, 18), UiKit.dp(this, 16), UiKit.dp(this, 18), UiKit.dp(this, 16));
        panel.setBackground(UiKit.background(UiKit.PAPER_LIGHT, 0, 22, this));
        panel.setElevation(UiKit.dp(this, 3));

        LinearLayout top = UiKit.horizontal(this);
        TextView eyebrow = UiKit.text(this, "FOCUS  ·  " + duration + " MIN", 11, UiKit.SAGE, Typeface.BOLD);
        eyebrow.setLetterSpacing(0.12f);
        top.addView(eyebrow, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(subtleButton("设置", v -> showFocusSetupDialog()), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        panel.addView(top);

        focusTimeView = UiKit.text(this, formatFocusTime(focusRemainingMillis()), 46, UiKit.INK, Typeface.BOLD);
        focusTimeView.setGravity(Gravity.CENTER);
        focusTimeView.setLetterSpacing(0.03f);
        panel.addView(focusTimeView, matchWrapWithTop(8));

        String tagName = focusTag == null ? "默认" : focusTag.name;
        int tagColor = focusTag == null ? UiKit.SAGE : parseColor(focusTag.color);
        String todoName = focusTodo == null || focusTodo.completed ? "自由专注" : focusTodo.title;
        focusStatusView = centerText("●  " + tagName + "  ·  " + todoName, 13, tagColor, Typeface.BOLD);
        panel.addView(focusStatusView, matchWrapWithTop(2));

        FrameLayout progress = new FrameLayout(this);
        View track = new View(this);
        track.setBackground(UiKit.background(UiKit.FILL, 0, 3, this));
        progress.addView(track, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, 6)));
        focusProgressFill = new View(this);
        focusProgressFill.setPivotX(0f);
        focusProgressFill.setBackground(UiKit.gradient(tagColor, UiKit.SAGE, 3, this));
        progress.addView(focusProgressFill, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, 6)));
        panel.addView(progress, matchWrapWithTop(14));

        LinearLayout actions = UiKit.horizontal(this);
        boolean running = state.running;
        focusPrimaryButton = actionButton(running ? "暂停" : (focusRemainingMillis() <= 0 ? "再来一轮" : "开始专注"), v -> toggleFocusTimer());
        actions.addView(focusPrimaryButton, compactWeight());
        actions.addView(subtleButton("重置", v -> resetFocusTimer()), compactWeight());
        if (focusTodo != null && !focusTodo.completed) {
            actions.addView(subtleButton("完成 Todo", v -> completeFocusedTodo(focusTodo)), compactWeight());
        }
        panel.addView(actions, matchWrapWithTop(14));
        updateFocusTimerViews();
        if (running) {
            focusHandler.postDelayed(focusTicker, 250);
        }
        return panel;
    }

    private void showFocusSetupDialog() {
        Dialog dialog = baseDialog();
        LinearLayout body = dialogBody();
        body.addView(dialogTitle("设置专注计时"));
        body.addView(UiKit.text(this, "选择这段时间的 Tag，也可以关联一项 Todo。", 14, UiKit.MUTED, Typeface.NORMAL), wrapWithTop(5));

        FocusTimerState state = database.getFocusTimerState();
        Spinner tag = tagSpinner(state.tagId > 0 ? state.tagId : database.getDefaultTagId());
        body.addView(label("专注 Tag"), wrapWithTop(16));
        body.addView(tag, matchWrapWithTop(5));

        List<Event> todos = database.getOpenTodos(200);
        String[] todoNames = new String[todos.size() + 1];
        todoNames[0] = "不关联 Todo（自由专注）";
        int selectedTodo = 0;
        long currentTodoId = state.todoId;
        for (int i = 0; i < todos.size(); i++) {
            todoNames[i + 1] = todos.get(i).title + "  ·  " + nullToDefault(todos.get(i).tagName, "默认");
            if (todos.get(i).id == currentTodoId) selectedTodo = i + 1;
        }
        Spinner todo = spinner(todoNames);
        todo.setSelection(selectedTodo);
        body.addView(label("关联 Todo"), wrapWithTop(14));
        body.addView(todo, matchWrapWithTop(5));

        NumberPicker minutes = new NumberPicker(this);
        minutes.setMinValue(1);
        minutes.setMaxValue(240);
        minutes.setValue(Math.max(1, Math.min(240, state.durationMinutes)));
        minutes.setFormatter(value -> value + " 分钟");
        body.addView(label("专注时长（可自定义 1–240 分钟）"), wrapWithTop(14));
        LinearLayout presets = UiKit.horizontal(this);
        presets.addView(subtleButton("15 min", v -> minutes.setValue(15)), compactWeight());
        presets.addView(subtleButton("25 min", v -> minutes.setValue(25)), compactWeight());
        presets.addView(subtleButton("45 min", v -> minutes.setValue(45)), compactWeight());
        presets.addView(subtleButton("60 min", v -> minutes.setValue(60)), compactWeight());
        body.addView(presets, matchWrapWithTop(7));
        body.addView(minutes, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, 135)));

        body.addView(actionButton("保存专注设置", v -> {
            long todoId = todo.getSelectedItemPosition() <= 0 ? 0 : todos.get(todo.getSelectedItemPosition() - 1).id;
            int duration = minutes.getValue();
            state.running = false;
            state.endAt = 0;
            state.remaining = duration * 60_000L;
            state.durationMinutes = duration;
            state.tagId = selectedTagId(tag);
            state.todoId = todoId;
            database.saveFocusTimerState(state);
            FocusTimerScheduler.cancel(this);
            dialog.dismiss();
            renderActiveTab();
        }), matchWrapWithTop(14));
        finishDialog(dialog, body);
    }

    private Tag findTag(long id) {
        for (Tag tag : database.getTags()) {
            if (tag.id == id) return tag;
        }
        return null;
    }

    private long focusRemainingMillis() {
        FocusTimerState state = database.getFocusTimerState();
        if (state.running) {
            return Math.max(0, state.endAt - TimeKit.now());
        }
        long fallback = state.durationMinutes * 60_000L;
        return Math.max(0, state.remaining > 0 ? state.remaining : (state.remaining == 0 ? 0 : fallback));
    }

    private void toggleFocusTimer() {
        FocusTimerState state = database.getFocusTimerState();
        if (state.running) {
            long remaining = focusRemainingMillis();
            state.running = false;
            state.remaining = remaining;
            state.endAt = 0;
            database.saveFocusTimerState(state);
            FocusTimerScheduler.cancel(this);
            focusHandler.removeCallbacks(focusTicker);
        } else {
            long remaining = focusRemainingMillis();
            if (remaining <= 0) remaining = state.durationMinutes * 60_000L;
            state.running = true;
            state.remaining = remaining;
            state.endAt = TimeKit.now() + remaining;
            database.saveFocusTimerState(state);
            FocusTimerScheduler.schedule(this, state);
            focusHandler.removeCallbacks(focusTicker);
            focusHandler.post(focusTicker);
        }
        updateFocusTimerViews();
    }

    private void resetFocusTimer() {
        FocusTimerState state = database.getFocusTimerState();
        state.running = false;
        state.endAt = 0;
        state.remaining = state.durationMinutes * 60_000L;
        database.saveFocusTimerState(state);
        FocusTimerScheduler.cancel(this);
        focusHandler.removeCallbacks(focusTicker);
        updateFocusTimerViews();
    }

    private void tickFocusTimer() {
        FocusTimerState state = database.getFocusTimerState();
        if (!state.running) return;
        if (focusRemainingMillis() <= 0) {
            archiveFinishedFocus(state, true);
            updateFocusTimerViews();
            return;
        }
        updateFocusTimerViews();
        focusHandler.postDelayed(focusTicker, 1000);
    }

    private void reconcileFinishedFocus() {
        FocusTimerState state = database.getFocusTimerState();
        if (state.running && state.endAt > 0 && state.endAt <= TimeKit.now()) {
            archiveFinishedFocus(state, false);
        } else if (state.running) {
            FocusTimerScheduler.schedule(this, state);
        }
    }

    private void archiveFinishedFocus(FocusTimerState state, boolean showToast) {
        Event linkedTodo = state.todoId > 0 ? database.getEvent(state.todoId) : null;
        String archivedTitle;
        if (linkedTodo != null) {
            archivedTitle = linkedTodo.title;
            if (!linkedTodo.completed) {
                database.setEventCompleted(linkedTodo.id, true);
            }
        } else {
            archivedTitle = "专注 " + state.durationMinutes + " 分钟";
            long archivedId = database.createTodo(archivedTitle, "由专注计时自动归档", state.tagId > 0 ? state.tagId : database.getDefaultTagId());
            database.setEventCompleted(archivedId, true);
        }
        state.running = false;
        state.endAt = 0;
        state.remaining = 0;
        state.todoId = 0;
        database.saveFocusTimerState(state);
        FocusTimerScheduler.cancel(this);
        MisterWindWidgetUpdater.updateAll(this);
        if (showToast) toast("「" + archivedTitle + "」已归档到 Done ✓");
    }

    private void updateFocusTimerViews() {
        long remaining = focusRemainingMillis();
        if (focusTimeView != null) focusTimeView.setText(formatFocusTime(remaining));
        FocusTimerState state = database.getFocusTimerState();
        boolean running = state.running;
        if (focusPrimaryButton != null) {
            focusPrimaryButton.setText(running ? "暂停" : (remaining <= 0 ? "再来一轮" : "开始专注"));
        }
        if (focusProgressFill != null) {
            long total = Math.max(1, state.durationMinutes * 60_000L);
            focusProgressFill.animate().scaleX(Math.max(0f, Math.min(1f, remaining / (float) total)))
                    .setDuration(280).setInterpolator(new DecelerateInterpolator()).start();
        }
    }

    private String formatFocusTime(long millis) {
        long totalSeconds = (millis + 999) / 1000;
        return String.format(Locale.CHINA, "%02d:%02d", totalSeconds / 60, totalSeconds % 60);
    }

    private void completeFocusedTodo(Event todo) {
        database.setEventCompleted(todo.id, true);
        FocusTimerState state = database.getFocusTimerState();
        if (!state.running) state.todoId = 0;
        database.saveFocusTimerState(state);
        MisterWindWidgetUpdater.updateAll(this);
        toast("Todo 已完成 ✓");
        renderActiveTab();
    }

    private TimelineDayView.Listener calendarTimelineListener(){
        return new TimelineDayView.Listener() {
            @Override
            public void onTodoDropped(long todoId, long startAt, long endAt, boolean overlaps) {
                database.scheduleTodo(todoId, startAt, endAt);
                MisterWindWidgetUpdater.updateAll(MainActivity.this);
                renderActiveTab();
                content.postDelayed(() -> scrollTimelineTo(startAt), 120);
                showTimelineUndo(overlaps ? "已排程 · 当前时段存在重叠" : "任务已排入 " + TimeKit.formatTime(startAt), () -> {
                    database.unscheduleTodo(todoId);
                    MisterWindWidgetUpdater.updateAll(MainActivity.this);
                    renderActiveTab();
                });
            }

            @Override
            public void onTodoRangeChanged(Event event, long startAt, long endAt, boolean overlaps) {
                long previousStart = event.startAt;
                long previousEnd = event.endAt;
                database.updateTimelineOccurrenceRange(event.id, previousStart, previousEnd,
                        startAt, endAt, event.mode);
                MisterWindWidgetUpdater.updateAll(MainActivity.this);
                renderActiveTab();
                content.postDelayed(() -> scrollTimelineTo(startAt), 120);
                showTimelineUndo(overlaps ? "时间已调整 · 存在重叠" : "时间已调整", () -> {
                    database.updateTimelineOccurrenceRange(event.id, startAt, endAt,
                            previousStart, previousEnd, event.mode);
                    MisterWindWidgetUpdater.updateAll(MainActivity.this);
                    renderActiveTab();
                });
            }

            @Override
            public void onEventCompletionChanged(Event event, boolean completed) {
                if (event.isCheckin()) { showTimelineCheckinActions(event); return; }
                database.setEventCompleted(event.id, completed);
                MisterWindWidgetUpdater.updateAll(MainActivity.this);
                renderActiveTab();
                content.postDelayed(() -> scrollTimelineTo(event.startAt), 120);
            }

            @Override
            public void onEventSelected(Event event) {
                if (event.isCheckin()) {if(logMode)showLogFocusDialog(event);else showTimelineCheckinActions(event);}
                else if(logMode && !event.completed)showLogFocusDialog(database.getEvent(event.id));
                else showTimelineEventDialog(database.getEvent(event.id));
            }

            @Override
            public void onEventDeleteRequested(Event event) {
                if (event.isCheckin()) confirmDeleteCheckinType(database.getCheckinType(event.checkinTypeId));
                else confirmDeleteEvent(event);
            }
        };
    }

    private String weekdayText(LocalDate date) {
        String[] weekdays = {"周一", "周二", "周三", "周四", "周五", "周六", "周日"};
        return weekdays[date.getDayOfWeek().getValue() - 1];
    }

    private void showTimelineInboxSheet(List<Event> inboxTodos) {
        if (appRoot == null) return;
        int sheetHeight = Math.min(UiKit.dp(this, 420),
                (int) (getResources().getDisplayMetrics().heightPixels * 0.56f));
        LinearLayout sheet = UiKit.vertical(this);
        timelineInboxSheet = sheet;
        sheet.setPadding(UiKit.dp(this, 14), UiKit.dp(this, 8), UiKit.dp(this, 14), UiKit.dp(this, 12));
        sheet.setBackground(UiKit.background(UiKit.SURFACE, UiKit.PAPER_DEEP, 25, this));
        sheet.setElevation(UiKit.dp(this, 12));

        LinearLayout header = UiKit.horizontal(this);
        header.setMinimumHeight(UiKit.dp(this, 64));
        JournalIconView inboxIcon = new JournalIconView(this, JournalIconView.Icon.INBOX);
        inboxIcon.setColor(UiKit.SEPIA);
        header.addView(inboxIcon, new LinearLayout.LayoutParams(UiKit.dp(this, 24), UiKit.dp(this, 24)));
        TextView title = UiKit.text(this, "  收集箱", 16, UiKit.INK, Typeface.BOLD);
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView count = centerText(String.valueOf(inboxTodos.size()), 11, UiKit.SAGE, Typeface.BOLD);
        count.setBackground(UiKit.background(UiKit.SUCCESS_LIGHT, 0, 12, this));
        header.addView(count, new LinearLayout.LayoutParams(UiKit.dp(this, 32), UiKit.dp(this, 26)));
        TextView arrow = centerText("⌃", 17, UiKit.SEPIA, Typeface.BOLD);
        arrow.setTag("timeline-sheet-arrow");
        header.addView(arrow, new LinearLayout.LayoutParams(UiKit.dp(this, 44), UiKit.dp(this, 44)));
        header.setContentDescription("上下拖动或点击以展开、收起收集箱");
        header.setOnClickListener(v -> setTimelineInboxExpanded(!timelineInboxExpanded, true));
        attachTimelineSheetDrag(header);
        sheet.addView(header);

        TextView guide = UiKit.text(this, "长按任务拖到时间线 · 自动吸附正点/半点 · 吸附时轻振", 11,
                UiKit.SEPIA, Typeface.NORMAL);
        sheet.addView(guide);

        LinearLayout quickCapture = UiKit.horizontal(this);
        EditText inboxInput = UiKit.input(this, "快速记录一件事…");
        inboxInput.setSingleLine(true);
        quickCapture.addView(inboxInput, new LinearLayout.LayoutParams(0, UiKit.dp(this, 48), 1f));
        Button addInbox = actionButton("＋", v -> {
            String value = inboxInput.getText().toString().trim();
            if (value.isEmpty()) {
                toast("先写下一件事");
                return;
            }
            database.createTodo(value, "");
            MisterWindWidgetUpdater.updateAll(this);
            renderActiveTab();
            if (timelineInboxSheet != null) {
                timelineInboxSheet.postDelayed(() -> setTimelineInboxExpanded(true, true), 120);
            }
        });
        addInbox.setContentDescription("加入收集箱");
        quickCapture.addView(addInbox, new LinearLayout.LayoutParams(UiKit.dp(this, 48), UiKit.dp(this, 48)));
        sheet.addView(quickCapture, matchWrapWithTop(8));

        ScrollView taskScroll = new ScrollView(this);
        taskScroll.setVerticalScrollBarEnabled(false);
        LinearLayout taskList = UiKit.vertical(this);
        if (inboxTodos.isEmpty()) {
            TextView empty = UiKit.text(this, "收集箱已经清空，可以安心推进今天。", 13,
                    UiKit.MUTED, Typeface.NORMAL);
            empty.setPadding(UiKit.dp(this, 8), UiKit.dp(this, 14), UiKit.dp(this, 8), UiKit.dp(this, 14));
            taskList.addView(empty);
        } else {
            for (Event todo : inboxTodos) {
                taskList.addView(timelineInboxRow(todo), matchWrapWithTop(7));
            }
        }
        taskScroll.addView(taskList);
        sheet.addView(taskScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        FrameLayout host = new FrameLayout(this);
        timelineInboxHost = host;
        host.setClipChildren(true);
        host.setClipToPadding(true);
        host.addView(sheet, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, sheetHeight,
                Gravity.BOTTOM);
        params.setMargins(UiKit.dp(this, 12), 0, UiKit.dp(this, 12), UiKit.dp(this, 68));
        appRoot.addView(host, params);
        sheet.post(() -> {
            if (bottomNav != null && host.getLayoutParams() instanceof FrameLayout.LayoutParams) {
                FrameLayout.LayoutParams layout = (FrameLayout.LayoutParams) host.getLayoutParams();
                layout.bottomMargin = bottomNav.getHeight(); host.setLayoutParams(layout);
            }
            setTimelineInboxExpanded(false, false);
        });
    }

    private void setTimelineInboxExpanded(boolean expanded, boolean animate) {
        if (timelineInboxSheet == null) return;
        timelineInboxExpanded = expanded;
        int collapsedHeight = UiKit.dp(this, 68);
        float translation = expanded ? 0 : Math.max(0, timelineInboxSheet.getHeight() - collapsedHeight);
        TextView arrow = timelineInboxSheet.findViewWithTag("timeline-sheet-arrow");
        if (arrow != null) arrow.setText(expanded ? "⌄" : "⌃");
        if (animate) {
            timelineInboxSheet.animate().translationY(translation).setDuration(240)
                    .setInterpolator(new DecelerateInterpolator(1.5f)).start();
        } else {
            timelineInboxSheet.setTranslationY(translation);
        }
    }

    private void attachTimelineSheetDrag(View header) {
        final float[] downY = new float[1];
        final float[] startTranslation = new float[1];
        final boolean[] moved = new boolean[1];
        header.setOnTouchListener((v, event) -> {
            if (timelineInboxSheet == null) return false;
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                downY[0] = event.getRawY();
                startTranslation[0] = timelineInboxSheet.getTranslationY();
                moved[0] = false;
                timelineInboxSheet.animate().cancel();
                return true;
            }
            if (event.getActionMasked() == MotionEvent.ACTION_MOVE) {
                float distance = event.getRawY() - downY[0];
                if (Math.abs(distance) > UiKit.dp(this, 5)) moved[0] = true;
                float max = Math.max(0, timelineInboxSheet.getHeight() - UiKit.dp(this, 68));
                timelineInboxSheet.setTranslationY(Math.max(0, Math.min(max, startTranslation[0] + distance)));
                return true;
            }
            if (event.getActionMasked() == MotionEvent.ACTION_UP ||
                    event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                if (!moved[0] && event.getActionMasked() == MotionEvent.ACTION_UP) {
                    v.performClick();
                } else {
                    float max = Math.max(1, timelineInboxSheet.getHeight() - UiKit.dp(this, 68));
                    boolean expand = timelineInboxSheet.getTranslationY() < max * 0.52f;
                    v.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
                    setTimelineInboxExpanded(expand, true);
                }
                return true;
            }
            return true;
        });
    }

    private View timelineInboxRow(Event todo) {
        LinearLayout row = UiKit.horizontal(this);
        row.setPadding(UiKit.dp(this, 11), UiKit.dp(this, 9), UiKit.dp(this, 9), UiKit.dp(this, 9));
        row.setBackground(UiKit.background(lighten(parseColor(todo.tagColor)), UiKit.PAPER_DEEP, 13, this));
        JournalIconView grip = new JournalIconView(this, JournalIconView.Icon.GRIP);
        grip.setColor(UiKit.MUTED);
        grip.setContentDescription("长按拖动 " + todo.title);
        row.addView(grip, new LinearLayout.LayoutParams(UiKit.dp(this, 44), UiKit.dp(this, 44)));
        LinearLayout copy = UiKit.vertical(this);
        TextView title = UiKit.text(this, todo.title, 14, UiKit.INK, Typeface.BOLD);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        long overdue = todo.overdueDays(LocalDate.now());
        if (overdue > 0) title.setTextColor(UiKit.RUST);
        copy.addView(title);
        String meta = todo.isScheduledTodo()
                ? "已排程 " + TimeKit.formatTime(todo.startAt) + " – " + TimeKit.formatTime(todo.endAt) + " · 可重新拖动"
                : nullToDefault(todo.tagName, "默认") + " · 拖到具体时间";
        if (overdue > 0) meta += " · 逾期" + overdue + "天";
        copy.addView(UiKit.text(this, meta, 11, overdue > 0 ? UiKit.RUST : todo.isScheduledTodo() ? UiKit.SAGE : UiKit.MUTED,
                todo.isScheduledTodo() ? Typeface.BOLD : Typeface.NORMAL));
        row.addView(copy, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button schedule = subtleButton(todo.isScheduledTodo() ? "改时间" : "安排", v -> showScheduleTodoDialog(todo));
        schedule.setTextSize(11);
        row.addView(schedule, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        View.OnLongClickListener startDrag = v -> {
            if (calendarScreen != null && calendarMode != CalendarViewport.Mode.THREE_DAYS && calendarMode != CalendarViewport.Mode.DAY) {
                toast("切到三天或日视图可拖动排程，也可以点“安排”选择时间"); return true;
            }
            ClipData data = ClipData.newPlainText("todoId", String.valueOf(todo.id));
            v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
            showTimelineDragCapture();
            // A full opaque row hides the snapped preview directly under the finger.
            View.DragShadowBuilder shadow = new View.DragShadowBuilder(v) {
                @Override
                public void onProvideShadowMetrics(android.graphics.Point size, android.graphics.Point touch) {
                    int side = UiKit.dp(MainActivity.this, 28);
                    size.set(side, side);
                    touch.set(side / 2, side / 2);
                }

                @Override
                public void onDrawShadow(android.graphics.Canvas canvas) {
                    Paint marker = new Paint(Paint.ANTI_ALIAS_FLAG);
                    marker.setColor(0x99237A46);
                    float center = UiKit.dp(MainActivity.this, 14);
                    canvas.drawCircle(center, center, UiKit.dp(MainActivity.this, 6), marker);
                }
            };
            boolean started = v.startDragAndDrop(data, shadow, todo, 0);
            if (!started) removeTimelineDragCapture();
            if (started && calendarScreen != null) {
                setTimelineInboxExpanded(false, true);
                toast("继续按住，拖到时间线；绿色预览出现后松手");
            }
            return started;
        };
        grip.setOnLongClickListener(startDrag);
        row.setOnLongClickListener(startDrag);
        row.setOnClickListener(v -> showTodoDialog(todo));
        attachDeletionGestures(row, () -> showTodoDialog(todo), () -> confirmDeleteEvent(todo));
        return row;
    }

    private void showTimelineDragCapture() {
        removeTimelineDragCapture();
        if (appRoot == null) return;
        if (calendarScreen != null) calendarScreen.prepareForTaskDrag();
        final List<TimelineDayView> targets = calendarScreen != null ? calendarScreen.visibleTimelines() : new ArrayList<>();
        if (targets.isEmpty()) { toast("先切换到三天或日视图，再拖动任务排程"); return; }
        View capture = new View(this) {
            @Override
            protected void onDraw(android.graphics.Canvas canvas) {
                super.onDraw(canvas);
                boolean drawing=false;for(TimelineDayView target:targets)drawing |= target.drawExternalDragPreview(canvas,this);
                if(drawing)postInvalidateOnAnimation();
            }
        };
        timelineDragCapture = capture;
        capture.setContentDescription("时间轴拖放捕获层");
        capture.setBackgroundColor(Color.TRANSPARENT);
        capture.setElevation(UiKit.dp(this, 40));
        capture.setOnDragListener((view, event) -> {
            boolean handled=false;for(TimelineDayView target:targets)handled |= target.handleExternalDrag(event,view);
            view.invalidate();
            if (event.getAction() == android.view.DragEvent.ACTION_DRAG_ENDED) {
                view.post(this::removeTimelineDragCapture);
            }
            return handled;
        });
        appRoot.addView(capture, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void removeTimelineDragCapture() {
        if (timelineDragCapture != null && timelineDragCapture.getParent() instanceof ViewGroup) {
            ((ViewGroup) timelineDragCapture.getParent()).removeView(timelineDragCapture);
        }
        timelineDragCapture = null;
    }

    private void showTimelineEventDialog(Event event) {
        if (event == null) return;
        Dialog dialog = baseDialog();
        LinearLayout body = dialogBody();
        View grabber = new View(this);
        grabber.setBackground(UiKit.background(UiKit.PAPER_DEEP, 0, 4, this));
        LinearLayout.LayoutParams grabberParams = new LinearLayout.LayoutParams(UiKit.dp(this, 46), UiKit.dp(this, 5));
        grabberParams.gravity = Gravity.CENTER_HORIZONTAL;
        body.addView(grabber, grabberParams);

        LinearLayout heading = UiKit.horizontal(this);
        heading.addView(dialogTitle("任务详情"), new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button close = subtleButton("×", v -> dialog.dismiss());
        close.setContentDescription("关闭任务详情");
        heading.addView(close, new LinearLayout.LayoutParams(UiKit.dp(this, 44), UiKit.dp(this, 44)));
        body.addView(heading, matchWrapWithTop(8));
        TextView eventTitle = UiKit.text(this, event.title, 17,
                event.completed ? UiKit.MUTED : UiKit.INK, Typeface.BOLD);
        if (event.completed) {
            eventTitle.setPaintFlags(eventTitle.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
        }
        body.addView(eventTitle, matchWrapWithTop(4));
        body.addView(tagChip(event.tagName, event.tagColor), wrapWithTop(7));
        if(logMode && !event.completed)body.addView(actionButton("开始专注",v->{dialog.dismiss();showLogFocusDialog(event);}),matchWrapWithTop(8));
        if(event.focusStartAt>0) body.addView(UiKit.text(this,"实际专注："+TimeKit.formatDate(event.focusStartAt)+" · "+event.focusTimeRange()+"\n累计 "+LogSession.formatDuration(event.focusDurationMs),13,UiKit.SAGE,Typeface.BOLD),matchWrapWithTop(8));

        CheckBox completedToggle = new CheckBox(this);
        completedToggle.setText(event.completed ? "已完成（取消勾选可恢复）" : "标记为已完成");
        completedToggle.setTextColor(event.completed ? UiKit.MUTED : UiKit.INK);
        completedToggle.setChecked(event.completed);
        completedToggle.setPadding(0, UiKit.dp(this, 7), 0, UiKit.dp(this, 3));
        completedToggle.setOnCheckedChangeListener((button, checked) -> {
            database.setEventCompleted(event.id, checked);
            MisterWindWidgetUpdater.updateAll(this);
            dialog.dismiss();
            renderActiveTab();
            content.postDelayed(() -> scrollTimelineTo(event.startAt), 120);
        });
        body.addView(completedToggle, matchWrapWithTop(8));

        LinearLayout firstRow = UiKit.horizontal(this);
        firstRow.addView(timelineDetailField("日期", TimeKit.formatDate(event.startAt)), compactWeight());
        firstRow.addView(timelineDetailField("时间", event.allDay ? "全天" : TimeKit.formatTime(event.startAt) + " – " + TimeKit.formatTime(event.endAt)), compactWeight());
        body.addView(firstRow, matchWrapWithTop(14));
        LinearLayout secondRow = UiKit.horizontal(this);
        secondRow.addView(timelineDetailField("时长", durationText(event.endAt - event.startAt)), compactWeight());
        secondRow.addView(timelineDetailField("提醒", event.hasReminder() ? reminderText(event.reminderOffsetMinutes) : "不提醒"), compactWeight());
        body.addView(secondRow, matchWrapWithTop(8));

        body.addView(label("备注"), wrapWithTop(14));
        TextView notes = UiKit.text(this, notBlank(event.notes) ? event.notes : "还没有写备注。", 14,
                notBlank(event.notes) ? UiKit.SEPIA : UiKit.MUTED, Typeface.NORMAL);
        notes.setPadding(UiKit.dp(this, 12), UiKit.dp(this, 10), UiKit.dp(this, 12), UiKit.dp(this, 10));
        notes.setBackground(UiKit.background(UiKit.FILL, 0, 14, this));
        body.addView(notes, matchWrapWithTop(5));

        LinearLayout actions = UiKit.horizontal(this);
        actions.addView(subtleButton("编辑", v -> {
            dialog.dismiss();
            if (event.isTodo()) showTodoDialog(event);
            else showScheduleDialog(event);
        }), compactWeight());
        actions.addView(actionButton("关闭", v -> dialog.dismiss()), compactWeight());
        body.addView(actions, matchWrapWithTop(14));
        if (event.isScheduledTodo()) {
            body.addView(subtleButton("退回收集箱", v -> {
                long previousStart = event.startAt;
                long previousEnd = event.endAt;
                database.unscheduleTodo(event.id);
                MisterWindWidgetUpdater.updateAll(this);
                dialog.dismiss();
                renderActiveTab();
                showTimelineUndo("任务已返回收集箱", () -> {
                    database.scheduleTodo(event.id, previousStart, previousEnd);
                    MisterWindWidgetUpdater.updateAll(this);
                    renderActiveTab();
                });
            }), matchWrapWithTop(8));
        }
        body.addView(subtleButton("删除", v -> confirmDeleteEvent(event, dialog::dismiss)), matchWrapWithTop(8));
        finishDialog(dialog, body);
        Window window = dialog.getWindow();
        if (window != null) window.setGravity(Gravity.BOTTOM);
    }

    private LinearLayout timelineDetailField(String title, String value) {
        LinearLayout field = UiKit.vertical(this);
        field.setPadding(UiKit.dp(this, 10), UiKit.dp(this, 9), UiKit.dp(this, 10), UiKit.dp(this, 9));
        field.setBackground(UiKit.background(UiKit.FILL, 0, 13, this));
        field.addView(UiKit.text(this, title, 10, UiKit.MUTED, Typeface.BOLD));
        TextView text = UiKit.text(this, value, 13, UiKit.INK, Typeface.BOLD);
        text.setSingleLine(true);
        text.setEllipsize(android.text.TextUtils.TruncateAt.END);
        field.addView(text, matchWrapWithTop(3));
        return field;
    }

    private String durationText(long millis) {
        long minutes = Math.max(0, millis / 60_000L);
        if (minutes < 60) return minutes + " 分钟";
        long hours = minutes / 60;
        long rest = minutes % 60;
        return rest == 0 ? hours + " 小时" : hours + " 小时 " + rest + " 分钟";
    }

    private void scrollTimelineTo(long startAt) {
        if (calendarScreen == null || startAt <= 0) return;
        LocalTime time = TimeKit.timeOf(startAt);
        calendarScreen.scrollToMinute(Math.max(0,time.getHour()*60+time.getMinute()-60), true);
    }

    private void showScheduleTodoDialog(Event todo) {
        Dialog dialog = baseDialog();
        LinearLayout body = dialogBody();
        body.addView(dialogTitle("安排到时间线"));
        body.addView(UiKit.text(this, todo.title, 15, UiKit.INK, Typeface.BOLD), matchWrapWithTop(8));
        body.addView(UiKit.text(this, dateText(timelineDate) + " · 自动吸附正点/半点", 12,
                UiKit.MUTED, Typeface.NORMAL), matchWrapWithTop(4));

        LocalTime initial = todo.isScheduledTodo() ? TimeKit.timeOf(todo.startAt)
                : (timelineDate.equals(LocalDate.now()) ? LocalTime.now() : LocalTime.of(9, 0));
        int snappedMinute = (initial.getMinute() / 30) * 30;
        LocalTime[] selectedTime = new LocalTime[]{LocalTime.of(initial.getHour(), snappedMinute)};
        Button time = subtleButton("开始：" + timeText(selectedTime[0]), v ->
                showTimePicker("选择开始时间", selectedTime[0], picked -> {
                    int minute = Math.round(picked.getMinute() / 30f) * 30;
                    if (minute == 60) {
                        selectedTime[0] = picked.plusHours(1).withMinute(0);
                    } else {
                        selectedTime[0] = picked.withMinute(minute);
                    }
                    ((Button) v).setText("开始：" + timeText(selectedTime[0]));
                }));
        body.addView(time, matchWrapWithTop(12));

        body.addView(label("持续时间"), wrapWithTop(12));
        NumberPicker duration = new NumberPicker(this);
        duration.setMinValue(1);
        duration.setMaxValue(16);
        int initialDuration = todo.isScheduledTodo()
                ? (int) Math.max(1, Math.min(16, Math.round((todo.endAt - todo.startAt) / 1_800_000f)))
                : 2;
        duration.setValue(initialDuration);
        duration.setFormatter(value -> value * 30 + " 分钟");
        body.addView(duration, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, 150)));
        body.addView(actionButton("添加到时间线", v -> {
            long startAt = TimeKit.toMillis(timelineDate, selectedTime[0]);
            long endAt = startAt + duration.getValue() * 30L * 60_000L;
            database.scheduleTodo(todo.id, startAt, endAt);
            MisterWindWidgetUpdater.updateAll(this);
            dialog.dismiss();
            renderActiveTab();
            content.postDelayed(() -> scrollTimelineTo(startAt), 120);
            showTimelineUndo("任务已排入 " + TimeKit.formatTime(startAt), () -> {
                database.unscheduleTodo(todo.id);
                MisterWindWidgetUpdater.updateAll(this);
                renderActiveTab();
            });
        }), matchWrapWithTop(10));
        finishDialog(dialog, body);
        Window window = dialog.getWindow();
        if (window != null) window.setGravity(Gravity.BOTTOM);
    }

    private void showTimelineUndo(String message, Runnable undo) {
        if (appRoot == null) return;
        if (timelineSnackbar != null && timelineSnackbar.getParent() instanceof ViewGroup) {
            ((ViewGroup) timelineSnackbar.getParent()).removeView(timelineSnackbar);
        }
        LinearLayout bar = UiKit.horizontal(this);
        timelineSnackbar = bar;
        bar.setPadding(UiKit.dp(this, 14), UiKit.dp(this, 10), UiKit.dp(this, 8), UiKit.dp(this, 10));
        bar.setBackground(UiKit.background(UiKit.INK, 0, 16, this));
        bar.setElevation(UiKit.dp(this, 8));
        bar.addView(UiKit.text(this, message, 13, UiKit.SURFACE, Typeface.BOLD),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button action = UiKit.button(this, "撤销", UiKit.INK, UiKit.SUCCESS_LIGHT);
        action.setOnClickListener(v -> {
            if (bar.getParent() instanceof ViewGroup) ((ViewGroup) bar.getParent()).removeView(bar);
            timelineSnackbar = null;
            undo.run();
        });
        bar.addView(action, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        params.setMargins(UiKit.dp(this, 18), 0, UiKit.dp(this, 18), UiKit.dp(this, activeTab == 1 ? 158 : 84));
        appRoot.addView(bar, params);
        bar.setAlpha(0f);
        bar.setTranslationY(UiKit.dp(this, 12));
        bar.animate().alpha(1f).translationY(0).setDuration(180).start();
        bar.postDelayed(() -> {
            if (bar.getParent() == appRoot) {
                bar.animate().alpha(0f).setDuration(160).withEndAction(() -> {
                    if (bar.getParent() == appRoot) appRoot.removeView(bar);
                    if (timelineSnackbar == bar) timelineSnackbar = null;
                }).start();
            }
        }, 6000);
    }

    private void showGlobalSearchDialog() {
        Dialog dialog = baseDialog();
        LinearLayout body = dialogBody();
        LinearLayout heading = UiKit.horizontal(this);
        heading.addView(dialogTitle("全局搜索"), new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button close = subtleButton("×", v -> dialog.dismiss());
        close.setContentDescription("关闭搜索");
        heading.addView(close, new LinearLayout.LayoutParams(UiKit.dp(this, 44), UiKit.dp(this, 44)));
        body.addView(heading);

        EditText query = UiKit.input(this, "搜索任务、日程、标签或备注…");
        query.setSingleLine(true);
        body.addView(query, matchWrapWithTop(10));
        LinearLayout results = UiKit.vertical(this);
        body.addView(results, matchWrapWithTop(10));

        List<Event> candidates = new ArrayList<>();
        addUniqueSearchEvents(candidates, database.getOpenTodos(300));
        addUniqueSearchEvents(candidates, database.getUpcomingSchedules(300));
        addUniqueSearchEvents(candidates, database.getCompletedTodos(100));
        renderGlobalSearchResults("", candidates, results, dialog);
        query.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                renderGlobalSearchResults(String.valueOf(s), candidates, results, dialog);
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        finishDialog(dialog, body);
        Window window = dialog.getWindow();
        if (window != null) window.setGravity(Gravity.BOTTOM);
        query.requestFocus();
    }

    private void addUniqueSearchEvents(List<Event> target, List<Event> source) {
        for (Event event : source) {
            boolean exists = false;
            for (Event current : target) {
                if (current.id == event.id) {
                    exists = true;
                    break;
                }
            }
            if (!exists) target.add(event);
        }
    }

    private void renderGlobalSearchResults(String rawQuery, List<Event> candidates, LinearLayout results,
                                           Dialog dialog) {
        results.removeAllViews();
        String query = rawQuery == null ? "" : rawQuery.trim().toLowerCase(Locale.CHINA);
        int shown = 0;
        for (Event event : candidates) {
            String haystack = (nullToEmpty(event.title) + " " + nullToEmpty(event.notes) + " " +
                    nullToEmpty(event.tagName)).toLowerCase(Locale.CHINA);
            if (!query.isEmpty() && !haystack.contains(query)) continue;
            LinearLayout row = UiKit.horizontal(this);
            row.setPadding(UiKit.dp(this, 12), UiKit.dp(this, 10), UiKit.dp(this, 12), UiKit.dp(this, 10));
            row.setBackground(UiKit.background(UiKit.FILL, 0, 14, this));
            LinearLayout copy = UiKit.vertical(this);
            TextView title = UiKit.text(this, event.title, 14, UiKit.INK, Typeface.BOLD);
            title.setSingleLine(true);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            copy.addView(title);
            String meta = event.startAt > 0 ? TimeKit.formatDateTime(event.startAt) : "收集箱";
            copy.addView(UiKit.text(this, meta + " · " + nullToDefault(event.tagName, "默认"), 11,
                    UiKit.MUTED, Typeface.NORMAL));
            row.addView(copy, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(centerText("›", 20, UiKit.SEPIA, Typeface.BOLD),
                    new LinearLayout.LayoutParams(UiKit.dp(this, 34), UiKit.dp(this, 44)));
            row.setOnClickListener(v -> {
                dialog.dismiss();
                if (event.startAt > 0) {
                    timelineDate = TimeKit.dateOf(event.startAt);
                    selectTab(1);
                    content.postDelayed(() -> scrollTimelineTo(event.startAt), 150);
                } else {
                    showTodoDialog(event);
                }
            });
            UiKit.makePressable(row);
            results.addView(row, matchWrapWithTop(shown == 0 ? 0 : 7));
            shown++;
            if (shown >= 20) break;
        }
        if (shown == 0) {
            TextView empty = UiKit.text(this, "没有找到相关内容。", 13, UiKit.MUTED, Typeface.NORMAL);
            empty.setPadding(UiKit.dp(this, 12), UiKit.dp(this, 16), UiKit.dp(this, 12), UiKit.dp(this, 16));
            results.addView(empty);
        }
    }

    private void renderUnifiedCalendar() {
        calendarScreen = new CalendarScreen(this, database, timelineDate, calendarMode,
                timelineScaleMinutes, calendarMinute, calendarTimelineListener(), new CalendarScreen.Listener() {
            @Override public void onContext(LocalDate date, CalendarViewport.Mode mode) {
                timelineDate=date;visualMonth=date.withDayOfMonth(1);calendarMode=mode;
            }
            @Override public void onSyncRequested() { showDesktopConnectionDialog(); }
        });
        calendarHost.addView(calendarScreen, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT));
        showTimelineInboxSheet(database.getInboxTodos(300));
    }

    private void renderToolsTab(){
        content.addView(journalPageTopBar("小工具","随手记、专注与常用收藏"));
        LinearLayout panel=card(false);
        panel.addView(actionButton("✎ 随手记",v->showQuickNotesDialog()),matchWrapWithTop(8));
        panel.addView(actionButton("◷ 开始 Log 专注",v->{if(!logMode)changeLogMode(true);showLogFocusDialog(null);}),matchWrapWithTop(8));
        panel.addView(actionButton("倒计时",v->showCountdownDialog(null)),matchWrapWithTop(8));
        panel.addView(subtleButton("分类标签",v->showTagDialog()),matchWrapWithTop(8));
        panel.addView(subtleButton("网页 / 电脑同步",v->showDesktopConnectionDialog()),matchWrapWithTop(8));
        content.addView(panel,matchWrapWithTop(10));
        if(!database.getCountdowns().isEmpty()){addSectionTitle("倒计时");for(Countdown countdown:database.getCountdowns())content.addView(countdownCard(countdown),matchWrapWithTop(8));}
        addSectionTitle("收藏夹");
        content.addView(actionButton("＋ 添加网址与账号",v->showBookmarkDialog()),matchWrapWithTop(8));
        for(Bookmark bookmark:database.getBookmarks())content.addView(bookmarkCard(bookmark),matchWrapWithTop(8));
    }

    private void renderCheckinTab() {
        content.addView(journalPageTopBar("打卡", "把小习惯留在每天"));
        List<CheckinType> types = database.getCheckinTypes();
        LinearLayout top = UiKit.horizontal(this);
        top.addView(actionButton("＋ 新建类型", v -> showCheckinTypeDialog(null)), compactWeight());
        if (!types.isEmpty()) {
            top.addView(subtleButton("编辑当前", v -> {
                CheckinType selected = selectedCheckinType();
                if (selected != null) {
                    showCheckinTypeDialog(selected);
                }
            }), compactWeight());
        }
        content.addView(top);

        if (types.isEmpty()) {
            addEmpty("还没有打卡类型，建立一个小习惯吧 (ง •̀_•́)ง");
            return;
        }
        if (selectedCheckinTypeId == 0 || selectedCheckinType() == null) {
            selectedCheckinTypeId = types.get(0).id;
        }
        Spinner spinner = spinner(checkinTypeNames(types));
        int selectedIndex = checkinTypeIndex(types, selectedCheckinTypeId);
        spinner.setSelection(Math.max(0, selectedIndex));
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < types.size() && selectedCheckinTypeId != types.get(position).id) {
                    selectedCheckinTypeId = types.get(position).id;
                    renderActiveTab();
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
        content.addView(spinner, matchWrapWithTop(10));

        CheckinType type = selectedCheckinType();
        if (type == null) {
            return;
        }
        LinearLayout detail = card(false);
        detail.addView(tagChip(type.tagName, type.tagColor));
        detail.addView(UiKit.text(this, type.name, 20, UiKit.INK, Typeface.BOLD));
        if (notBlank(type.description)) {
            detail.addView(UiKit.text(this, type.description, 14, UiKit.MUTED, Typeface.NORMAL));
        }
        detail.addView(UiKit.text(this, checkinConfigText(type), 13, UiKit.MUTED, Typeface.NORMAL), wrapWithTop(6));
        detail.addView(UiKit.text(this, type.scheduledMinute < 0 ? "时间线：全天任务"
                : "每日打卡时间：" + timeText(LocalTime.of(type.scheduledMinute / 60, type.scheduledMinute % 60)),
                13, UiKit.SAGE, Typeface.BOLD), wrapWithTop(6));
        detail.addView(actionButton("专注打卡",v->showCheckinFocusDialog(type)),matchWrapWithTop(10));
        detail.addView(actionButton("打卡 ✅", v -> showCheckinDialog(type)), matchWrapWithTop(10));
        detail.addView(subtleButton("删除打卡类型", v -> confirmDeleteCheckinType(type)), matchWrapWithTop(6));
        attachDeletionGestures(detail, () -> showCheckinTypeDialog(type), () -> confirmDeleteCheckinType(type));
        content.addView(detail, matchWrapWithTop(10));

        if (type.needsTextCounter) {
            addSectionTitle("文本计数 🔢");
            renderTextCounters(type);
        }

        addSectionTitle("照片墙 📸");
        renderPhotoWall(type.id);

        addSectionTitle("打卡记录");
        List<CheckinRecord> records = database.getCheckinsForType(type.id, 50);
        if (records.isEmpty()) {
            addEmpty("还没有记录，今天来一次吧 ✨");
        } else {
            for (CheckinRecord record : records) {
                content.addView(checkinRecordCard(record), matchWrapWithTop(10));
            }
        }
    }

    private void showToolsSheet() {
        Dialog dialog = baseDialog();
        LinearLayout body = dialogBody();
        body.addView(dialogTitle("小工具 🧰"));
        body.addView(actionButton("打开随手记  ✎", v -> {
            dialog.dismiss();
            showQuickNotesDialog();
        }), matchWrapWithTop(10));
        body.addView(actionButton("添加网址与账号 🔐", v -> showBookmarkDialog()), matchWrapWithTop(10));
        List<Bookmark> bookmarks = database.getBookmarks();
        if (bookmarks.isEmpty()) {
            TextView empty = UiKit.text(this, "收藏夹还空着，等一个常用网站入住 (・ω<)", 15, UiKit.MUTED, Typeface.NORMAL);
            empty.setPadding(UiKit.dp(this, 12), UiKit.dp(this, 14), UiKit.dp(this, 12), UiKit.dp(this, 14));
            empty.setBackground(UiKit.background(UiKit.PAPER_LIGHT, 0, 8, this));
            body.addView(empty, matchWrapWithTop(8));
        } else {
            for (Bookmark bookmark : bookmarks) {
                body.addView(bookmarkCard(bookmark), matchWrapWithTop(10));
            }
        }
        body.addView(UiKit.text(this, "随手记文字与图片、收藏夹数据都会保存在本地 mstwd 文件夹。", 12,
                UiKit.MUTED, Typeface.NORMAL), wrapWithTop(14));
        finishDialog(dialog, body);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setGravity(Gravity.BOTTOM);
        }
    }

    private void showCreateSheet() {
        Dialog dialog = baseDialog();
        LinearLayout body = dialogBody();
        LinearLayout heading = UiKit.horizontal(this);
        heading.addView(dialogTitle("新建与工具"), new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button close = subtleButton("×", v -> dialog.dismiss());
        heading.addView(close, new LinearLayout.LayoutParams(UiKit.dp(this, 44), UiKit.dp(this, 44)));
        body.addView(heading);
        LinearLayout primary = UiKit.horizontal(this);
        primary.addView(actionButton("新建日程", v -> {
            dialog.dismiss();
            showScheduleDialog(null);
        }), compactWeight());
        primary.addView(actionButton("新建 Todo", v -> {
            dialog.dismiss();
            showTodoDialog(null);
        }), compactWeight());
        body.addView(primary, matchWrapWithTop(12));
        LinearLayout secondary = UiKit.horizontal(this);
        secondary.addView(subtleButton("倒计时", v -> {
            dialog.dismiss();
            showCountdownDialog(null);
        }), compactWeight());
        secondary.addView(subtleButton("分类标签", v -> {
            dialog.dismiss();
            showTagDialog();
        }), compactWeight());
        secondary.addView(subtleButton("打卡类型", v -> {
            dialog.dismiss();
            showCheckinTypeDialog(null);
        }), compactWeight());
        body.addView(secondary, matchWrapWithTop(8));
        LinearLayout tools = UiKit.horizontal(this);
        tools.addView(subtleButton("专注计时", v -> {
            dialog.dismiss();
            showFocusSetupDialog();
        }), compactWeight());
        tools.addView(subtleButton("随手记与收藏", v -> {
            dialog.dismiss();
            showToolsSheet();
        }), compactWeight());
        body.addView(tools, matchWrapWithTop(8));
        finishDialog(dialog, body);
        Window window = dialog.getWindow();
        if (window != null) window.setGravity(Gravity.BOTTOM);
    }

    private void showQuickNotesDialog() {
        selectedQuickNoteImagePath = "";
        Dialog dialog = baseDialog();
        LinearLayout body = dialogBody();
        body.addView(dialogTitle("随手记"));
        body.addView(UiKit.text(this, "像发消息一样，把一闪而过的文字和图片留在本地。", 13,
                UiKit.MUTED, Typeface.NORMAL), wrapWithTop(4));

        quickNotesList = UiKit.vertical(this);
        body.addView(quickNotesList, matchWrapWithTop(12));
        renderQuickNotesList();

        quickNoteAttachmentLabel = UiKit.text(this, "未附加图片", 12, UiKit.MUTED, Typeface.NORMAL);
        body.addView(quickNoteAttachmentLabel, wrapWithTop(14));
        quickNoteInput = multiLineInput("写点什么……");
        quickNoteInput.setMinLines(2);
        body.addView(quickNoteInput, matchWrapWithTop(6));
        LinearLayout composer = UiKit.horizontal(this);
        composer.addView(subtleButton("＋ 图片", v -> pickQuickNoteImage()), compactWeight());
        composer.addView(actionButton("发送", v -> sendQuickNote()), compactWeight());
        body.addView(composer, matchWrapWithTop(8));
        finishDialog(dialog, body);
        dialog.setOnDismissListener(d -> {
            if (notBlank(selectedQuickNoteImagePath)) {
                //noinspection ResultOfMethodCallIgnored
                new File(selectedQuickNoteImagePath).delete();
            }
            quickNotesList = null;
            quickNoteInput = null;
            quickNoteAttachmentLabel = null;
            selectedQuickNoteImagePath = "";
        });
    }

    private void renderQuickNotesList() {
        if (quickNotesList == null) return;
        quickNotesList.removeAllViews();
        List<QuickNote> notes = database.getQuickNotes(200);
        if (notes.isEmpty()) {
            TextView empty = centerText("这里还没有消息，先记下第一件小事吧。", 13, UiKit.MUTED, Typeface.NORMAL);
            empty.setPadding(UiKit.dp(this, 8), UiKit.dp(this, 18), UiKit.dp(this, 8), UiKit.dp(this, 18));
            quickNotesList.addView(empty);
            return;
        }
        for (QuickNote note : notes) {
            LinearLayout row = UiKit.horizontal(this);
            row.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
            View spacer = new View(this);
            row.addView(spacer, new LinearLayout.LayoutParams(0, 1, 0.14f));
            LinearLayout bubble = UiKit.vertical(this);
            bubble.setPadding(UiKit.dp(this, 12), UiKit.dp(this, 10), UiKit.dp(this, 12), UiKit.dp(this, 9));
            bubble.setBackground(UiKit.background(UiKit.ACCENT_LIGHT, 0, 17, this));
            if (notBlank(note.imagePath) && new File(note.imagePath).exists()) {
                ImageView image = new ImageView(this);
                image.setImageURI(Uri.fromFile(new File(note.imagePath)));
                image.setScaleType(ImageView.ScaleType.CENTER_CROP);
                bubble.addView(image, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, 150)));
            }
            if (notBlank(note.text)) {
                bubble.addView(UiKit.text(this, note.text, 15, UiKit.INK, Typeface.NORMAL), wrapWithTop(notBlank(note.imagePath) ? 8 : 0));
            }
            bubble.addView(UiKit.text(this, TimeKit.formatDateTime(note.createdAt) + "  ·  长按删除", 10,
                    UiKit.MUTED, Typeface.NORMAL), wrapWithTop(6));
            bubble.setOnLongClickListener(v -> {
                confirmDeleteQuickNote(note);
                return true;
            });
            row.addView(bubble, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.86f));
            quickNotesList.addView(row, matchWrapWithTop(7));
        }
    }

    private void sendQuickNote() {
        String text = quickNoteInput == null ? "" : quickNoteInput.getText().toString().trim();
        if (!notBlank(text) && !notBlank(selectedQuickNoteImagePath)) {
            toast("写点文字或选择一张图片吧");
            return;
        }
        database.createQuickNote(text, selectedQuickNoteImagePath);
        if (quickNoteInput != null) quickNoteInput.setText("");
        selectedQuickNoteImagePath = "";
        if (quickNoteAttachmentLabel != null) {
            quickNoteAttachmentLabel.setText("未附加图片");
            quickNoteAttachmentLabel.setTextColor(UiKit.MUTED);
        }
        renderQuickNotesList();
    }

    private void confirmDeleteQuickNote(QuickNote note) {
        new AlertDialog.Builder(this)
                .setTitle("删除这条随手记？")
                .setMessage("删除后无法恢复。")
                .setPositiveButton("删除", (dialog, which) -> {
                    database.deleteQuickNote(note.id);
                    if (notBlank(note.imagePath)) {
                        //noinspection ResultOfMethodCallIgnored
                        new File(note.imagePath).delete();
                    }
                    renderQuickNotesList();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void showStorageInfoDialog() {
        Dialog dialog = baseDialog();
        LinearLayout body = dialogBody();
        body.addView(dialogTitle("本地数据位置"));
        body.addView(UiKit.text(this, "所有业务数据均只保存在本机应用沙盒的固定 mstwd 文件夹中，不会上传云端。",
                14, UiKit.INK, Typeface.NORMAL), wrapWithTop(8));
        TextView path = UiKit.text(this, MstwdPaths.root(this).getAbsolutePath(), 13, UiKit.SAGE, Typeface.BOLD);
        path.setTextIsSelectable(true);
        path.setPadding(UiKit.dp(this, 12), UiKit.dp(this, 12), UiKit.dp(this, 12), UiKit.dp(this, 12));
        path.setBackground(UiKit.background(UiKit.ACCENT_LIGHT, 0, 14, this));
        body.addView(path, matchWrapWithTop(12));
        body.addView(UiKit.text(this,
                "数据库：mstwd.db\n打卡图片：checkins/images\n随手记图片：quick-notes/images\n专注计时状态：mstwd.db / focus_timer_state",
                13, UiKit.MUTED, Typeface.NORMAL), wrapWithTop(12));
        body.addView(actionButton("复制文件夹路径", v -> copyText("数据目录", MstwdPaths.root(this).getAbsolutePath())), matchWrapWithTop(14));
        finishDialog(dialog, body);
    }

    private View scheduleCard(Event event) {
        LinearLayout card = card(event.completed);
        card.setOnClickListener(v -> showScheduleDialog(event));
        attachDeletionGestures(card, () -> showScheduleDialog(event), () -> confirmDeleteEvent(event));
        LinearLayout top = UiKit.horizontal(this);
        top.setGravity(Gravity.TOP);
        CheckBox checkBox = new CheckBox(this);
        checkBox.setChecked(event.completed);
        top.addView(checkBox);

        LinearLayout text = UiKit.vertical(this);
        FrameLayout titleFrame = new FrameLayout(this);
        TextView title = UiKit.text(this, event.title, 18, event.completed ? UiKit.MUTED : UiKit.INK, event.important ? Typeface.BOLD : Typeface.NORMAL);
        if (event.completed) {
            title.setPaintFlags(title.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
        }
        titleFrame.addView(title, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        View strike = new View(this);
        strike.setBackgroundColor(UiKit.MUTED);
        FrameLayout.LayoutParams strikeParams = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, 1));
        strikeParams.gravity = Gravity.CENTER_VERTICAL;
        titleFrame.addView(strike, strikeParams);
        strike.setVisibility(event.completed ? View.VISIBLE : View.INVISIBLE);
        strike.setScaleX(event.completed ? 1f : 0f);
        strike.setPivotX(0f);
        text.addView(titleFrame);
        text.addView(tagChip(event.tagName, event.tagColor));
        text.addView(UiKit.text(this, TimeKit.eventTimeText(event.segments, event.startAt, event.endAt), 13,
                event.completed ? UiKit.MUTED : parseColor(event.tagColor), Typeface.BOLD));
        if (notBlank(event.recurrenceLabel)) {
            text.addView(UiKit.text(this, event.recurrenceLabel, 13, UiKit.MUTED, Typeface.NORMAL));
        }
        if (event.hasReminder() && !event.completed) {
            text.addView(UiKit.text(this, "提醒：提前 " + event.reminderOffsetMinutes + " 分钟 🔔", 13, UiKit.RUST, Typeface.BOLD));
        }
        if (notBlank(event.notes)) {
            text.addView(UiKit.text(this, event.notes, 14, event.completed ? UiKit.MUTED : UiKit.INK, Typeface.NORMAL));
        }
        top.addView(text, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(top);

        checkBox.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!buttonView.isPressed()) {
                return;
            }
            if (isChecked) {
                animateScheduleComplete(event, strike, card);
            } else {
                database.setEventCompleted(event.id, false);
                ReminderScheduler.schedule(this, database.getEvent(event.id));
                MisterWindWidgetUpdater.updateAll(this);
                renderActiveTab();
            }
        });

        LinearLayout row = UiKit.horizontal(this);
        if (event.completed) {
            row.addView(subtleButton("恢复", v -> {
                database.setEventCompleted(event.id, false);
                ReminderScheduler.schedule(this, database.getEvent(event.id));
                MisterWindWidgetUpdater.updateAll(this);
                renderActiveTab();
            }), compactWeight());
        } else {
            row.addView(subtleButton("延后30分", v -> shiftEvent(event, 30)), compactWeight());
            row.addView(subtleButton("改期", v -> showMoveDialog(event)), compactWeight());
        }
        row.addView(subtleButton("删除", v -> confirmDeleteEvent(event)), compactWeight());
        card.addView(row, wrapWithTop(10));
        return card;
    }

    private View todoRow(Event todo, boolean completed) {
        LinearLayout row = UiKit.horizontal(this);
        row.setPadding(UiKit.dp(this, 8), UiKit.dp(this, 8), UiKit.dp(this, 8), UiKit.dp(this, 8));
        row.setBackground(UiKit.background(completed ? UiKit.FILL : UiKit.PAPER_LIGHT, 0, 8, this));
        row.setOnClickListener(v -> showTodoDialog(todo));
        attachDeletionGestures(row, () -> showTodoDialog(todo), () -> confirmDeleteEvent(todo));
        CheckBox checkBox = new CheckBox(this);
        checkBox.setChecked(completed);
        row.addView(checkBox);
        LinearLayout text = UiKit.vertical(this);
        TextView title = UiKit.text(this, todo.title, 16, completed ? UiKit.MUTED : UiKit.INK, Typeface.BOLD);
        if (completed) {
            title.setPaintFlags(title.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
        }
        text.addView(title);
        text.addView(tagChip(todo.tagName, todo.tagColor));
        if (notBlank(todo.notes)) {
            text.addView(UiKit.text(this, todo.notes, 13, UiKit.MUTED, Typeface.NORMAL));
        }
        row.addView(text, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        checkBox.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!buttonView.isPressed()) {
                return;
            }
            database.setEventCompleted(todo.id, isChecked);
            MisterWindWidgetUpdater.updateAll(this);
            renderActiveTab();
        });
        if (!completed) {
            row.addView(subtleButton("上移", v -> {
                database.moveTodo(todo.id, true);
                MisterWindWidgetUpdater.updateAll(this);
                renderActiveTab();
            }));
            row.addView(subtleButton("下移", v -> {
                database.moveTodo(todo.id, false);
                MisterWindWidgetUpdater.updateAll(this);
                renderActiveTab();
            }));
        }
        return row;
    }

    private View countdownCard(Countdown countdown) {
        LinearLayout card = card(false);
        card.setOnClickListener(v -> showCountdownDialog(countdown));
        long days = TimeKit.daysUntil(countdown.targetDate);
        card.addView(tagChip(countdown.tagName, countdown.tagColor));
        card.addView(UiKit.text(this, countdown.title, 18, UiKit.INK, Typeface.BOLD));
        String dayText = days == 0 ? "就是今天 🎉" : (days > 0 ? "还有 " + days + " 天" : "已过去 " + Math.abs(days) + " 天");
        card.addView(UiKit.text(this, dayText + " · " + TimeKit.formatDate(countdown.targetDate), 15, parseColor(countdown.tagColor), Typeface.BOLD));
        card.addView(subtleButton("删除", v -> confirmDelete("重要日", countdown.title, "", () -> {
            database.deleteCountdown(countdown.id);
            renderActiveTab();
        })), wrapWithTop(8));
        return card;
    }

    private View bookmarkCard(Bookmark bookmark) {
        LinearLayout card = card(false);
        card.addView(UiKit.text(this, bookmark.title, 18, UiKit.INK, Typeface.BOLD));
        card.addView(UiKit.text(this, bookmark.url, 14, UiKit.SAGE, Typeface.BOLD));
        if (notBlank(bookmark.username)) {
            card.addView(UiKit.text(this, "账号：" + bookmark.username, 14, UiKit.INK, Typeface.NORMAL));
        }
        if (notBlank(bookmark.passwordCipher)) {
            card.addView(UiKit.text(this, "密码：••••••••", 14, UiKit.MUTED, Typeface.NORMAL));
        }
        if (notBlank(bookmark.notes)) {
            card.addView(UiKit.text(this, bookmark.notes, 14, UiKit.MUTED, Typeface.NORMAL));
        }
        LinearLayout row = UiKit.horizontal(this);
        row.addView(subtleButton("打开", v -> openUrl(bookmark.url)), compactWeight());
        row.addView(subtleButton("账号", v -> copyText("账号", bookmark.username)), compactWeight());
        row.addView(subtleButton("密码", v -> copyPassword(bookmark)), compactWeight());
        row.addView(subtleButton("删除", v -> confirmDelete("收藏", bookmark.title, "", () -> {
            database.deleteBookmark(bookmark.id);
            renderActiveTab();
        })), compactWeight());
        card.addView(row, wrapWithTop(10));
        return card;
    }

    private void showScheduleDialog(Event existing) {
        Dialog dialog = baseDialog();
        LinearLayout body = dialogBody();
        body.addView(dialogTitle(existing == null ? "新日程 ✨" : "修改日程 ✏️"));
        EditText title = singleLineInput("标题");
        EditText notes = multiLineInput("备注");
        if (existing != null) {
            title.setText(existing.title);
            notes.setText(existing.notes);
        }
        body.addView(title, matchWrapWithTop(8));
        body.addView(notes, matchWrapWithTop(8));

        Spinner tagSpinner = tagSpinner(existing == null ? 0 : existing.tagId);
        body.addView(label("Tag"), wrapWithTop(12));
        body.addView(tagSpinner, matchWrapWithTop(4));

        Spinner mode = spinner(new String[]{"单次事件", "同一天多段", "Routine 每天重复"});
        int initialMode = existing == null ? 0 : modeIndex(existing.mode);
        mode.setSelection(initialMode);
        body.addView(label("类型"), wrapWithTop(12));
        body.addView(mode, matchWrapWithTop(4));

        LocalDate[] singleDate = new LocalDate[]{existing != null && existing.startAt > 0 ? TimeKit.dateOf(existing.startAt) : activeTab == 1 ? timelineDate : LocalDate.now()};
        LocalTime[] singleStart = new LocalTime[]{existing != null && existing.allDay ? LocalTime.of(9, 0)
                : existing != null && existing.startAt > 0 ? TimeKit.timeOf(existing.startAt) : LocalTime.now().withSecond(0).withNano(0)};
        LocalTime[] singleEnd = new LocalTime[]{existing != null && existing.allDay ? LocalTime.of(10, 0)
                : existing != null && existing.endAt > existing.startAt ? TimeKit.timeOf(existing.endAt) : defaultEndAfter(singleStart[0])};
        CheckBox pointOnly = new CheckBox(this);
        pointOnly.setText("只有发生时间，不设置结束时间");
        pointOnly.setTextColor(UiKit.INK);
        pointOnly.setChecked(existing != null && existing.endAt <= existing.startAt);
        CheckBox allDay = new CheckBox(this);
        allDay.setText("全天日程"); allDay.setTextColor(UiKit.INK);
        allDay.setChecked(existing != null && existing.allDay);

        LinearLayout singleBox = dialogGroup();
        Button singleDateButton = pickerButton("日期：" + dateText(singleDate[0]));
        Button singleStartButton = pickerButton("开始：" + timeText(singleStart[0]));
        Button singleEndButton = pickerButton("结束：" + timeText(singleEnd[0]));
        singleDateButton.setOnClickListener(v -> showDatePicker("选择日期", singleDate[0], date -> {
            singleDate[0] = date;
            singleDateButton.setText("日期：" + dateText(date));
        }));
        singleStartButton.setOnClickListener(v -> showTimePicker("选择开始时间", singleStart[0], time -> {
            singleStart[0] = time;
            if (!singleEnd[0].isAfter(time)) {
                singleEnd[0] = defaultEndAfter(time);
                singleEndButton.setText("结束：" + timeText(singleEnd[0]));
            }
            singleStartButton.setText("开始：" + timeText(time));
        }));
        singleEndButton.setOnClickListener(v -> showTimePicker("选择结束时间", singleEnd[0], time -> {
            singleEnd[0] = time;
            singleEndButton.setText("结束：" + timeText(time));
        }));
        singleBox.addView(singleDateButton, matchWrapWithTop(8));
        singleBox.addView(timeRow(singleStartButton, singleEndButton), matchWrapWithTop(8));
        singleBox.addView(pointOnly, matchWrapWithTop(4));
        singleBox.addView(allDay, matchWrapWithTop(4));
        allDay.setOnCheckedChangeListener((button, checked) -> {
            singleStartButton.setEnabled(!checked); singleEndButton.setEnabled(!checked); pointOnly.setEnabled(!checked);
            if (checked) pointOnly.setChecked(false);
        });
        singleStartButton.setEnabled(!allDay.isChecked()); singleEndButton.setEnabled(!allDay.isChecked()); pointOnly.setEnabled(!allDay.isChecked());
        body.addView(singleBox);

        LocalDate[] multiDate = new LocalDate[]{singleDate[0]};
        LocalTime[] segmentStart = new LocalTime[]{LocalTime.of(9, 0)};
        LocalTime[] segmentEnd = new LocalTime[]{LocalTime.of(10, 0)};
        List<TimeSegment> stagedSegments = new ArrayList<>();
        if (existing != null && "MULTI_SEGMENT_DAY".equals(existing.mode)) {
            stagedSegments.addAll(existing.segments);
        }
        LinearLayout multiBox = dialogGroup();
        Button multiDateButton = pickerButton("日期：" + dateText(multiDate[0]));
        Button segmentStartButton = pickerButton("开始：" + timeText(segmentStart[0]));
        Button segmentEndButton = pickerButton("结束：" + timeText(segmentEnd[0]));
        TextView segmentList = UiKit.text(this, stagedSegments.isEmpty() ? "还没有加入时间段" : segmentSummary(stagedSegments), 13, UiKit.MUTED, Typeface.NORMAL);
        multiDateButton.setOnClickListener(v -> showDatePicker("选择日期", multiDate[0], date -> {
            multiDate[0] = date;
            multiDateButton.setText("日期：" + dateText(date));
        }));
        segmentStartButton.setOnClickListener(v -> showTimePicker("选择开始时间", segmentStart[0], time -> {
            segmentStart[0] = time;
            if (!segmentEnd[0].isAfter(time)) {
                segmentEnd[0] = defaultEndAfter(time);
                segmentEndButton.setText("结束：" + timeText(segmentEnd[0]));
            }
            segmentStartButton.setText("开始：" + timeText(time));
        }));
        segmentEndButton.setOnClickListener(v -> showTimePicker("选择结束时间", segmentEnd[0], time -> {
            segmentEnd[0] = time;
            segmentEndButton.setText("结束：" + timeText(time));
        }));
        multiBox.addView(multiDateButton, matchWrapWithTop(8));
        multiBox.addView(timeRow(segmentStartButton, segmentEndButton), matchWrapWithTop(8));
        multiBox.addView(subtleButton("加入这一段", v -> {
            try {
                stagedSegments.add(buildSegment(multiDate[0], segmentStart[0], segmentEnd[0], true));
                segmentList.setText(segmentSummary(stagedSegments));
            } catch (Exception exception) {
                toast(exception.getMessage());
            }
        }), matchWrapWithTop(8));
        multiBox.addView(subtleButton("清空时间段", v -> {
            stagedSegments.clear();
            segmentList.setText("还没有加入时间段");
        }), matchWrapWithTop(8));
        multiBox.addView(segmentList, wrapWithTop(8));
        body.addView(multiBox);

        LocalDate[] routineStartDate = new LocalDate[]{singleDate[0]};
        LocalDate[] routineEndDate = new LocalDate[]{singleDate[0].plusDays(6)};
        LocalTime[] routineStartTime = new LocalTime[]{singleStart[0]};
        LocalTime[] routineEndTime = new LocalTime[]{singleEnd[0]};
        if (existing != null && "ROUTINE_DAILY".equals(existing.mode) && !existing.segments.isEmpty()) {
            routineStartDate[0] = TimeKit.dateOf(existing.segments.get(0).startAt);
            routineEndDate[0] = TimeKit.dateOf(existing.segments.get(existing.segments.size() - 1).startAt);
            routineStartTime[0] = TimeKit.timeOf(existing.segments.get(0).startAt);
            routineEndTime[0] = TimeKit.timeOf(existing.segments.get(0).endAt);
        }
        LinearLayout routineBox = dialogGroup();
        Button routineStartDateButton = pickerButton("开始日期：" + dateText(routineStartDate[0]));
        Button routineEndDateButton = pickerButton("结束日期：" + dateText(routineEndDate[0]));
        Button routineStartButton = pickerButton("开始：" + timeText(routineStartTime[0]));
        Button routineEndButton = pickerButton("结束：" + timeText(routineEndTime[0]));
        routineStartDateButton.setOnClickListener(v -> showDatePicker("Routine 开始日期", routineStartDate[0], date -> {
            routineStartDate[0] = date;
            if (routineEndDate[0].isBefore(date)) {
                routineEndDate[0] = date;
                routineEndDateButton.setText("结束日期：" + dateText(date));
            }
            routineStartDateButton.setText("开始日期：" + dateText(date));
        }));
        routineEndDateButton.setOnClickListener(v -> showDatePicker("Routine 结束日期", routineEndDate[0], date -> {
            routineEndDate[0] = date;
            routineEndDateButton.setText("结束日期：" + dateText(date));
        }));
        routineStartButton.setOnClickListener(v -> showTimePicker("Routine 开始时间", routineStartTime[0], time -> {
            routineStartTime[0] = time;
            if (!routineEndTime[0].isAfter(time)) {
                routineEndTime[0] = defaultEndAfter(time);
                routineEndButton.setText("结束：" + timeText(routineEndTime[0]));
            }
            routineStartButton.setText("开始：" + timeText(time));
        }));
        routineEndButton.setOnClickListener(v -> showTimePicker("Routine 结束时间", routineEndTime[0], time -> {
            routineEndTime[0] = time;
            routineEndButton.setText("结束：" + timeText(time));
        }));
        routineBox.addView(routineStartDateButton, matchWrapWithTop(8));
        routineBox.addView(routineEndDateButton, matchWrapWithTop(8));
        routineBox.addView(timeRow(routineStartButton, routineEndButton), matchWrapWithTop(8));
        body.addView(routineBox);

        int[] reminderOffset = new int[]{existing == null ? -1 : existing.reminderOffsetMinutes};
        Button reminderButton = pickerButton(reminderText(reminderOffset[0]));
        reminderButton.setOnClickListener(v -> showReminderPicker(reminderOffset[0], minutes -> {
            reminderOffset[0] = minutes;
            reminderButton.setText(reminderText(minutes));
        }));
        body.addView(label("提醒"), wrapWithTop(12));
        body.addView(reminderButton, matchWrapWithTop(4));
        CheckBox important = new CheckBox(this);
        important.setText("标为重要事件 🔔");
        important.setTextColor(UiKit.INK);
        important.setChecked(existing != null && existing.important);
        body.addView(important, matchWrapWithTop(6));

        mode.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                singleBox.setVisibility(position == 0 ? View.VISIBLE : View.GONE);
                multiBox.setVisibility(position == 1 ? View.VISIBLE : View.GONE);
                routineBox.setVisibility(position == 2 ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        body.addView(actionButton(existing == null ? "保存" : "保存修改", v -> {
            try {
                String cleanTitle = required(title, "标题");
                int selectedMode = mode.getSelectedItemPosition();
                List<TimeSegment> segments;
                if (selectedMode == 0) {
                    segments = new ArrayList<>();
                    long startAt = allDay.isChecked() ? TimeKit.startOfDay(singleDate[0]) : TimeKit.toMillis(singleDate[0], singleStart[0]);
                    long endAt = allDay.isChecked() ? TimeKit.startOfDay(singleDate[0].plusDays(1))
                            : pointOnly.isChecked() ? startAt : TimeKit.toMillis(singleDate[0], singleEnd[0]);
                    if (!pointOnly.isChecked() && endAt <= startAt) {
                        throw new IllegalArgumentException("结束时间必须晚于开始时间");
                    }
                    segments.add(new TimeSegment(startAt, endAt));
                } else if (selectedMode == 1) {
                    segments = new ArrayList<>(stagedSegments);
                    if (segments.isEmpty()) {
                        segments.add(buildSegment(multiDate[0], segmentStart[0], segmentEnd[0], true));
                    }
                } else {
                    segments = buildRoutineSegments(routineStartDate[0], routineEndDate[0], routineStartTime[0], routineEndTime[0]);
                }
                long tagId = selectedTagId(tagSpinner);
                String modeValue = selectedMode == 0 && allDay.isChecked() ? "ALL_DAY" : scheduleMode(selectedMode);
                String recurrence = selectedMode == 0 && allDay.isChecked() ? "全天日程" : recurrenceLabel(selectedMode, segments);
                if (existing == null) {
                    long eventId = database.createSchedule(cleanTitle, notes.getText().toString().trim(), modeValue, recurrence,
                            segments, reminderOffset[0], important.isChecked() || reminderOffset[0] >= 0, tagId);
                    ReminderScheduler.schedule(this, database.getEvent(eventId));
                } else {
                    ReminderScheduler.cancel(this, existing.id);
                    database.updateSchedule(existing.id, cleanTitle, notes.getText().toString().trim(), modeValue, recurrence,
                            segments, reminderOffset[0], important.isChecked() || reminderOffset[0] >= 0, tagId);
                    ReminderScheduler.schedule(this, database.getEvent(existing.id));
                }
                MisterWindWidgetUpdater.updateAll(this);
                dialog.dismiss();
                long visibleStart = segments.isEmpty() ? 0 : segments.get(0).startAt;
                if (activeTab == 1 && visibleStart > 0) {
                    timelineDate = TimeKit.dateOf(visibleStart);
                }
                renderActiveTab();
                if (activeTab == 1 && visibleStart > 0) {
                    content.postDelayed(() -> scrollTimelineTo(visibleStart), 150);
                }
            } catch (Exception exception) {
                toast(exception.getMessage());
            }
        }), matchWrapWithTop(14));

        if (existing != null) body.addView(subtleButton("删除", v ->
                confirmDeleteEvent(existing, dialog::dismiss)), matchWrapWithTop(8));
        finishDialog(dialog, body);
    }

    private void showTodoDialog(Event existing) {
        Dialog dialog = baseDialog();
        LinearLayout body = dialogBody();
        body.addView(dialogTitle(existing == null ? "添加 Todo ☁️" : "修改 Todo ✏️"));
        EditText title = singleLineInput("Todo 标题");
        EditText notes = multiLineInput("备注");
        if (existing != null) {
            title.setText(existing.title);
            notes.setText(existing.notes);
        }
        Spinner tagSpinner = tagSpinner(existing == null ? 0 : existing.tagId);
        body.addView(title, matchWrapWithTop(8));
        body.addView(notes, matchWrapWithTop(8));
        body.addView(label("Tag"), wrapWithTop(12));
        body.addView(tagSpinner, matchWrapWithTop(4));
        body.addView(actionButton(existing == null ? "保存" : "保存修改", v -> {
            try {
                if (existing == null) {
                    database.createTodo(required(title, "Todo 标题"), notes.getText().toString().trim(), selectedTagId(tagSpinner));
                } else {
                    database.updateTodo(existing.id, required(title, "Todo 标题"), notes.getText().toString().trim(), selectedTagId(tagSpinner));
                }
                MisterWindWidgetUpdater.updateAll(this);
                dialog.dismiss();
                renderActiveTab();
            } catch (Exception exception) {
                toast(exception.getMessage());
            }
        }), matchWrapWithTop(14));
        if (existing != null) body.addView(subtleButton("删除", v ->
                confirmDeleteEvent(existing, dialog::dismiss)), matchWrapWithTop(8));
        finishDialog(dialog, body);
    }

    private void showCountdownDialog(Countdown existing) {
        Dialog dialog = baseDialog();
        LinearLayout body = dialogBody();
        body.addView(dialogTitle(existing == null ? "添加重要日 🌙" : "修改重要日 ✏️"));
        LocalDate[] selectedDate = new LocalDate[]{existing == null ? LocalDate.now() : TimeKit.dateOf(existing.targetDate)};
        EditText title = singleLineInput("名称，如 新年");
        if (existing != null) {
            title.setText(existing.title);
        }
        Spinner tagSpinner = tagSpinner(existing == null ? 0 : existing.tagId);
        Button dateButton = pickerButton("日期：" + dateText(selectedDate[0]));
        dateButton.setOnClickListener(v -> showDatePicker("选择重要日", selectedDate[0], date -> {
            selectedDate[0] = date;
            dateButton.setText("日期：" + dateText(date));
        }));
        body.addView(title, matchWrapWithTop(8));
        body.addView(dateButton, matchWrapWithTop(8));
        body.addView(label("Tag"), wrapWithTop(12));
        body.addView(tagSpinner, matchWrapWithTop(4));
        body.addView(actionButton(existing == null ? "保存" : "保存修改", v -> {
            try {
                if (existing == null) {
                    database.createCountdown(required(title, "名称"), TimeKit.startOfDay(selectedDate[0]), selectedTagId(tagSpinner));
                } else {
                    database.updateCountdown(existing.id, required(title, "名称"), TimeKit.startOfDay(selectedDate[0]), selectedTagId(tagSpinner));
                }
                dialog.dismiss();
                renderActiveTab();
            } catch (Exception exception) {
                toast(exception.getMessage());
            }
        }), matchWrapWithTop(14));
        finishDialog(dialog, body);
    }

    private void showCheckinTypeDialog(CheckinType existing) {
        Dialog dialog = baseDialog();
        LinearLayout body = dialogBody();
        body.addView(dialogTitle(existing == null ? "新建打卡类型 🌱" : "修改打卡类型 ✏️"));
        EditText name = singleLineInput("类型名称，如 健身 / 阅读");
        EditText frequency = singleLineInput("频率，如 每天 / 每周三次");
        EditText description = multiLineInput("说明");
        CheckBox photo = checkBox("每次需要照片");
        CheckBox number = checkBox("每次需要数值");
        EditText unit = singleLineInput("数值单位，如 kg / km / 页");
        CheckBox mood = checkBox("每次需要心情指数");
        CheckBox textCounter = checkBox("启用文本点击计数");
        if (existing != null) {
            name.setText(existing.name);
            frequency.setText(existing.frequency);
            description.setText(existing.description);
            photo.setChecked(existing.needsPhoto);
            number.setChecked(existing.needsNumber);
            unit.setText(existing.numberUnit);
            mood.setChecked(existing.needsMood);
            textCounter.setChecked(existing.needsTextCounter);
        }
        CheckBox timed = checkBox("设置每日打卡时间（不勾选则放在时间线顶部全天区）");
        timed.setChecked(existing != null && existing.scheduledMinute >= 0);
        int initialMinute = existing != null && existing.scheduledMinute >= 0 ? existing.scheduledMinute : 9 * 60;
        LocalTime[] checkinTime = {LocalTime.of(initialMinute / 60, initialMinute % 60)};
        Button timeButton = pickerButton("打卡时间：" + timeText(checkinTime[0]));
        timeButton.setEnabled(timed.isChecked());
        timed.setOnCheckedChangeListener((button, checked) -> timeButton.setEnabled(checked));
        timeButton.setOnClickListener(v -> showTimePicker("打卡时间", checkinTime[0], picked -> {
            checkinTime[0] = picked;
            timeButton.setText("打卡时间：" + timeText(picked));
        }));
        Spinner tagSpinner = tagSpinner(existing == null ? 0 : existing.tagId);
        body.addView(name, matchWrapWithTop(8));
        body.addView(timed, matchWrapWithTop(8));
        body.addView(timeButton, matchWrapWithTop(4));
        body.addView(frequency, matchWrapWithTop(8));
        body.addView(description, matchWrapWithTop(8));
        body.addView(label("Tag"), wrapWithTop(12));
        body.addView(tagSpinner, matchWrapWithTop(4));
        body.addView(photo, matchWrapWithTop(8));
        body.addView(number, matchWrapWithTop(4));
        body.addView(unit, matchWrapWithTop(6));
        body.addView(mood, matchWrapWithTop(4));
        body.addView(textCounter, matchWrapWithTop(4));
        body.addView(actionButton(existing == null ? "保存" : "保存修改", v -> {
            try {
                if (existing == null) {
                    long id = database.createCheckinType(required(name, "类型名称"), description.getText().toString().trim(),
                            frequency.getText().toString().trim(), selectedTagId(tagSpinner), photo.isChecked(), number.isChecked(),
                            unit.getText().toString().trim(), mood.isChecked(), textCounter.isChecked());
                    selectedCheckinTypeId = id;
                } else {
                    database.updateCheckinType(existing.id, required(name, "类型名称"), description.getText().toString().trim(),
                            frequency.getText().toString().trim(), selectedTagId(tagSpinner), photo.isChecked(), number.isChecked(),
                            unit.getText().toString().trim(), mood.isChecked(), textCounter.isChecked());
                    selectedCheckinTypeId = existing.id;
                }
                database.setCheckinTime(selectedCheckinTypeId, timed.isChecked()
                        ? checkinTime[0].getHour() * 60 + checkinTime[0].getMinute() : -1);
                dialog.dismiss();
                renderActiveTab();
            } catch (Exception exception) {
                toast(exception.getMessage());
            }
        }), matchWrapWithTop(14));
        if (existing != null) body.addView(subtleButton("删除打卡类型及记录", v ->
                confirmDeleteCheckinType(existing, dialog::dismiss)), matchWrapWithTop(8));
        finishDialog(dialog, body);
    }

    private void showCheckinDialog(CheckinType type) {
        selectedCheckinImagePath = "";
        Dialog dialog = baseDialog();
        LinearLayout body = dialogBody();
        body.addView(dialogTitle(type.name + " 打卡 ✅"));
        EditText text = multiLineInput("文字记录");
        EditText number = singleLineInput(type.needsNumber ? "数值：" + type.numberUnit : "数值");
        NumberPicker mood = new NumberPicker(this);
        mood.setMinValue(1);
        mood.setMaxValue(5);
        mood.setValue(3);
        body.addView(text, matchWrapWithTop(8));
        if (type.needsPhoto) {
            pendingImageLabel = UiKit.text(this, "未选择图片", 13, UiKit.MUTED, Typeface.NORMAL);
            body.addView(pendingImageLabel, wrapWithTop(8));
            body.addView(subtleButton("选择图片 📸", v -> pickCheckinImage()), matchWrapWithTop(8));
        }
        if (type.needsNumber) {
            body.addView(number, matchWrapWithTop(8));
        }
        if (type.needsMood) {
            body.addView(label("心情指数 1-5"), wrapWithTop(10));
            body.addView(mood, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, 110)));
        }
        if (type.needsTextCounter) {
            body.addView(label("文本计数可以在打卡页面点击，也可以这里新增"), wrapWithTop(10));
            EditText counterLabel = singleLineInput("文本条目，如 咖啡 / 背单词");
            body.addView(counterLabel, matchWrapWithTop(6));
            body.addView(subtleButton("新增并计数 +1", v -> {
                database.addTextCount(type.id, counterLabel.getText().toString(), 1);
                counterLabel.setText("");
                toast("已计数 +1");
            }), matchWrapWithTop(6));
        }
        body.addView(actionButton("完成打卡", v -> {
            try {
                Double numberValue = null;
                if (type.needsNumber && notBlank(number.getText().toString())) {
                    numberValue = Double.parseDouble(number.getText().toString().trim());
                }
                database.createCheckin(type.id, text.getText().toString().trim(), selectedCheckinImagePath,
                        numberValue, type.numberUnit, type.needsMood ? mood.getValue() : null);
                pendingImageLabel = null;
                dialog.dismiss();
                renderActiveTab();
            } catch (Exception exception) {
                toast("打卡失败：" + exception.getMessage());
            }
        }), matchWrapWithTop(14));
        finishDialog(dialog, body);
    }

    private void showBookmarkDialog() {
        Dialog dialog = baseDialog();
        LinearLayout body = dialogBody();
        body.addView(dialogTitle("添加网址与账号 🔐"));
        EditText title = singleLineInput("名称");
        EditText url = singleLineInput("网址");
        EditText username = singleLineInput("账号");
        EditText password = singleLineInput("密码");
        password.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        EditText notes = multiLineInput("备注");
        body.addView(title, matchWrapWithTop(8));
        body.addView(url, matchWrapWithTop(8));
        body.addView(username, matchWrapWithTop(8));
        body.addView(password, matchWrapWithTop(8));
        body.addView(notes, matchWrapWithTop(8));
        body.addView(actionButton("保存", v -> {
            try {
                database.createBookmark(required(title, "名称"), required(url, "网址"), username.getText().toString().trim(),
                        vault.encrypt(password.getText().toString()), notes.getText().toString().trim());
                dialog.dismiss();
                renderActiveTab();
            } catch (Exception exception) {
                toast("保存失败：" + exception.getMessage());
            }
        }), matchWrapWithTop(14));
        finishDialog(dialog, body);
    }

    private void showTagDialog() {
        Dialog dialog = baseDialog();
        LinearLayout body = dialogBody();
        body.addView(dialogTitle("新建 Tag 🎨"));
        EditText name = singleLineInput("Tag 名称，如 健康 / 课程 / 项目");
        body.addView(name, matchWrapWithTop(8));
        body.addView(UiKit.text(this, "色系会自动选择低饱和度莫兰迪色。", 13, UiKit.MUTED, Typeface.NORMAL), wrapWithTop(8));
        body.addView(actionButton("保存", v -> {
            database.createTag(required(name, "Tag 名称"));
            dialog.dismiss();
            renderActiveTab();
        }), matchWrapWithTop(14));
        finishDialog(dialog, body);
    }

    private void showMoveDialog(Event event) {
        Dialog dialog = baseDialog();
        LinearLayout body = dialogBody();
        body.addView(dialogTitle("改期：" + event.title));
        LocalDate[] selectedDate = new LocalDate[]{TimeKit.dateOf(event.startAt)};
        LocalTime[] selectedTime = new LocalTime[]{TimeKit.timeOf(event.startAt)};
        Button dateButton = pickerButton("日期：" + dateText(selectedDate[0]));
        Button timeButton = pickerButton("开始：" + timeText(selectedTime[0]));
        dateButton.setOnClickListener(v -> showDatePicker("选择新日期", selectedDate[0], date -> {
            selectedDate[0] = date;
            dateButton.setText("日期：" + dateText(date));
        }));
        timeButton.setOnClickListener(v -> showTimePicker("选择新时间", selectedTime[0], time -> {
            selectedTime[0] = time;
            timeButton.setText("开始：" + timeText(time));
        }));
        body.addView(dateButton, matchWrapWithTop(8));
        body.addView(timeButton, matchWrapWithTop(8));
        body.addView(actionButton("保存改期", v -> {
            Event moved = database.moveEventTo(event.id, TimeKit.toMillis(selectedDate[0], selectedTime[0]));
            ReminderScheduler.cancel(this, event.id);
            ReminderScheduler.schedule(this, moved);
            MisterWindWidgetUpdater.updateAll(this);
            dialog.dismiss();
            renderActiveTab();
        }), matchWrapWithTop(14));
        finishDialog(dialog, body);
    }

    private void showDatePicker(String title, LocalDate current, DatePicked callback) {
        Dialog dialog = baseDialog();
        LinearLayout body = dialogBody();
        body.addView(dialogTitle(title));
        LocalDate[] selected = new LocalDate[]{current};
        CalendarView calendarView = new CalendarView(this);
        calendarView.setDate(TimeKit.startOfDay(current), false, true);
        calendarView.setOnDateChangeListener((view, year, month, dayOfMonth) -> selected[0] = LocalDate.of(year, month + 1, dayOfMonth));
        body.addView(calendarView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, 330)));
        body.addView(actionButton("选好了", v -> {
            callback.onPicked(selected[0]);
            dialog.dismiss();
        }), matchWrapWithTop(10));
        finishDialog(dialog, body);
    }

    private void showTimePicker(String title, LocalTime current, TimePicked callback) {
        Dialog dialog = baseDialog();
        LinearLayout body = dialogBody();
        body.addView(dialogTitle(title));
        LinearLayout row = UiKit.horizontal(this);
        row.setGravity(Gravity.CENTER);
        NumberPicker hour = new NumberPicker(this);
        NumberPicker minute = new NumberPicker(this);
        hour.setMinValue(0);
        hour.setMaxValue(23);
        hour.setValue(current.getHour());
        hour.setFormatter(value -> String.format(Locale.CHINA, "%02d", value));
        minute.setMinValue(0);
        minute.setMaxValue(59);
        minute.setValue(current.getMinute());
        minute.setFormatter(value -> String.format(Locale.CHINA, "%02d", value));
        row.addView(hour, new LinearLayout.LayoutParams(UiKit.dp(this, 110), UiKit.dp(this, 180)));
        TextView colon = UiKit.text(this, ":", 28, UiKit.INK, Typeface.BOLD);
        colon.setGravity(Gravity.CENTER);
        row.addView(colon, new LinearLayout.LayoutParams(UiKit.dp(this, 28), ViewGroup.LayoutParams.WRAP_CONTENT));
        row.addView(minute, new LinearLayout.LayoutParams(UiKit.dp(this, 110), UiKit.dp(this, 180)));
        body.addView(row, matchWrapWithTop(10));
        body.addView(actionButton("选好了", v -> {
            callback.onPicked(LocalTime.of(hour.getValue(), minute.getValue()));
            dialog.dismiss();
        }), matchWrapWithTop(10));
        finishDialog(dialog, body);
    }

    private void showReminderPicker(int current, ReminderPicked callback) {
        Dialog dialog = baseDialog();
        LinearLayout body = dialogBody();
        body.addView(dialogTitle("提醒时间 🔔"));
        CheckBox disabled = checkBox("不提醒");
        disabled.setChecked(current < 0);
        NumberPicker minutes = new NumberPicker(this);
        minutes.setMinValue(1);
        minutes.setMaxValue(1440);
        minutes.setValue(current > 0 ? Math.min(current, 1440) : 10);
        body.addView(disabled, matchWrapWithTop(8));
        body.addView(label("提前分钟数，可自定义"), wrapWithTop(10));
        body.addView(minutes, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, 150)));
        body.addView(actionButton("选好了", v -> {
            callback.onPicked(disabled.isChecked() ? -1 : minutes.getValue());
            dialog.dismiss();
        }), matchWrapWithTop(10));
        finishDialog(dialog, body);
    }

    private void renderTextCounters(CheckinType type) {
        List<CheckinTextCount> counters = database.getTextCountsForType(type.id);
        LinearLayout addRow = UiKit.horizontal(this);
        EditText label = singleLineInput("新文本条目");
        addRow.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        addRow.addView(subtleButton("+1", v -> {
            database.addTextCount(type.id, label.getText().toString(), 1);
            label.setText("");
            renderActiveTab();
        }));
        content.addView(addRow, matchWrapWithTop(6));
        if (counters.isEmpty()) {
            addEmpty("还没有文本计数条目。");
        } else {
            for (CheckinTextCount counter : counters) {
                LinearLayout row = UiKit.horizontal(this);
                row.setPadding(UiKit.dp(this, 10), UiKit.dp(this, 8), UiKit.dp(this, 10), UiKit.dp(this, 8));
                row.setBackground(UiKit.background(UiKit.PAPER_LIGHT, 0, 8, this));
                row.addView(UiKit.text(this, counter.label + " · " + counter.count, 15, UiKit.INK, Typeface.BOLD),
                        new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                row.addView(subtleButton("+1", v -> {
                    database.addTextCount(type.id, counter.label, 1);
                    renderActiveTab();
                }));
                row.addView(subtleButton("撤回", v -> {
                    database.addTextCount(type.id, counter.label, -1);
                    renderActiveTab();
                }));
                content.addView(row, matchWrapWithTop(6));
            }
        }
    }

    private void renderPhotoWall(long typeId) {
        List<CheckinRecord> records = database.getCheckinsForType(typeId, 100);
        LinearLayout row = UiKit.horizontal(this);
        int count = 0;
        for (CheckinRecord record : records) {
            if (!notBlank(record.imagePath)) {
                continue;
            }
            ImageView image = new ImageView(this);
            image.setImageURI(Uri.fromFile(new File(record.imagePath)));
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, UiKit.dp(this, 86), 1f);
            params.setMargins(UiKit.dp(this, 3), UiKit.dp(this, 3), UiKit.dp(this, 3), UiKit.dp(this, 3));
            row.addView(image, params);
            count++;
            if (count % 3 == 0) {
                content.addView(row, matchWrapWithTop(4));
                row = UiKit.horizontal(this);
            }
        }
        if (row.getChildCount() > 0) {
            content.addView(row, matchWrapWithTop(4));
        }
        if (count == 0) {
            addEmpty("还没有照片。");
        }
    }

    private View checkinRecordCard(CheckinRecord record) {
        LinearLayout card = card(false);
        card.addView(UiKit.text(this, TimeKit.formatDateTime(record.createdAt), 13, UiKit.MUTED, Typeface.BOLD));
        if(record.focusStartAt>0) {
            Event range=new Event();range.focusStartAt=record.focusStartAt;range.focusEndAt=record.focusEndAt;
            card.addView(UiKit.text(this,"专注 "+range.focusTimeRange()+" · "+LogSession.formatDuration(record.focusDurationMs),12,UiKit.SAGE,Typeface.BOLD));
        }
        if (notBlank(record.text)) {
            card.addView(UiKit.text(this, record.text, 15, UiKit.INK, Typeface.NORMAL));
        }
        if (record.numberValue != null) {
            card.addView(UiKit.text(this, "数值：" + record.numberValue + " " + nullToEmpty(record.numberUnit), 14, UiKit.INK, Typeface.BOLD));
        }
        if (record.moodIndex != null) {
            card.addView(UiKit.text(this, "心情指数：" + record.moodIndex + "/5", 14, UiKit.INK, Typeface.BOLD));
        }
        if (notBlank(record.imagePath)) {
            ImageView preview = new ImageView(this);
            preview.setImageURI(Uri.fromFile(new File(record.imagePath)));
            preview.setScaleType(ImageView.ScaleType.CENTER_CROP);
            card.addView(preview, imageParams());
        }
        card.addView(subtleButton("删除记录", v -> confirmDeleteCheckinRecord(record)), matchWrapWithTop(8));
        attachDeletionGestures(card, () -> showCheckinRecordActions(record), () -> confirmDeleteCheckinRecord(record));
        return card;
    }

    private void animateScheduleComplete(Event event, View strike, View card) {
        strike.setVisibility(View.VISIBLE);
        strike.setScaleX(0f);
        strike.setPivotX(0f);
        strike.animate()
                .scaleX(1f)
                .setDuration(360)
                .setInterpolator(new DecelerateInterpolator(1.7f))
                .withEndAction(() -> {
                    ReminderScheduler.cancel(this, event.id);
                    database.setEventCompleted(event.id, true);
                    MisterWindWidgetUpdater.updateAll(this);
                    renderActiveTab();
                })
                .start();
        card.animate()
                .alpha(0.52f)
                .translationY(UiKit.dp(this, 8))
                .setDuration(360)
                .setInterpolator(new DecelerateInterpolator(1.6f))
                .start();
    }

    private TimeSegment buildSegment(LocalDate date, LocalTime start, LocalTime end, boolean requireEndAfterStart) {
        long startAt = TimeKit.toMillis(date, start);
        long endAt = TimeKit.toMillis(date, end);
        if (requireEndAfterStart && endAt <= startAt) {
            throw new IllegalArgumentException("结束时间必须晚于开始时间");
        }
        return new TimeSegment(startAt, endAt);
    }

    private List<TimeSegment> buildRoutineSegments(LocalDate startDate, LocalDate endDate, LocalTime startTime, LocalTime endTime) {
        if (endDate.isBefore(startDate)) {
            throw new IllegalArgumentException("Routine 结束日期不能早于开始日期");
        }
        if (!endTime.isAfter(startTime)) {
            throw new IllegalArgumentException("Routine 结束时间必须晚于开始时间");
        }
        long days = ChronoUnit.DAYS.between(startDate, endDate);
        if (days > 366) {
            throw new IllegalArgumentException("Routine 最多一次创建 366 天");
        }
        List<TimeSegment> segments = new ArrayList<>();
        LocalDate cursor = startDate;
        while (!cursor.isAfter(endDate)) {
            segments.add(new TimeSegment(TimeKit.toMillis(cursor, startTime), TimeKit.toMillis(cursor, endTime)));
            cursor = cursor.plusDays(1);
        }
        return segments;
    }

    private String recurrenceLabel(int mode, List<TimeSegment> segments) {
        if (mode == 0) {
            return "单次日程";
        }
        if (mode == 1) {
            return "同一天内 " + segments.size() + " 个时间段";
        }
        return "Routine · 每天重复至 " + TimeKit.formatDate(segments.get(segments.size() - 1).startAt);
    }

    private String scheduleMode(int mode) {
        if (mode == 0) {
            return "SINGLE_TIME";
        }
        if (mode == 1) {
            return "MULTI_SEGMENT_DAY";
        }
        return "ROUTINE_DAILY";
    }

    private int modeIndex(String mode) {
        if ("MULTI_SEGMENT_DAY".equals(mode)) {
            return 1;
        }
        if ("ROUTINE_DAILY".equals(mode)) {
            return 2;
        }
        return 0;
    }

    private String segmentSummary(List<TimeSegment> segments) {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < segments.size(); i++) {
            if (i > 0) {
                builder.append("\n");
            }
            builder.append(i + 1).append(". ").append(TimeKit.segmentText(segments.get(i)));
        }
        return builder.toString();
    }

    private void shiftEvent(Event event, long minutes) {
        Event shifted = database.postponeEvent(event.id, minutes);
        ReminderScheduler.cancel(this, event.id);
        ReminderScheduler.schedule(this, shifted);
        MisterWindWidgetUpdater.updateAll(this);
        renderActiveTab();
    }

    private void confirmDeleteEvent(Event event) {
        confirmDeleteEvent(event, () -> {});
    }

    private void confirmDeleteEvent(Event event, Runnable afterDelete) {
        if (event == null) return;
        confirmDelete(event.isTodo() ? "Todo" : "日程", event.title, "", () -> {
            ReminderScheduler.cancel(this, event.id);
            database.deleteEvent(event.id);
            afterDelete.run();
            MisterWindWidgetUpdater.updateAll(this);
            renderActiveTab();
        });
    }

    private void confirmDelete(String kind, String name, String detail, Runnable delete) {
        new AlertDialog.Builder(this).setTitle("删除" + kind)
                .setMessage("确定删除「" + name + "」吗？" + detail)
                .setNegativeButton("取消", null)
                .setPositiveButton("确认删除", (dialog, which) -> delete.run()).show();
    }

    private void confirmDeleteCheckinType(CheckinType type) {
        confirmDeleteCheckinType(type, () -> {});
    }

    private void confirmDeleteCheckinType(CheckinType type, Runnable afterDelete) {
        if (type == null) return;
        confirmDelete("打卡类型", type.name, "\n该类型的全部打卡记录、文本计数和时间线安排也会删除。", () -> {
            database.deleteCheckinType(type.id);
            if (selectedCheckinTypeId == type.id) selectedCheckinTypeId = 0;
            afterDelete.run();
            renderActiveTab();
        });
    }

    private void confirmDeleteCheckinRecord(CheckinRecord record) {
        confirmDelete("打卡记录", TimeKit.formatDateTime(record.createdAt), "", () -> {
            database.deleteCheckinRecord(record.id);
            renderActiveTab();
        });
    }

    private void showCheckinRecordActions(CheckinRecord record) {
        new AlertDialog.Builder(this).setTitle("打卡记录")
                .setItems(new String[]{"删除记录"}, (dialog, which) -> confirmDeleteCheckinRecord(record)).show();
    }

    private void attachDeletionGestures(View view, Runnable edit, Runnable delete) {
        if (!view.isLongClickable()) view.setOnLongClickListener(v -> { edit.run(); return true; });
        final float[] down = new float[2];
        final boolean[] swiping = {false};
        view.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    down[0] = event.getRawX(); down[1] = event.getRawY(); swiping[0] = false;
                    break;
                case MotionEvent.ACTION_MOVE:
                    float dx = event.getRawX() - down[0], dy = event.getRawY() - down[1];
                    if (dx < -UiKit.dp(this, 24) && Math.abs(dx) > Math.abs(dy) * 2) {
                        swiping[0] = true;
                        v.cancelLongPress();
                        if (v.getParent() != null) v.getParent().requestDisallowInterceptTouchEvent(true);
                        return true;
                    }
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    boolean consumed = swiping[0];
                    swiping[0] = false;
                    if (consumed) v.setPressed(false);
                    if (v.getParent() != null) v.getParent().requestDisallowInterceptTouchEvent(false);
                    if (consumed && event.getActionMasked() == MotionEvent.ACTION_UP
                            && event.getRawX() - down[0] < -UiKit.dp(this, 64)) delete.run();
                    return consumed;
            }
            return false;
        });
    }

    private View timelineCheckinRow(Event event) {
        TextView row = UiKit.text(this, (event.completed ? "✓ " : "○ ") + event.title + " · 全天打卡"+(event.focusStartAt>0?"\n专注 "+event.focusTimeRange():""),
                14, event.completed ? UiKit.MUTED : UiKit.INK, Typeface.BOLD);
        row.setPadding(UiKit.dp(this, 14), UiKit.dp(this, 10), UiKit.dp(this, 14), UiKit.dp(this, 10));
        row.setBackground(UiKit.background(lighten(parseColor(event.tagColor)), 0, 12, this));
        row.setOnClickListener(v -> {if(logMode)showLogFocusDialog(event);else showTimelineCheckinActions(event);});
        attachDeletionGestures(row, () -> showCheckinTypeDialog(database.getCheckinType(event.checkinTypeId)),
                () -> confirmDeleteCheckinType(database.getCheckinType(event.checkinTypeId)));
        return row;
    }

    private void showCheckinFocusDialog(CheckinType type) {
        if(type==null)return;
        Event event=new Event();event.id=-type.id;event.checkinTypeId=type.id;event.kind="CHECKIN";
        event.title=type.name;event.tagId=type.tagId;event.tagName=type.tagName;event.tagColor=type.tagColor;
        showLogFocusDialog(event);
    }

    private void showTimelineCheckinActions(Event event) {
        CheckinType type = database.getCheckinType(event.checkinTypeId);
        if (type == null) return;
        boolean canCheckin = TimeKit.dateOf(event.startAt).equals(LocalDate.now()) && !event.completed;
        String[] actions = {"开始专注打卡",canCheckin?"打卡":"查看打卡记录","编辑时间与类型","删除打卡类型"};
        new AlertDialog.Builder(this).setTitle(type.name + (event.completed ? " · 已打卡" : ""))
                .setItems(actions, (dialog, which) -> {
                    if(which==0)showCheckinFocusDialog(type);
                    else if (which == 1) {
                        if (canCheckin) showCheckinDialog(type);
                        else { selectedCheckinTypeId = type.id; selectTab(3); }
                    } else if (which == 2) showCheckinTypeDialog(type);
                    else confirmDeleteCheckinType(type);
                }).show();
    }

    private CheckinType selectedCheckinType() {
        for (CheckinType type : database.getCheckinTypes()) {
            if (type.id == selectedCheckinTypeId) {
                return type;
            }
        }
        return null;
    }

    private String[] checkinTypeNames(List<CheckinType> types) {
        String[] names = new String[types.size()];
        for (int i = 0; i < types.size(); i++) {
            names[i] = types.get(i).name;
        }
        return names;
    }

    private int checkinTypeIndex(List<CheckinType> types, long id) {
        for (int i = 0; i < types.size(); i++) {
            if (types.get(i).id == id) {
                return i;
            }
        }
        return 0;
    }

    private String checkinConfigText(CheckinType type) {
        List<String> parts = new ArrayList<>();
        if (type.needsPhoto) parts.add("照片");
        if (type.needsNumber) parts.add("数值 " + nullToEmpty(type.numberUnit));
        if (type.needsMood) parts.add("心情指数");
        if (type.needsTextCounter) parts.add("文本计数");
        return parts.isEmpty() ? "普通文字打卡" : "需要：" + join(parts, " / ");
    }

    private String join(List<String> items, String separator) {
        StringBuilder builder = new StringBuilder();
        for (String item : items) {
            if (builder.length() > 0) {
                builder.append(separator);
            }
            builder.append(item);
        }
        return builder.toString();
    }

    private Event firstEventOn(LocalDate date, List<Event> events) {
        for (Event event : events) {
            if (eventHasDate(event, date)) {
                return event;
            }
        }
        return null;
    }

    private boolean eventHasDate(Event event, LocalDate date) {
        if (!event.segments.isEmpty()) {
            for (TimeSegment segment : event.segments) {
                if (TimeKit.dateOf(segment.startAt).equals(date)) {
                    return true;
                }
            }
            return false;
        }
        return event.startAt > 0 && TimeKit.dateOf(event.startAt).equals(date);
    }

    private Spinner tagSpinner(long selectedTagId) {
        List<Tag> tags = database.getTags();
        if (tags.isEmpty()) {
            database.createTag("默认");
            tags = database.getTags();
        }
        String[] names = new String[tags.size()];
        int selected = 0;
        for (int i = 0; i < tags.size(); i++) {
            names[i] = tags.get(i).name;
            if (tags.get(i).id == selectedTagId) {
                selected = i;
            }
        }
        Spinner spinner = spinner(names);
        spinner.setTag(tags);
        spinner.setSelection(selected);
        return spinner;
    }

    @SuppressWarnings("unchecked")
    private long selectedTagId(Spinner spinner) {
        Object tag = spinner.getTag();
        if (tag instanceof List) {
            List<Tag> tags = (List<Tag>) tag;
            int index = spinner.getSelectedItemPosition();
            if (index >= 0 && index < tags.size()) {
                return tags.get(index).id;
            }
        }
        return database.getDefaultTagId();
    }

    private View tagChip(String name, String color) {
        TextView chip = UiKit.text(this, "  " + nullToDefault(name, "默认") + "  ", 11, parseColor(color), Typeface.BOLD);
        chip.setBackground(UiKit.background(lighten(parseColor(color)), 0, 10, this));
        chip.setGravity(Gravity.CENTER);
        return chip;
    }

    private void copyPassword(Bookmark bookmark) {
        try {
            copyText("密码", vault.decrypt(bookmark.passwordCipher));
        } catch (Exception exception) {
            toast("密码读取失败：" + exception.getMessage());
        }
    }

    private void copyText(String label, String value) {
        if (!notBlank(value)) {
            toast(label + "为空");
            return;
        }
        ClipboardManager manager = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (manager != null) {
            manager.setPrimaryClip(ClipData.newPlainText(label, value));
            toast("已复制" + label + " ✅");
        }
    }

    private void openUrl(String url) {
        if (!notBlank(url)) {
            return;
        }
        String normalized = url.startsWith("http://") || url.startsWith("https://") ? url : "https://" + url;
        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(normalized)));
    }

    private void pickCheckinImage() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/*");
        startActivityForResult(Intent.createChooser(intent, "选择打卡图片"), REQUEST_CHECKIN_IMAGE);
    }

    private void pickQuickNoteImage() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/*");
        startActivityForResult(Intent.createChooser(intent, "选择随手记图片"), REQUEST_QUICK_NOTE_IMAGE);
    }

    private String copyCheckinImage(Uri uri) throws Exception {
        File target = new File(MstwdPaths.checkinImageDir(this), "checkin_" + TimeKit.now() + ".jpg");
        try (InputStream inputStream = getContentResolver().openInputStream(uri);
             FileOutputStream outputStream = new FileOutputStream(target)) {
            if (inputStream == null) {
                throw new IllegalArgumentException("无法读取图片");
            }
            byte[] buffer = new byte[8192];
            int read;
            while ((read = inputStream.read(buffer)) != -1) {
                outputStream.write(buffer, 0, read);
            }
        }
        return target.getAbsolutePath();
    }

    private String copyQuickNoteImage(Uri uri) throws Exception {
        File target = new File(MstwdPaths.quickNoteImageDir(this), "note_" + TimeKit.now() + ".jpg");
        try (InputStream inputStream = getContentResolver().openInputStream(uri);
             FileOutputStream outputStream = new FileOutputStream(target)) {
            if (inputStream == null) throw new IllegalArgumentException("无法读取图片");
            byte[] buffer = new byte[8192];
            int read;
            while ((read = inputStream.read(buffer)) != -1) {
                outputStream.write(buffer, 0, read);
            }
        }
        return target.getAbsolutePath();
    }

    private Dialog baseDialog() {
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        return dialog;
    }

    private LinearLayout dialogBody() {
        LinearLayout body = UiKit.vertical(this);
        body.setPadding(UiKit.dp(this, 18), UiKit.dp(this, 18), UiKit.dp(this, 18), UiKit.dp(this, 18));
        body.setBackground(UiKit.background(UiKit.PAPER, 0, 26, this));
        return body;
    }

    private void finishDialog(Dialog dialog, LinearLayout body) {
        ScrollView scrollView = new ScrollView(this);
        scrollView.addView(body);
        dialog.setContentView(scrollView);
        dialog.setOnDismissListener(d -> pendingImageLabel = null);
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            window.getDecorView().setAlpha(0f);
            window.getDecorView().setTranslationY(UiKit.dp(this, 18));
            window.getDecorView().animate().alpha(1f).translationY(0f).setDuration(260)
                    .setInterpolator(new DecelerateInterpolator(1.6f)).start();
        }
    }

    private TextView dialogTitle(String text) {
        return UiKit.text(this, text, 22, UiKit.INK, Typeface.BOLD);
    }

    private LinearLayout dialogGroup() {
        LinearLayout layout = UiKit.vertical(this);
        layout.setPadding(0, UiKit.dp(this, 6), 0, 0);
        return layout;
    }

    private TextView label(String text) {
        return UiKit.text(this, text, 13, UiKit.MUTED, Typeface.BOLD);
    }

    private EditText singleLineInput(String hint) {
        EditText editText = UiKit.input(this, hint);
        editText.setSingleLine(true);
        return editText;
    }

    private EditText multiLineInput(String hint) {
        EditText editText = UiKit.input(this, hint);
        editText.setMinLines(2);
        editText.setGravity(Gravity.TOP | Gravity.START);
        return editText;
    }

    private Spinner spinner(String[] values) {
        Spinner spinner = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, values);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setPadding(UiKit.dp(this, 8), UiKit.dp(this, 4), UiKit.dp(this, 8), UiKit.dp(this, 4));
        spinner.setBackground(UiKit.background(UiKit.PAPER_LIGHT, UiKit.PAPER_DEEP, 14, this));
        return spinner;
    }

    private CheckBox checkBox(String text) {
        CheckBox box = new CheckBox(this);
        box.setText(text);
        box.setTextColor(UiKit.INK);
        return box;
    }

    private Button pickerButton(String label) {
        return UiKit.button(this, label, UiKit.PAPER_LIGHT, UiKit.INK);
    }

    private LinearLayout timeRow(Button start, Button end) {
        LinearLayout row = UiKit.horizontal(this);
        row.addView(start, compactWeight());
        row.addView(end, compactWeight());
        return row;
    }

    private Button actionButton(String label, View.OnClickListener listener) {
        Button button = UiKit.button(this, label, UiKit.SAGE, UiKit.PAPER_LIGHT);
        button.setBackground(UiKit.gradient(UiKit.SAGE, Color.rgb(116, 92, 226), 14, this));
        button.setElevation(UiKit.dp(this, 2));
        button.setOnClickListener(listener);
        return button;
    }

    private Button subtleButton(String label, View.OnClickListener listener) {
        Button button = UiKit.button(this, label, UiKit.FILL, UiKit.INK);
        button.setTextSize(12);
        button.setOnClickListener(listener);
        return button;
    }

    private LinearLayout card(boolean completed) {
        LinearLayout card = UiKit.vertical(this);
        card.setAlpha(completed ? 0.68f : 1f);
        card.setPadding(UiKit.dp(this, 15), UiKit.dp(this, 14), UiKit.dp(this, 15), UiKit.dp(this, 14));
        card.setBackground(UiKit.background(completed ? UiKit.FILL : UiKit.PAPER_LIGHT, 0, 18, this));
        card.setElevation(completed ? 0 : UiKit.dp(this, 2));
        return card;
    }

    private TextView centerText(String text, float sp, int color, int style) {
        TextView view = UiKit.text(this, text, sp, color, style);
        view.setGravity(Gravity.CENTER);
        return view;
    }

    private void addSectionTitle(String title) {
        TextView text = UiKit.text(this, title, 19, UiKit.INK, Typeface.BOLD);
        text.setPadding(UiKit.dp(this, 2), UiKit.dp(this, 22), 0, UiKit.dp(this, 4));
        content.addView(text);
    }

    private void addEmpty(String text) {
        TextView empty = UiKit.text(this, text, 15, UiKit.MUTED, Typeface.NORMAL);
        empty.setPadding(UiKit.dp(this, 12), UiKit.dp(this, 14), UiKit.dp(this, 12), UiKit.dp(this, 14));
        empty.setBackground(UiKit.background(UiKit.PAPER_LIGHT, 0, 16, this));
        empty.setElevation(UiKit.dp(this, 1));
        content.addView(empty, matchWrapWithTop(8));
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams matchWrapWithTop(int topDp) {
        LinearLayout.LayoutParams params = matchWrap();
        params.setMargins(0, UiKit.dp(this, topDp), 0, 0);
        return params;
    }

    private LinearLayout.LayoutParams wrapWithTop(int topDp) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.setMargins(0, UiKit.dp(this, topDp), 0, 0);
        return params;
    }

    private LinearLayout.LayoutParams compactWeight() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        params.setMargins(UiKit.dp(this, 3), 0, UiKit.dp(this, 3), 0);
        return params;
    }

    private ViewGroup.LayoutParams imageParams() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, 160));
        params.setMargins(0, UiKit.dp(this, 8), 0, 0);
        return params;
    }

    private String required(EditText editText, String fieldName) {
        String value = editText.getText().toString().trim();
        if (value.isEmpty()) {
            throw new IllegalArgumentException(fieldName + "不能为空");
        }
        return value;
    }

    private String dateText(LocalDate date) {
        return TimeKit.formatDateInput(date);
    }

    private String timeText(LocalTime time) {
        return TimeKit.formatTimeInput(time);
    }

    private LocalTime defaultEndAfter(LocalTime start) {
        return start.isBefore(LocalTime.of(23, 0)) ? start.plusHours(1) : LocalTime.of(23, 59);
    }

    private String reminderText(int minutes) {
        return minutes < 0 ? "不提醒" : "提前 " + minutes + " 分钟";
    }

    private int parseColor(String color) {
        try {
            return Color.parseColor(color);
        } catch (Exception ignored) {
            return UiKit.SAGE;
        }
    }

    private int lighten(int color) {
        int r = Color.red(color);
        int g = Color.green(color);
        int b = Color.blue(color);
        return Color.rgb((int)(r+(Color.red(UiKit.PAPER_LIGHT)-r)*0.78f), (int)(g+(Color.green(UiKit.PAPER_LIGHT)-g)*0.78f), (int)(b+(Color.blue(UiKit.PAPER_LIGHT)-b)*0.78f));
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private String nullToDefault(String value, String fallback) {
        return notBlank(value) ? value : fallback;
    }

    private boolean notBlank(String value) {
        return value != null && !value.trim().isEmpty();
    }

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQUEST_NOTIFICATIONS);
        }
    }

    private void setWindowColors() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            getWindow().setStatusBarColor(UiKit.PAPER);
            getWindow().setNavigationBarColor(UiKit.PAPER_LIGHT);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(UiKit.PAPER));
            getWindow().getDecorView().setSystemUiVisibility(logMode?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        }
    }
}
