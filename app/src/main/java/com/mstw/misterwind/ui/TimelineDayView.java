package com.mstw.misterwind.ui;

import android.content.ClipData;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.DragEvent;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewParent;
import android.widget.ScrollView;

import com.mstw.misterwind.data.TimeKit;
import com.mstw.misterwind.model.Event;
import com.mstw.misterwind.calendar.EventLanes;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.Layout;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.IdentityHashMap;

/** A phone/desktop friendly 24-hour planning surface with native drag/drop and resize. */
public final class TimelineDayView extends View {
    public interface Listener {
        void onTodoDropped(long todoId, long startAt, long endAt, boolean overlaps);

        void onTodoRangeChanged(Event event, long startAt, long endAt, boolean overlaps);

        void onEventCompletionChanged(Event event, boolean completed);

        void onEventSelected(Event event);

        default void onEventDeleteRequested(Event event) { }
    }

    private enum TouchMode { NONE, MOVE, RESIZE_START, RESIZE_END }

    private static final int SNAP_MINUTES = 30;
    private static final int DEFAULT_DURATION_MINUTES = 60;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<Event> events = new ArrayList<>();
    private final List<BlockHit> hits = new ArrayList<>();
    private LocalDate date = LocalDate.now();
    private Listener listener;
    private float hourHeight;
    private float labelWidth;
    private float gridTop;
    private boolean showAllDayHeader = true;
    private boolean externalTimeScale;
    private boolean navigationGestures;
    private boolean longHeld;
    private Map<Event, int[]> lanes = new IdentityHashMap<>();
    private long dragPreviewStart;
    private long dragTodoId = -1;
    private BlockHit activeHit;
    private TouchMode touchMode = TouchMode.NONE;
    private long previewStart;
    private long previewEnd;
    private float downY;
    private float downX;
    private float touchOffsetY;
    private boolean moved;
    private long lastSnapFeedback = -1;
    private final Runnable longPress = this::openHeldEvent;

    public TimelineDayView(Context context) {
        super(context);
        hourHeight = UiKit.dp(context, 72);
        labelWidth = UiKit.dp(context, 58);
        gridTop = UiKit.dp(context, 52);
        textPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
        setBackground(new DotGridDrawable(getResources().getDisplayMetrics().density));
        setOnDragListener(this::handleDrag);
    }

    public boolean isGestureActive() { return activeHit != null || dragTodoId > 0; }

    /** Browsing swipes work even when they begin over a card. Hold to move/resize. */
    public void setNavigationGestures(boolean enabled) { navigationGestures = enabled; }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setDate(LocalDate date) {
        this.date = date == null ? LocalDate.now() : date;
        invalidate();
    }

    public void setEvents(List<Event> items) {
        events.clear();
        if (items != null) {
            events.addAll(items);
        }
        lanes = EventLanes.arrange(events);
        invalidate();
    }

    public void setMinuteScale(int minutes) {
        if (minutes <= 15) {
            hourHeight = UiKit.dp(getContext(), 92);
        } else if (minutes <= 30) {
            hourHeight = UiKit.dp(getContext(), 72);
        } else {
            hourHeight = UiKit.dp(getContext(), 54);
        }
        requestLayout();
        invalidate();
    }

    public void setShowAllDayHeader(boolean show) {
        showAllDayHeader = show;
        gridTop = UiKit.dp(getContext(), show ? 52 : 20);
        requestLayout();
        invalidate();
    }

    /** Uses a real view-based time column supplied by the parent instead of canvas text. */
    public void setExternalTimeScale(boolean external) {
        externalTimeScale = external;
        labelWidth = UiKit.dp(getContext(), external ? 8 : 58);
        requestLayout();
        invalidate();
    }

    public int getScrollOffsetForMinute(int minute) {
        int safeMinute = Math.max(0, Math.min(24 * 60, minute));
        return Math.max(0, Math.round(yForMinute(safeMinute) - UiKit.dp(getContext(), 8)));
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int desired = Math.round(gridTop + hourHeight * 24f + UiKit.dp(getContext(), 28));
        setMeasuredDimension(width, resolveSize(desired, heightMeasureSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        hits.clear();
        if (showAllDayHeader) drawHeader(canvas);
        drawGrid(canvas);
        drawNowLine(canvas);
        for (Event event : events) {
            drawEvent(canvas, event);
        }
        if (dragTodoId > 0 && dragPreviewStart > 0) {
            drawGhost(canvas, dragPreviewStart, dragPreviewStart + DEFAULT_DURATION_MINUTES * 60_000L);
        }
        if (activeHit != null && moved) {
            drawGhost(canvas, previewStart, previewEnd);
        }
    }

    private void drawHeader(Canvas canvas) {
        paint.setColor(UiKit.PAPER_LIGHT);
        canvas.drawRoundRect(new RectF(labelWidth, UiKit.dp(getContext(), 8), getWidth() - UiKit.dp(getContext(), 10),
                gridTop - UiKit.dp(getContext(), 8)), UiKit.dp(getContext(), 12), UiKit.dp(getContext(), 12), paint);
        textPaint.setTextSize(UiKit.dp(getContext(), 12));
        textPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        textPaint.setColor(UiKit.SEPIA);
        canvas.drawText("全天", UiKit.dp(getContext(), 12), UiKit.dp(getContext(), 31), textPaint);
        textPaint.setTypeface(Typeface.DEFAULT);
        textPaint.setColor(UiKit.MUTED);
        canvas.drawText("把无具体时间的任务留在收集箱", labelWidth + UiKit.dp(getContext(), 12),
                UiKit.dp(getContext(), 31), textPaint);
    }

    private void drawGrid(Canvas canvas) {
        if (!externalTimeScale) {
            paint.setColor(UiKit.PAPER_LIGHT);
            canvas.drawRect(0, 0, labelWidth, getHeight(), paint);
        }
        paint.setColor(UiKit.PAPER_DEEP);
        paint.setStrokeWidth(UiKit.dp(getContext(), 1));
        canvas.drawLine(labelWidth, gridTop, labelWidth, gridTop + 24 * hourHeight, paint);
        if (!externalTimeScale) textPaint.setTextAlign(Paint.Align.RIGHT);
        for (int hour = 0; hour <= 24; hour++) {
            float y = gridTop + hour * hourHeight;
            paint.setColor(hour % 6 == 0 ? 0xB5D8D8D2 : 0x70D8D8D2);
            paint.setStrokeWidth(hour % 6 == 0 ? UiKit.dp(getContext(), 1f) : UiKit.dp(getContext(), .65f));
            canvas.drawLine(labelWidth, y, getWidth() - UiKit.dp(getContext(), 10), y, paint);
            if (!externalTimeScale) {
                textPaint.setTextSize(UiKit.dp(getContext(), hour % 6 == 0 ? 10.5f : 9.5f));
                textPaint.setColor(hour % 6 == 0 ? UiKit.INK : UiKit.SEPIA);
                textPaint.setTypeface(hour % 6 == 0
                        ? Typeface.create(Typeface.DEFAULT, Typeface.BOLD) : Typeface.DEFAULT);
                canvas.drawText(String.format(Locale.CHINA, "%02d:00", hour),
                        labelWidth - UiKit.dp(getContext(), 8), y + UiKit.dp(getContext(), 4), textPaint);
            }
            if (hour < 24) {
                paint.setColor(0x45D8D8D2);
                float halfHourY = y + hourHeight / 2f;
                canvas.drawLine(labelWidth, halfHourY,
                        getWidth() - UiKit.dp(getContext(), 10), halfHourY, paint);
            }
        }
        textPaint.setTextAlign(Paint.Align.LEFT);
    }

    private void drawNowLine(Canvas canvas) {
        if (!date.equals(LocalDate.now())) {
            return;
        }
        LocalTime now = LocalTime.now();
        int minute = now.getHour() * 60 + now.getMinute();
        float y = yForMinute(minute);
        paint.setColor(UiKit.RUST);
        paint.setStrokeWidth(UiKit.dp(getContext(), 1.5f));
        canvas.drawLine(labelWidth - UiKit.dp(getContext(), 5), y, getWidth() - UiKit.dp(getContext(), 10), y, paint);
        canvas.drawCircle(labelWidth, y, UiKit.dp(getContext(), 4), paint);
        textPaint.setColor(UiKit.RUST);
        textPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        textPaint.setTextSize(UiKit.dp(getContext(), 9));
        if (externalTimeScale) {
            textPaint.setTextAlign(Paint.Align.LEFT);
            canvas.drawText(String.format(Locale.CHINA, "%02d:%02d", now.getHour(), now.getMinute()),
                    labelWidth + UiKit.dp(getContext(), 7), y - UiKit.dp(getContext(), 5), textPaint);
        } else {
            textPaint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(String.format(Locale.CHINA, "%02d:%02d", now.getHour(), now.getMinute()),
                    labelWidth - UiKit.dp(getContext(), 8), y - UiKit.dp(getContext(), 5), textPaint);
        }
        textPaint.setTextAlign(Paint.Align.LEFT);
    }

    private void drawEvent(Canvas canvas, Event event) {
        long start = activeHit != null && activeHit.event == event && moved ? previewStart : event.startAt;
        long end = activeHit != null && activeHit.event == event && moved ? previewEnd : event.endAt;
        int startMinute = minuteOnDate(start);
        int endMinute = Math.max(startMinute, minuteOnDateEnd(end));
        float top = yForMinute(startMinute) + UiKit.dp(getContext(), 1);
        float bottom = Math.max(top + UiKit.dp(getContext(), 2), yForMinute(endMinute) - UiKit.dp(getContext(), 1));
        float laneStart = labelWidth + UiKit.dp(getContext(), 2);
        float laneEnd = getWidth() - UiKit.dp(getContext(), 3);
        int[] lane = lanes.get(event);
        if (lane == null) lane = new int[]{0, 1};
        float gap = UiKit.dp(getContext(), 2);
        float laneWidth = (laneEnd - laneStart) / lane[1];
        float left = laneStart + lane[0] * laneWidth + (lane[0] == 0 ? 0 : gap / 2f);
        float right = laneStart + (lane[0] + 1) * laneWidth - (lane[0] == lane[1] - 1 ? 0 : gap / 2f);
        RectF rect = new RectF(left, top, right, bottom);
        int color = parseColor(event.tagColor);
        int cardColor = event.completed ? lighten(lighten(color)) : lighten(color);
        paint.setColor(cardColor);
        if (!event.completed) {
            paint.setShadowLayer(UiKit.dp(getContext(), 5), 0, UiKit.dp(getContext(), 2), 0x22000000);
        }
        canvas.drawRoundRect(rect, UiKit.dp(getContext(), 5), UiKit.dp(getContext(), 5), paint);
        paint.clearShadowLayer();
        paint.setColor(event.completed ? 0xFFCBCFCB : color);
        canvas.drawRoundRect(new RectF(left, top, left + UiKit.dp(getContext(), 4), bottom),
                UiKit.dp(getContext(), 2), UiKit.dp(getContext(), 2), paint);

        canvas.save();canvas.clipRect(rect);
        if (navigationGestures) {
            drawWrappingTitle(canvas, event, rect, start, end);
            canvas.restore();
            hits.add(new BlockHit(event, rect));
            return;
        }
        float checkX = left + UiKit.dp(getContext(), 15);
        float checkY = top + UiKit.dp(getContext(), 18);
        paint.setStyle(event.completed ? Paint.Style.FILL : Paint.Style.STROKE);
        paint.setStrokeWidth(UiKit.dp(getContext(), 1.5f));
        paint.setColor(event.completed ? UiKit.SAGE : color);
        canvas.drawCircle(checkX, checkY, UiKit.dp(getContext(), 6), paint);
        paint.setStyle(Paint.Style.FILL);
        if (event.completed) {
            textPaint.setTextSize(UiKit.dp(getContext(), 9));
            textPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            textPaint.setColor(Color.WHITE);
            canvas.drawText("✓", checkX - UiKit.dp(getContext(), 4), checkY + UiKit.dp(getContext(), 3), textPaint);
        }

        textPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        textPaint.setTextSize(UiKit.dp(getContext(), 13));
        long overdueDays = event.overdueDays(date);
        textPaint.setColor(event.completed ? UiKit.MUTED : overdueDays > 0 ? UiKit.RUST : UiKit.INK);
        textPaint.setStrikeThruText(event.completed);
        String title = ellipsize(event.title, Math.max(2, (int) ((right - left - UiKit.dp(getContext(), 32)) / UiKit.dp(getContext(), 12))));
        canvas.drawText(title, left + UiKit.dp(getContext(), 28), top + UiKit.dp(getContext(), 22), textPaint);
        textPaint.setStrikeThruText(false);
        textPaint.setTypeface(Typeface.DEFAULT);
        textPaint.setTextSize(UiKit.dp(getContext(), 10.5f));
        textPaint.setColor(event.completed ? UiKit.MUTED : overdueDays > 0 ? UiKit.RUST : UiKit.SEPIA);
        canvas.drawText((overdueDays > 0 ? "逾期" + overdueDays + "天 · " : "")
                        + TimeKit.formatTime(start) + " – " + TimeKit.formatTime(end)
                        + (event.isCheckin() ? " · 打卡" : ""),
                left + UiKit.dp(getContext(), 28), top + UiKit.dp(getContext(), 39), textPaint);

        if(event.focusStartAt>0) {
            textPaint.setColor(UiKit.SAGE);textPaint.setTextSize(UiKit.dp(getContext(),10));
            canvas.drawText("专注 "+event.focusTimeRange(),left+UiKit.dp(getContext(),10),top+UiKit.dp(getContext(),55),textPaint);
        }

        if (!event.completed && !event.isCheckin()) {
            paint.setColor(0x55252B2A);
            float center = (left + right) / 2f;
            canvas.drawRoundRect(new RectF(center - UiKit.dp(getContext(), 18), top + UiKit.dp(getContext(), 3),
                    center + UiKit.dp(getContext(), 18), top + UiKit.dp(getContext(), 6)), 4, 4, paint);
            canvas.drawRoundRect(new RectF(center - UiKit.dp(getContext(), 18), bottom - UiKit.dp(getContext(), 6),
                    center + UiKit.dp(getContext(), 18), bottom - UiKit.dp(getContext(), 3)), 4, 4, paint);
        }
        canvas.restore();
        hits.add(new BlockHit(event, rect));
    }

    private void drawWrappingTitle(Canvas canvas, Event event, RectF rect, long start, long end) {
        int padding = UiKit.dp(getContext(), 5);
        int width = Math.max(1, Math.round(rect.right - rect.left) - padding * 2);
        float height = rect.bottom - rect.top;
        if (height < UiKit.dp(getContext(), 12)) return; // The full short-event title is in the header.
        TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        text.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        text.setTextSize(UiKit.dp(getContext(), width < UiKit.dp(getContext(), 70) ? 10 : 12));
        long overdue = event.overdueDays(LocalDate.now());
        text.setColor(event.completed ? UiKit.MUTED : overdue > 0 ? UiKit.RUST : UiKit.INK); text.setStrikeThruText(event.completed);
        int lineHeight = Math.max(1, Math.round(text.getFontSpacing()));
        boolean showTime = height >= UiKit.dp(getContext(), 42);
        boolean showFocus = event.focusStartAt > 0 && height >= UiKit.dp(getContext(), 65);
        int available = Math.max(1, (int) height - padding - (showTime ? UiKit.dp(getContext(), 16) : 0)
                - (showFocus ? UiKit.dp(getContext(), 14) : 0));
        String title = (event.title == null ? "未命名任务" : event.title) + (overdue > 0 ? "\n逾期" + overdue + "天" : "");
        StaticLayout layout = StaticLayout.Builder.obtain(title, 0, title.length(), text, width)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(false)
                .setMaxLines(Math.max(1, available / lineHeight)).build();
        canvas.save(); canvas.translate(rect.left + padding, rect.top + UiKit.dp(getContext(), 2));
        layout.draw(canvas); canvas.restore();
        if (showTime) {
            textPaint.setTextSize(UiKit.dp(getContext(), 9)); textPaint.setTypeface(Typeface.DEFAULT);
            textPaint.setColor(UiKit.SEPIA); textPaint.setStrikeThruText(false);
            canvas.drawText(TimeKit.formatTime(start) + "–" + TimeKit.formatTime(end), rect.left + padding, rect.bottom - UiKit.dp(getContext(), 4), textPaint);
        }
        if (showFocus) {
            textPaint.setColor(UiKit.SAGE);
            canvas.drawText("专注 " + event.focusTimeRange(), rect.left + padding, rect.bottom - UiKit.dp(getContext(), 18), textPaint);
        }
    }

    private void drawGhost(Canvas canvas, long start, long end) {
        int startMinute = minuteOnDate(start);
        int endMinute = Math.max(startMinute + 1, minuteOnDateEnd(end));
        float top = yForMinute(startMinute) + UiKit.dp(getContext(), 1);
        float bottom = Math.max(top + UiKit.dp(getContext(), 2), yForMinute(endMinute) - UiKit.dp(getContext(), 1));
        RectF rect = new RectF(labelWidth + UiKit.dp(getContext(), 2), top,
                getWidth() - UiKit.dp(getContext(), 3), bottom);
        paint.setColor(0x66CFE7D4);
        canvas.drawRoundRect(rect, UiKit.dp(getContext(), 13), UiKit.dp(getContext(), 13), paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(UiKit.dp(getContext(), 3));
        paint.setColor(0xFF237A46);
        canvas.drawRoundRect(rect, UiKit.dp(getContext(), 13), UiKit.dp(getContext(), 13), paint);
        paint.setStyle(Paint.Style.FILL);
        textPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        textPaint.setTextSize(UiKit.dp(getContext(), 11));
        textPaint.setColor(0xFF237A46);
        canvas.drawText(TimeKit.formatTime(start) + " · 松手排程", rect.left + UiKit.dp(getContext(), 12),
                rect.top + UiKit.dp(getContext(), 21), textPaint);
    }

    private boolean handleDrag(View view, DragEvent event) {
        return handleDragAt(event, event.getX(), event.getY(), true);
    }

    /** Paint in the viewport overlay so the preview stays above the inbox and task cards. */
    public boolean drawExternalDragPreview(Canvas canvas, View coordinateSpace) {
        if (dragTodoId <= 0) return false;
        Rect visible = new Rect();
        if (dragPreviewStart > 0 && getLocalVisibleRect(visible)) {
            int[] source = new int[2];
            int[] target = new int[2];
            coordinateSpace.getLocationOnScreen(source);
            getLocationOnScreen(target);
            int save = canvas.save();
            canvas.translate(target[0] - source[0], target[1] - source[1]);
            canvas.clipRect(visible);
            drawGhost(canvas, dragPreviewStart, Math.min(TimeKit.startOfDay(date.plusDays(1)),
                    dragPreviewStart + DEFAULT_DURATION_MINUTES * 60_000L));
            canvas.restoreToCount(save);
        }
        return true;
    }

    /** Receives drag events from an overlay that sits above the collapsible inbox. */
    public boolean handleExternalDrag(DragEvent event, View coordinateSpace) {
        int[] sourceLocation = new int[2];
        int[] targetLocation = new int[2];
        coordinateSpace.getLocationOnScreen(sourceLocation);
        getLocationOnScreen(targetLocation);
        float localX = sourceLocation[0] + event.getX() - targetLocation[0];
        float localY = sourceLocation[1] + event.getY() - targetLocation[1];
        Rect visible = new Rect();
        boolean inside = getLocalVisibleRect(visible) && visible.contains((int) localX, (int) localY);
        return handleDragAt(event, localX, localY, inside);
    }

    private boolean handleDragAt(DragEvent event, float localX, float localY, boolean inside) {
        // End/exit events need cleanup even when Android supplies no clip description.
        if (event.getAction() == DragEvent.ACTION_DRAG_ENDED) {
            clearDrag();
            return true;
        }
        if (event.getAction() == DragEvent.ACTION_DRAG_EXITED) {
            dragPreviewStart = 0;
            invalidate();
            return true;
        }
        if (event.getAction() == DragEvent.ACTION_DRAG_STARTED
                && (event.getClipDescription() == null || !event.getClipDescription().hasMimeType("text/plain"))) {
            return false;
        }
        switch (event.getAction()) {
            case DragEvent.ACTION_DRAG_STARTED:
                // Android does not guarantee ClipData access until ACTION_DROP. For drags
                // started inside this app, localState is the reliable identity channel.
                Object localState = event.getLocalState();
                dragTodoId = localState instanceof Event ? ((Event) localState).id
                        : readTodoId(event.getClipData());
                return dragTodoId > 0;
            case DragEvent.ACTION_DRAG_ENTERED:
                // ENTERED has no usable coordinates; wait for LOCATION before snapping.
                return true;
            case DragEvent.ACTION_DRAG_LOCATION:
                if (dragTodoId <= 0 && event.getLocalState() instanceof Event) {
                    dragTodoId = ((Event) event.getLocalState()).id;
                }
                if (!inside) {
                    dragPreviewStart = 0;
                    invalidate();
                    return true;
                }
                long snappedStart = millisAtY(localY);
                if (snappedStart != dragPreviewStart) snapFeedback(snappedStart);
                dragPreviewStart = snappedStart;
                autoScroll(localY);
                invalidate();
                return true;
            case DragEvent.ACTION_DROP:
                if (!inside) {
                    clearDrag();
                    return false;
                }
                if (dragTodoId <= 0) {
                    dragTodoId = readTodoId(event.getClipData());
                }
                long start = millisAtY(localY);
                long end = Math.min(TimeKit.startOfDay(date.plusDays(1)), start + DEFAULT_DURATION_MINUTES * 60_000L);
                final long todoId = dragTodoId;
                final Listener dropListener = listener;
                final boolean collision = overlaps(todoId, start, end);
                clearDrag();
                if (dropListener != null && todoId > 0) {
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    // The callback rebuilds the view tree. Let Android finish dispatching
                    // this drop before removing its current drag target and source views.
                    post(() -> dropListener.onTodoDropped(todoId, start, end, collision));
                }
                return true;
            default:
                return true;
        }
    }

    private void clearDrag() {
        dragTodoId = -1;
        dragPreviewStart = 0;
        lastSnapFeedback = -1;
        invalidate();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                activeHit = findHit(event.getX(), event.getY());
                if (activeHit == null) {
                    return true;
                }
                downY = event.getY();
                downX = event.getX();
                longHeld = false;
                requestParentTouchInterception(!navigationGestures);
                moved = false;
                lastSnapFeedback = -1;
                previewStart = activeHit.event.startAt;
                previewEnd = activeHit.event.endAt;
                postDelayed(longPress, android.view.ViewConfiguration.getLongPressTimeout());
                float handle = UiKit.dp(getContext(), 13);
                if (activeHit.event.completed || activeHit.event.isCheckin()) {
                    touchMode = TouchMode.NONE;
                } else if (Math.abs(event.getY() - activeHit.rect.top) <= handle) {
                    touchMode = TouchMode.RESIZE_START;
                } else if (Math.abs(event.getY() - activeHit.rect.bottom) <= handle) {
                    touchMode = TouchMode.RESIZE_END;
                } else {
                    touchMode = TouchMode.MOVE;
                    touchOffsetY = event.getY() - activeHit.rect.top;
                }
                return true;
            case MotionEvent.ACTION_MOVE:
                if (navigationGestures && !longHeld) {
                    if (Math.abs(event.getX() - downX) > UiKit.dp(getContext(), 8)
                            || Math.abs(event.getY() - downY) > UiKit.dp(getContext(), 8)) {
                        removeCallbacks(longPress); activeHit = null; touchMode = TouchMode.NONE;
                        requestParentTouchInterception(false);
                    }
                    return true;
                }
                if (Math.abs(event.getX() - downX) > UiKit.dp(getContext(), 8)
                        || Math.abs(event.getY() - downY) > UiKit.dp(getContext(), 8)) removeCallbacks(longPress);
                if (Math.abs(event.getX() - downX) > Math.abs(event.getY() - downY)) return true;
                if (activeHit == null || touchMode == TouchMode.NONE) {
                    return true;
                }
                if (!moved && Math.abs(event.getY() - downY) > UiKit.dp(getContext(), 5)) {
                    moved = true;
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                }
                autoScroll(event.getY());
                long duration = Math.max(60_000L, activeHit.event.endAt - activeHit.event.startAt);
                if (touchMode == TouchMode.MOVE) {
                    float topY = event.getY() - touchOffsetY;
                    previewStart = millisAtY(topY);
                    previewEnd = Math.min(TimeKit.startOfDay(date.plusDays(1)), previewStart + duration);
                    previewStart = Math.max(TimeKit.startOfDay(date), previewEnd - duration);
                } else if (touchMode == TouchMode.RESIZE_START) {
                    previewStart = Math.min(millisAtY(event.getY()), previewEnd - SNAP_MINUTES * 60_000L);
                } else {
                    previewEnd = Math.max(millisAtY(event.getY()), previewStart + SNAP_MINUTES * 60_000L);
                    previewEnd = Math.min(TimeKit.startOfDay(date.plusDays(1)), previewEnd);
                }
                long feedbackPoint = touchMode == TouchMode.RESIZE_END ? previewEnd : previewStart;
                snapFeedback(feedbackPoint);
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                removeCallbacks(longPress);
                final BlockHit finishedHit = activeHit;
                final boolean deleteSwipe = !navigationGestures && event.getX() - downX < -UiKit.dp(getContext(), 64)
                        && Math.abs(event.getY() - downY) < UiKit.dp(getContext(), 32);
                final boolean rangeChanged = moved && touchMode != TouchMode.NONE;
                final long finishedStart = previewStart;
                final long finishedEnd = previewEnd;
                final Listener finishedListener = listener;
                // Callbacks may synchronously detach this view. Release the parent and
                // reset the gesture first, including when Android cancels the gesture.
                activeHit = null;
                touchMode = TouchMode.NONE;
                moved = false;
                lastSnapFeedback = -1;
                requestParentTouchInterception(false);
                invalidate();
                if (event.getActionMasked() == MotionEvent.ACTION_UP
                        && finishedHit != null && finishedListener != null) {
                    if (deleteSwipe) {
                        finishedListener.onEventDeleteRequested(finishedHit.event);
                    } else if (rangeChanged) {
                        finishedListener.onTodoRangeChanged(finishedHit.event, finishedStart, finishedEnd,
                                overlaps(finishedHit.event.id, finishedStart, finishedEnd));
                    } else if (longHeld && navigationGestures) {
                        // A held card with no movement has no mutation to save.
                    } else if (!navigationGestures && finishedHit.completionContains(downX, downY, UiKit.dp(getContext(), 32))) {
                        performClick();
                        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                        finishedListener.onEventCompletionChanged(finishedHit.event, !finishedHit.event.completed);
                    } else {
                        performClick();
                        finishedListener.onEventSelected(finishedHit.event);
                    }
                }
                return true;
            default:
                return true;
        }
    }

    private void requestParentTouchInterception(boolean disallow) {
        ViewParent parent = getParent();
        if (parent != null) parent.requestDisallowInterceptTouchEvent(disallow);
    }

    private void openHeldEvent() {
        if (activeHit == null || moved) return;
        if (navigationGestures && !activeHit.event.completed && !activeHit.event.isCheckin()) {
            longHeld = true; requestParentTouchInterception(true);
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); return;
        }
        Event selected = activeHit.event;
        activeHit = null;
        touchMode = TouchMode.NONE;
        requestParentTouchInterception(false);
        if (listener != null) listener.onEventSelected(selected);
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(longPress);
        super.onDetachedFromWindow();
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    private BlockHit findHit(float x, float y) {
        for (int i = hits.size() - 1; i >= 0; i--) {
            BlockHit hit = hits.get(i);
            if (hit.rect.contains(x, y)) {
                return hit;
            }
        }
        return null;
    }

    private void autoScroll(float localY) {
        ScrollView scrollView = parentScrollView();
        if (scrollView == null) return;
        int[] viewLocation = new int[2];
        int[] scrollLocation = new int[2];
        getLocationOnScreen(viewLocation);
        scrollView.getLocationOnScreen(scrollLocation);
        float screenY = viewLocation[1] + localY;
        float top = scrollLocation[1] + UiKit.dp(getContext(), 70);
        float bottom = scrollLocation[1] + scrollView.getHeight() - UiKit.dp(getContext(), 70);
        if (screenY < top) {
            scrollView.smoothScrollBy(0, -UiKit.dp(getContext(), 24));
        } else if (screenY > bottom) {
            scrollView.smoothScrollBy(0, UiKit.dp(getContext(), 24));
        }
    }

    private ScrollView parentScrollView() {
        ViewParent parent = getParent();
        while (parent != null) {
            if (parent instanceof ScrollView) return (ScrollView) parent;
            parent = parent.getParent();
        }
        return null;
    }

    private boolean overlaps(long ignoredId, long start, long end) {
        for (Event event : events) {
            if (event.id != ignoredId && event.startAt < end && event.endAt > start) {
                return true;
            }
        }
        return false;
    }

    private long millisAtY(float y) {
        float minutes = (y - gridTop) / hourHeight * 60f;
        int snapped = Math.round(minutes / SNAP_MINUTES) * SNAP_MINUTES;
        snapped = Math.max(0, Math.min(24 * 60 - SNAP_MINUTES, snapped));
        return TimeKit.startOfDay(date) + snapped * 60_000L;
    }

    private void snapFeedback(long snappedAt) {
        if (snappedAt == lastSnapFeedback) return;
        lastSnapFeedback = snappedAt;
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
    }

    private float yForMinute(int minute) {
        return gridTop + minute / 60f * hourHeight;
    }

    private int minuteOnDate(long millis) {
        if (millis <= TimeKit.startOfDay(date)) return 0;
        if (millis >= TimeKit.startOfDay(date.plusDays(1))) return 24 * 60;
        LocalTime time = TimeKit.timeOf(millis);
        return time.getHour() * 60 + time.getMinute();
    }

    private int minuteOnDateEnd(long millis) {
        if (millis >= TimeKit.startOfDay(date.plusDays(1))) return 24 * 60;
        return minuteOnDate(millis);
    }

    private long readTodoId(ClipData data) {
        if (data == null || data.getItemCount() == 0) return -1;
        try {
            return Long.parseLong(String.valueOf(data.getItemAt(0).getText()));
        } catch (Exception ignored) {
            return -1;
        }
    }

    private int parseColor(String value) {
        try {
            return Color.parseColor(value);
        } catch (Exception ignored) {
            return UiKit.SAGE;
        }
    }

    private int lighten(int color) {
        int surface=UiKit.PAPER_LIGHT;
        return Color.rgb((Color.red(color)+Color.red(surface)*3)/4,
                (Color.green(color)+Color.green(surface)*3)/4,
                (Color.blue(color)+Color.blue(surface)*3)/4);
    }

    private String ellipsize(String value, int max) {
        String text = value == null ? "未命名任务" : value;
        return text.length() <= max ? text : text.substring(0, Math.max(1, max - 1)) + "…";
    }

    private static final class BlockHit {
        final Event event;
        final RectF rect;

        BlockHit(Event event, RectF rect) {
            this.event = event;
            this.rect = rect;
        }

        boolean completionContains(float x, float y, float hitSize) {
            return x >= rect.left && x <= rect.left + hitSize
                    && y >= rect.top && y <= rect.top + hitSize;
        }
    }
}
