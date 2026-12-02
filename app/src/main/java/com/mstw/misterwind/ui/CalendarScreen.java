package com.mstw.misterwind.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.*;
import android.widget.*;
import com.mstw.misterwind.calendar.*;
import com.mstw.misterwind.data.*;
import com.mstw.misterwind.model.*;
import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.*;

/** Phone calendar: fixed controls, independently scrolling content, and a shared date context. */
public final class CalendarScreen extends LinearLayout {
    public interface Listener {
        void onContext(LocalDate date, CalendarViewport.Mode mode);
        void onSyncRequested();
    }
    private final MstwdDatabase database;
    private final TimelineDayView.Listener eventListener;
    private final Listener listener;
    private final CalendarViewport state;
    private final FrameLayout body;
    private final TextView title, range;
    private final List<Button> modes = new ArrayList<>();
    private final List<TimelineDayView> timelines = new ArrayList<>();
    private final Map<LocalDate, DayData> days = new LinkedHashMap<>();
    private InfiniteDatePager pager;
    private ScrollView agendaScroll;
    private int scaleMinutes, minute;
    private boolean agendaLoading;
    private LocalDate agendaEnd;
    private LinearLayout agendaList;
    private final List<View> agendaDays = new ArrayList<>();
    private boolean touching;
    private long lastVerticalScroll;

    private static final class DayData {
        final List<Event> timed = new ArrayList<>(), allDay = new ArrayList<>();
    }

    public CalendarScreen(Context context, MstwdDatabase database, LocalDate date,
                          CalendarViewport.Mode mode, int scaleMinutes, int minute,
                          TimelineDayView.Listener eventListener, Listener listener) {
        super(context);
        this.database = database; this.eventListener = eventListener; this.listener = listener;
        this.scaleMinutes = scaleMinutes; this.minute = minute;
        state = new CalendarViewport(date, mode);
        setOrientation(VERTICAL); setBackgroundColor(UiKit.PAPER_LIGHT);
        setPadding(0, 0, 0, UiKit.dp(context, 68)); // Reserved for the existing sliding inbox.
        LinearLayout bar = UiKit.horizontal(context);
        bar.setPadding(UiKit.dp(context, 14), 0, UiKit.dp(context, 8), 0);
        title = UiKit.text(context, "", 21, UiKit.INK, Typeface.BOLD);
        title.setGravity(Gravity.CENTER_VERTICAL); title.setContentDescription("选择年份和月份");
        title.setOnClickListener(v -> chooseMonth());
        bar.addView(title, new LayoutParams(0, UiKit.dp(context, 48), 1));
        Button today = button("今天", v -> { state.date = LocalDate.now(); this.minute = currentMinute(); renderBody(); });
        bar.addView(today, new LayoutParams(UiKit.dp(context, 54), UiKit.dp(context, 44)));
        Button more = button("⋯", v -> showOptions()); more.setContentDescription("时间轴缩放与同步连接");
        bar.addView(more, new LayoutParams(UiKit.dp(context, 44), UiKit.dp(context, 44)));
        addView(bar);
        range = UiKit.text(context, "", 11, UiKit.SEPIA, Typeface.NORMAL);
        range.setSingleLine(true); range.setPadding(UiKit.dp(context, 15), 0, 0, UiKit.dp(context, 6));
        addView(range);
        LinearLayout switcher = UiKit.horizontal(context);
        switcher.setPadding(UiKit.dp(context, 10), UiKit.dp(context, 3), UiKit.dp(context, 10), UiKit.dp(context, 7));
        String[] labels = {"日程", "三天", "日", "月"};
        for (int i = 0; i < labels.length; i++) {
            final CalendarViewport.Mode target = CalendarViewport.Mode.values()[i];
            Button tab = button(labels[i], v -> { rememberMinute(); state.mode = target; renderBody(); });
            tab.setContentDescription(new String[]{"日程列表", "三天视图", "单日视图", "月历视图"}[i]);
            modes.add(tab);
            LayoutParams params = new LayoutParams(0, UiKit.dp(context, 40), 1);
            params.setMargins(UiKit.dp(context, 2), 0, UiKit.dp(context, 2), 0); switcher.addView(tab, params);
        }
        addView(switcher);
        body = new FrameLayout(context); body.setClipChildren(true);
        addView(body, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));
        renderBody();
    }

    public LocalDate currentDate() { return state.date; }
    public CalendarViewport.Mode currentMode() { return state.mode; }
    public int currentScale() { return scaleMinutes; }
    public void prepareForTaskDrag() { if (pager != null) pager.stopAtBoundary(); }
    public int currentMinutePosition() { rememberMinute(); return minute; }
    public boolean isGestureActive() {
        if (touching || android.os.SystemClock.uptimeMillis() - lastVerticalScroll < 250) return true;
        if (pager != null && pager.isMoving()) return true;
        for (TimelineDayView view : timelines) if (view.isGestureActive()) return true;
        return false;
    }
    public List<TimelineDayView> visibleTimelines() {
        List<TimelineDayView> result = new ArrayList<>();
        android.graphics.Rect visible = new android.graphics.Rect();
        for (TimelineDayView view : timelines) if (view.getLocalVisibleRect(visible)) result.add(view);
        return result;
    }
    public void scrollToMinute(int value, boolean animate) {
        minute = Math.max(0, Math.min(1439, value));
        if (pager == null || pager.vertical == null) return;
        int y = UiKit.dp(getContext(), 20) + Math.round(minute * hourHeight() / 60f);
        if (animate) pager.vertical.smoothScrollTo(0, y); else pager.vertical.scrollTo(0, y);
    }
    private void rememberMinute() {
        if (pager != null && pager.vertical != null && pager.vertical.getHeight() > 0)
            minute = Math.max(0, Math.round((pager.vertical.getScrollY() - UiKit.dp(getContext(), 20)) * 60f / hourHeight()));
    }
    private int hourHeight() { return UiKit.dp(getContext(), scaleMinutes <= 15 ? 92 : scaleMinutes <= 30 ? 72 : 54); }
    private int currentMinute() { LocalTime now = LocalTime.now(); return Math.max(0, now.getHour() * 60 + now.getMinute() - 60); }

    private void renderBody() {
        body.removeAllViews(); timelines.clear(); days.clear(); pager = null; agendaScroll = null;
        for (int i = 0; i < modes.size(); i++) {
            boolean chosen = i == state.mode.ordinal();
            modes.get(i).setTextColor(chosen ? UiKit.PAPER_LIGHT : UiKit.SEPIA);
            modes.get(i).setBackground(UiKit.background(chosen ? UiKit.SAGE : UiKit.FILL, 0, 12, getContext()));
            modes.get(i).setSelected(chosen);
        }
        if (state.mode == CalendarViewport.Mode.AGENDA) renderAgenda();
        else {
            boolean month = state.mode == CalendarViewport.Mode.MONTH;
            InfiniteDatePager created = new InfiniteDatePager(getContext(), state.date, state.mode,
                    month ? 0 : 132, month ? 0 : hourHeight() * 24 + UiKit.dp(getContext(), 48),
                    month ? null : timeRuler(), new InfiniteDatePager.Factory() {
                @Override public InfiniteDatePager.Page create(LocalDate center) {
                    return month ? monthPage(center) : timedPage(center);
                }
                @Override public void onPosition(LocalDate anchor, double fraction, LocalDate nearest) {
                    if (month) {
                        state.date = nearest.withDayOfMonth(Math.min(state.date.getDayOfMonth(), nearest.lengthOfMonth()));
                        updateRange(nearest.withDayOfMonth(1), nearest.withDayOfMonth(nearest.lengthOfMonth()));
                    } else {
                        state.date = nearest;
                        int count = state.mode == CalendarViewport.Mode.THREE_DAYS ? 3 : 1;
                        double dayOffset = fraction * count;
                        LocalDate first = CalendarViewport.first(anchor, state.mode).plusDays((long) Math.floor(dayOffset + .00001));
                        LocalDate last = CalendarViewport.first(anchor, state.mode).plusDays((long) Math.ceil(dayOffset + count - .00001) - 1);
                        updateRange(first, last);
                    }
                    listener.onContext(state.date, state.mode);
                }
            });
            pager = created;
            body.addView(created, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
            if (!month) {
                created.vertical.setOnScrollChangeListener((View.OnScrollChangeListener) (v, x, y, ox, oy) -> lastVerticalScroll = android.os.SystemClock.uptimeMillis());
                created.post(() -> { if (pager == created) scrollToMinute(minute, false); });
            }
        }
        LocalDate first = CalendarViewport.first(state.date, state.mode);
        updateRange(first, state.mode == CalendarViewport.Mode.THREE_DAYS ? first.plusDays(2)
                : state.mode == CalendarViewport.Mode.MONTH ? first.withDayOfMonth(first.lengthOfMonth()) : first);
        listener.onContext(state.date, state.mode);
    }

    private void updateRange(LocalDate first, LocalDate last) {
        title.setText(state.date.getYear() + "年" + state.date.getMonthValue() + "月 ⌄");
        String text = dateLabel(first) + (first.equals(last) ? "" : " – " + dateLabel(last));
        if (!text.contentEquals(range.getText())) range.setText(text);
    }
    private static String weekday(LocalDate date) { return new String[]{"周一","周二","周三","周四","周五","周六","周日"}[date.getDayOfWeek().getValue() - 1]; }
    private static String dateLabel(LocalDate date) { return date.getMonthValue() + "月" + date.getDayOfMonth() + "日 " + weekday(date); }

    private DayData data(LocalDate date) {
        DayData cached = days.get(date); if (cached != null) return cached;
        DayData result = new DayData();
        long start = TimeKit.startOfDay(date), end = TimeKit.startOfDay(date.plusDays(1));
        for (Event event : database.getTimelineEventsBetween(start, end, 3000)) {
            if (!event.allDay) result.timed.add(event);
        }
        for (Event event : CalendarDays.onDate(date, database.getCalendarEventsBetween(start, end, 3000)))
            if (event.allDay) result.allDay.add(event);
        result.allDay.addAll(database.getTimelineCheckins(date, true));
        days.put(date, result);
        while (days.size() > 80) days.remove(days.keySet().iterator().next());
        return result;
    }

    private InfiniteDatePager.Page timedPage(LocalDate center) {
        Context context = getContext();
        LinearLayout row = UiKit.horizontal(context); row.setGravity(Gravity.TOP);
        LinearLayout header = UiKit.horizontal(context); header.setGravity(Gravity.TOP);
        int count = state.mode == CalendarViewport.Mode.THREE_DAYS ? 3 : 1;
        LocalDate first = CalendarViewport.first(center, state.mode);
        for (int i = 0; i < count; i++) {
            LocalDate date = first.plusDays(i); DayData data = data(date);
            TimelineDayView timeline = new TimelineDayView(context);
            timeline.setDate(date); timeline.setShowAllDayHeader(false); timeline.setExternalTimeScale(true);
            timeline.setNavigationGestures(true); timeline.setMinuteScale(scaleMinutes);
            timeline.setEvents(data.timed); timeline.setListener(eventListener);
            timelines.add(timeline);
            timeline.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override public void onViewAttachedToWindow(View view) { if (!timelines.contains(timeline)) timelines.add(timeline); }
                @Override public void onViewDetachedFromWindow(View view) { timelines.remove(timeline); }
            });
            row.addView(timeline, new LayoutParams(0, LayoutParams.MATCH_PARENT, 1));
            LinearLayout column = UiKit.vertical(context); column.setLayoutTransition(null);
            column.setPadding(UiKit.dp(context, 3), 0, UiKit.dp(context, 3), UiKit.dp(context, 3));
            ChinaCalendar.Info lunar = ChinaCalendar.info(date);
            TextView dayTitle = UiKit.text(context, (date.equals(LocalDate.now()) ? "今天 " : weekday(date) + " ") + date.getDayOfMonth(), 13,
                    date.equals(LocalDate.now()) ? UiKit.SAGE : UiKit.INK, Typeface.BOLD);
            dayTitle.setGravity(Gravity.CENTER); dayTitle.setPadding(0, UiKit.dp(context, 3), 0, 0);
            column.addView(dayTitle);
            TextView sub = UiKit.text(context, lunar.smallLabel() + (lunar.rest ? " · 休" : lunar.work ? " · 班" : ""), 9,
                    lunar.festival.isEmpty() ? UiKit.SEPIA : UiKit.RUST, Typeface.NORMAL);
            sub.setGravity(Gravity.CENTER); sub.setSingleLine(true); column.addView(sub);
            ScrollView summary = new ScrollView(context); summary.setVerticalScrollBarEnabled(false);
            LinearLayout items = UiKit.vertical(context); items.setLayoutTransition(null);
            for (Event event : data.allDay) items.addView(summaryCard(event, "全天"), marginTop(3));
            // Tiny blocks keep their real duration. Their readable, wrapping titles live here too.
            for (Event event : data.timed) if (event.endAt - event.startAt <= 30 * 60_000L)
                items.addView(summaryCard(event, TimeKit.formatTime(event.startAt)), marginTop(3));
            if (items.getChildCount() == 0) items.addView(UiKit.text(context, "无全天 / 短日程", 9, UiKit.MUTED, Typeface.NORMAL));
            summary.addView(items); column.addView(summary, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));
            header.addView(column, new LayoutParams(0, LayoutParams.MATCH_PARENT, 1));
        }
        return new InfiniteDatePager.Page(row, header);
    }

    private View summaryCard(Event event, String prefix) {
        long overdue = event.overdueDays(LocalDate.now());
        TextView text = UiKit.text(getContext(), (event.completed ? "✓ " : "") + prefix + "  " + event.title
                        + (overdue > 0 ? "\n逾期" + overdue + "天" : "")
                        + (event.focusStartAt > 0 ? "\n专注 " + event.focusTimeRange() : ""), 11,
                event.completed ? UiKit.MUTED : overdue > 0 ? UiKit.RUST : UiKit.INK, Typeface.NORMAL);
        text.setPadding(UiKit.dp(getContext(), 5), UiKit.dp(getContext(), 4), UiKit.dp(getContext(), 4), UiKit.dp(getContext(), 4));
        text.setBackground(UiKit.background(UiKit.FILL, color(event.tagColor), 5, getContext()));
        text.setContentDescription(prefix + "，" + event.title + "，点击查看详情");
        text.setOnClickListener(v -> eventListener.onEventSelected(event));
        text.setOnLongClickListener(v -> { eventListener.onEventSelected(event); return true; });
        return text;
    }

    private View timeRuler() {
        LinearLayout ruler = UiKit.vertical(getContext()); ruler.setLayoutTransition(null);
        ruler.addView(new View(getContext()), new LayoutParams(1, UiKit.dp(getContext(), 20)));
        for (int h = 0; h <= 24; h++) {
            TextView text = UiKit.text(getContext(), String.format(Locale.ROOT, "%02d:00", h), 9, UiKit.SEPIA, Typeface.NORMAL);
            text.setGravity(Gravity.TOP | Gravity.END); text.setPadding(0, 0, UiKit.dp(getContext(), 4), 0);
            ruler.addView(text, new LayoutParams(LayoutParams.MATCH_PARENT, h < 24 ? hourHeight() : UiKit.dp(getContext(), 28)));
        }
        return ruler;
    }

    private InfiniteDatePager.Page monthPage(LocalDate month) {
        Context context = getContext();
        LinearLayout page = UiKit.vertical(context); page.setLayoutTransition(null);
        LinearLayout names = UiKit.horizontal(context);
        for (String name : new String[]{"一","二","三","四","五","六","日"}) {
            TextView text = UiKit.text(context, name, 11, UiKit.SEPIA, Typeface.NORMAL); text.setGravity(Gravity.CENTER);
            names.addView(text, new LayoutParams(0, UiKit.dp(context, 26), 1));
        }
        page.addView(names);
        LocalDate start = CalendarDays.monthStart(month);
        List<Event> events = database.getCalendarEventsBetween(TimeKit.startOfDay(start), TimeKit.startOfDay(start.plusDays(42)), 10000);
        for (CheckinType type : database.getCheckinTypes()) for (int i = 0; i < 42; i++) {
            LocalDate date = start.plusDays(i); if (TimeKit.dateOf(type.createdAt).isAfter(date)) continue;
            Event event = new Event(); event.id = -type.id; event.kind = "CHECKIN"; event.checkinTypeId = type.id;
            event.title = type.name; event.tagColor = type.tagColor; event.allDay = type.scheduledMinute < 0;
            event.startAt = event.allDay ? TimeKit.startOfDay(date) : TimeKit.toMillis(date, LocalTime.of(type.scheduledMinute / 60, type.scheduledMinute % 60));
            event.endAt = event.allDay ? TimeKit.startOfDay(date.plusDays(1)) : event.startAt + 30 * 60_000L; events.add(event);
        }
        for (int row = 0; row < 6; row++) {
            LinearLayout week = UiKit.horizontal(context); week.setGravity(Gravity.TOP);
            for (int col = 0; col < 7; col++) {
                LocalDate date = start.plusDays(row * 7L + col);
                week.addView(monthCell(date, month, CalendarDays.onDate(date, events)), new LayoutParams(0, LayoutParams.MATCH_PARENT, 1));
            }
            page.addView(week, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));
        }
        TextView note = UiKit.text(context, "农历 · 休 / 班 · 点击日期查看日程", 9, UiKit.SEPIA, Typeface.NORMAL);
        note.setPadding(UiKit.dp(context, 12), UiKit.dp(context, 4), 0, UiKit.dp(context, 4));
        note.setOnClickListener(v -> new AlertDialog.Builder(context).setTitle("农历与节假日")
                .setMessage("农历离线计算。内置 2026 年官方放假调休表，其他年份仅显示节日名称。\n\n" + ChinaCalendar.HOLIDAY_SOURCE)
                .setPositiveButton("知道了", null).show());
        page.addView(note);
        return new InfiniteDatePager.Page(page, null);
    }

    private View monthCell(LocalDate date, LocalDate month, List<Event> events) {
        LinearLayout cell = UiKit.vertical(getContext()); cell.setLayoutTransition(null);
        cell.setClipChildren(true); cell.setPadding(UiKit.dp(getContext(), 2), UiKit.dp(getContext(), 3), UiKit.dp(getContext(), 2), 0);
        cell.setBackground(UiKit.background(date.equals(state.date) ? UiKit.SUCCESS_LIGHT : UiKit.PAPER_LIGHT, UiKit.PAPER_DEEP, 3, getContext()));
        ChinaCalendar.Info lunar = ChinaCalendar.info(date);
        TextView number = UiKit.text(getContext(), date.getDayOfMonth() + (lunar.rest ? "休" : lunar.work ? "班" : ""), 12,
                date.equals(LocalDate.now()) ? UiKit.SAGE : date.getMonthValue() != month.getMonthValue() ? UiKit.MUTED : UiKit.INK, Typeface.BOLD);
        number.setGravity(Gravity.CENTER); cell.addView(number);
        TextView subtitle = UiKit.text(getContext(), lunar.smallLabel(), 8, lunar.festival.isEmpty() ? UiKit.SEPIA : UiKit.RUST, Typeface.NORMAL);
        subtitle.setGravity(Gravity.CENTER); subtitle.setSingleLine(true); cell.addView(subtitle);
        LinearLayout titles = UiKit.vertical(getContext()); titles.setLayoutTransition(null);
        cell.addView(titles, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));
        TextView overflow = UiKit.text(getContext(), "", 8, UiKit.SEPIA, Typeface.NORMAL);
        cell.addView(overflow);
        final int[] lastHeight = {-1};
        titles.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (b - t == lastHeight[0]) return;
            lastHeight[0] = b - t;
            titles.removeAllViews();
            int slots = Math.max(0, (b - t) / Math.max(1, UiKit.dp(getContext(), 13)));
            int shown = Math.min(events.size(), slots);
            for (int i = 0; i < shown; i++) {
                Event event = events.get(i);
                TextView text = UiKit.text(getContext(), (event.isTodo() ? "□" : event.isCheckin() ? "○" : "") + event.title, 9,
                        event.overdueDays(LocalDate.now()) > 0 ? UiKit.RUST : UiKit.INK, Typeface.NORMAL);
                text.setIncludeFontPadding(false); text.setSingleLine(true); text.setEllipsize(android.text.TextUtils.TruncateAt.END);
                text.setBackground(UiKit.background(UiKit.FILL, color(event.tagColor), 2, getContext()));
                titles.addView(text, new LayoutParams(LayoutParams.MATCH_PARENT, UiKit.dp(getContext(), 13)));
            }
            overflow.setText(events.size() > shown ? "+" + (events.size() - shown) + "项" : "");
        });
        StringBuilder description = new StringBuilder(date + " " + lunar.description());
        for (Event event : events) description.append("，").append(event.title);
        cell.setContentDescription(description.toString());
        cell.setOnClickListener(v -> { state.date = date; state.mode = CalendarViewport.Mode.THREE_DAYS; renderBody(); });
        return cell;
    }

    private void renderAgenda() {
        agendaDays.clear(); agendaEnd = state.date;
        agendaList = UiKit.vertical(getContext()); agendaList.setLayoutTransition(null);
        agendaList.setPadding(UiKit.dp(getContext(), 12), 0, UiKit.dp(getContext(), 12), UiKit.dp(getContext(), 24));
        agendaScroll = new ScrollView(getContext()); agendaScroll.setFillViewport(true);
        agendaScroll.addView(agendaList); body.addView(agendaScroll);
        appendAgenda();
        agendaScroll.setOnScrollChangeListener((View.OnScrollChangeListener) (v, x, y, ox, oy) -> {
            lastVerticalScroll = android.os.SystemClock.uptimeMillis();
            updateAgendaRange();
            if (y + v.getHeight() >= agendaList.getHeight() - UiKit.dp(getContext(), 500)) appendAgenda();
        });
        ScrollView created = agendaScroll;
        created.post(() -> { if (agendaScroll == created) updateAgendaRange(); });
    }

    private void updateAgendaRange() {
        if (agendaScroll == null) return;
        int y = agendaScroll.getScrollY(); LocalDate first = null, last = null;
        for (View section : agendaDays) if (section.getBottom() > y && section.getTop() < y + agendaScroll.getHeight()) {
            LocalDate date = (LocalDate) section.getTag(); if (first == null) first = date; last = date;
        }
        if (first != null) { state.date = first; updateRange(first, last); listener.onContext(state.date, state.mode); }
    }

    private void appendAgenda() {
        if (agendaLoading) return;
        agendaLoading = true;
        LocalDate end = agendaEnd.plusDays(28);
        for (LocalDate date = agendaEnd; date.isBefore(end); date = date.plusDays(1)) {
            DayData data = data(date);
            if (date.equals(agendaEnd) || date.getDayOfMonth() == 1)
                agendaList.addView(UiKit.text(getContext(), date.getYear() + "年" + date.getMonthValue() + "月", 17, UiKit.SAGE, Typeface.BOLD), marginTop(12));
            if (date.getDayOfWeek() == DayOfWeek.MONDAY)
                agendaList.addView(UiKit.text(getContext(), date.getMonthValue() + "月" + date.getDayOfMonth() + "日 – "
                        + date.plusDays(6).getMonthValue() + "月" + date.plusDays(6).getDayOfMonth() + "日", 11, UiKit.SEPIA, Typeface.NORMAL), marginTop(10));
            LinearLayout section = UiKit.vertical(getContext()); section.setLayoutTransition(null); section.setTag(date);
            ChinaCalendar.Info info = ChinaCalendar.info(date);
            section.addView(UiKit.text(getContext(), dateLabel(date) + " · " + info.smallLabel(), 13, UiKit.INK, Typeface.BOLD), marginTop(12));
            for (Event event : data.allDay) section.addView(agendaCard(event, date, true), marginTop(6));
            for (Event event : data.timed) section.addView(agendaCard(event, date, false), marginTop(6));
            if (data.allDay.isEmpty() && data.timed.isEmpty()) section.addView(UiKit.text(getContext(), "暂无日程", 12, UiKit.MUTED, Typeface.NORMAL), marginTop(5));
            agendaDays.add(section); agendaList.addView(section);
        }
        agendaEnd = end; agendaLoading = false;
    }

    private View agendaCard(Event event, LocalDate date, boolean allDay) {
        LinearLayout card = UiKit.vertical(getContext()); card.setLayoutTransition(null);
        card.setPadding(UiKit.dp(getContext(), 12), UiKit.dp(getContext(), 9), UiKit.dp(getContext(), 10), UiKit.dp(getContext(), 9));
        card.setBackground(UiKit.background(UiKit.FILL, color(event.tagColor), 10, getContext()));
        long overdue = event.overdueDays(LocalDate.now());
        TextView name = UiKit.text(getContext(), event.title + (overdue > 0 ? " · 逾期" + overdue + "天" : ""), 14,
                event.completed ? UiKit.MUTED : overdue > 0 ? UiKit.RUST : UiKit.INK, Typeface.BOLD);
        if (event.completed) name.setPaintFlags(name.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
        card.addView(name);
        String time = allDay ? "全天" : (TimeKit.dateOf(event.startAt).isBefore(date) ? "前日 " : "") + TimeKit.formatTime(event.startAt) + " – "
                + (event.endAt >= TimeKit.startOfDay(date.plusDays(1)) ? "24:00" : TimeKit.formatTime(event.endAt));
        card.addView(UiKit.text(getContext(), time + (event.isCheckin() ? " · 打卡" : "") + (event.completed ? " · 已完成" : ""), 11, UiKit.SEPIA, Typeface.NORMAL));
        if (event.focusStartAt > 0) card.addView(UiKit.text(getContext(), "专注 " + event.focusTimeRange(), 11, UiKit.SAGE, Typeface.NORMAL));
        card.setOnClickListener(v -> eventListener.onEventSelected(event));
        card.setOnLongClickListener(v -> { eventListener.onEventSelected(event); return true; });
        return card;
    }

    private void chooseMonth() {
        rememberMinute();
        LinearLayout row = UiKit.horizontal(getContext()); row.setPadding(12, 12, 12, 12);
        NumberPicker year = new NumberPicker(getContext()), month = new NumberPicker(getContext());
        year.setMinValue(1); year.setMaxValue(9999); year.setValue(state.date.getYear()); year.setWrapSelectorWheel(false);
        month.setMinValue(1); month.setMaxValue(12); month.setValue(state.date.getMonthValue());
        row.addView(year, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1)); row.addView(month, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
        new AlertDialog.Builder(getContext()).setTitle("选择年份 / 月份").setView(row).setNegativeButton("取消", null)
                .setPositiveButton("前往", (dialog, which) -> {
                    row.clearFocus(); LocalDate first = LocalDate.of(year.getValue(), month.getValue(), 1);
                    state.date = first.withDayOfMonth(Math.min(state.date.getDayOfMonth(), first.lengthOfMonth())); renderBody();
                }).show();
    }
    private void showOptions() {
        new AlertDialog.Builder(getContext()).setTitle("日历选项").setItems(new String[]{"时间轴 · 放大", "时间轴 · 标准", "时间轴 · 紧凑", "网页 / 电脑同步"}, (dialog, which) -> {
            if (which == 3) listener.onSyncRequested();
            else { rememberMinute(); scaleMinutes = new int[]{15, 30, 60}[which]; renderBody(); }
        }).show();
    }
    private Button button(String label, View.OnClickListener action) {
        Button button = UiKit.button(getContext(), label, UiKit.FILL, UiKit.SEPIA);
        button.setTextSize(13); button.setPadding(0, 0, 0, 0); button.setOnClickListener(action); return button;
    }
    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) touching = true;
        boolean handled = super.dispatchTouchEvent(event);
        if (event.getActionMasked() == MotionEvent.ACTION_UP || event.getActionMasked() == MotionEvent.ACTION_CANCEL) touching = false;
        return handled;
    }
    private LayoutParams marginTop(int top) {
        LayoutParams params = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT); params.topMargin = UiKit.dp(getContext(), top); return params;
    }
    private int color(String value) { try { return android.graphics.Color.parseColor(value); } catch (Exception e) { return UiKit.SAGE; } }
}
