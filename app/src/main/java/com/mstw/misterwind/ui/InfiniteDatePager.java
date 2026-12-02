package com.mstw.misterwind.ui;

import android.content.Context;
import android.view.*;
import android.widget.*;
import com.mstw.misterwind.calendar.CalendarViewport;
import java.time.LocalDate;
import java.util.*;

/** Five recycled pages; one gesture owner and one vertical scroll for ruler and all day columns. */
public final class InfiniteDatePager extends LinearLayout {
    public interface Factory {
        Page create(LocalDate center);
        void onPosition(LocalDate anchor, double fraction, LocalDate nearest);
    }
    public static final class Page {
        public final View body, header;
        public Page(View body, View header) { this.body = body; this.header = header; }
    }
    private final CalendarViewport.Position position;
    private final Factory factory;
    private final Track bodies, headings;
    private final Map<LocalDate, Page> pages = new HashMap<>();
    private final OverScroller scroller;
    private final int slop, minVelocity, maxVelocity;
    public final ScrollView vertical;
    private VelocityTracker velocity;
    private float downX, downY, lastX;
    private int lastScrollX, pointerId;
    private boolean horizontal, verticalGesture, snapping;

    public InfiniteDatePager(Context context, LocalDate date, CalendarViewport.Mode mode,
                             int headerHeight, int bodyHeight, View ruler, Factory factory) {
        super(context);
        this.factory = factory;
        position = new CalendarViewport.Position(mode == CalendarViewport.Mode.MONTH ? date.withDayOfMonth(1) : date, mode);
        setOrientation(VERTICAL); setClipChildren(true);
        scroller = new OverScroller(context);
        ViewConfiguration config = ViewConfiguration.get(context);
        slop = config.getScaledTouchSlop(); minVelocity = config.getScaledMinimumFlingVelocity();
        maxVelocity = config.getScaledMaximumFlingVelocity();
        headings = new Track(context, true);
        bodies = new Track(context, false);
        if (headerHeight > 0) {
            LinearLayout header = UiKit.horizontal(context);
            TextView label = UiKit.text(context, "全天\n\n短日程", 9, UiKit.SEPIA, 0);
            label.setGravity(Gravity.CENTER); label.setContentDescription("全天任务和短日程的完整标题");
            header.addView(label, new LayoutParams(UiKit.dp(context, 42), LayoutParams.MATCH_PARENT));
            header.addView(headings, new LayoutParams(0, LayoutParams.MATCH_PARENT, 1));
            addView(header, new LayoutParams(LayoutParams.MATCH_PARENT, UiKit.dp(context, headerHeight)));
        }
        if (ruler == null) {
            vertical = null;
            addView(bodies, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));
        } else {
            vertical = new ScrollView(context); vertical.setFillViewport(false);
            vertical.setOverScrollMode(View.OVER_SCROLL_NEVER);
            LinearLayout row = UiKit.horizontal(context); row.setGravity(Gravity.TOP);
            row.addView(ruler, new LayoutParams(UiKit.dp(context, 42), bodyHeight));
            row.addView(bodies, new LayoutParams(0, bodyHeight, 1));
            vertical.addView(row);
            addView(vertical, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));
        }
        refill();
    }

    public boolean isMoving() { return horizontal || !scroller.isFinished(); }
    public LocalDate currentDate() { return position.nearest(bodies.getWidth()); }
    public Collection<Page> loadedPages() { return new ArrayList<>(pages.values()); }
    public void stopAtBoundary() {
        scroller.abortAnimation(); horizontal = false; snapping = true; releaseVelocity();
        requestParent(false); move(position.snapDistance(bodies.getWidth()));
    }

    private void refill() {
        Set<LocalDate> wanted = new LinkedHashSet<>();
        for (int i = -2; i <= 2; i++) wanted.add(CalendarViewport.page(position.anchor, position.mode, i));
        for (LocalDate key : new ArrayList<>(pages.keySet())) if (!wanted.contains(key)) {
            Page page = pages.remove(key); bodies.removeView(page.body);
            if (page.header != null) headings.removeView(page.header);
        }
        for (LocalDate key : wanted) if (!pages.containsKey(key)) {
            Page page = factory.create(key); pages.put(key, page); bodies.addView(page.body);
            if (page.header != null) headings.addView(page.header);
            if (bodies.getMeasuredWidth() > 0) {
                page.body.measure(MeasureSpec.makeMeasureSpec(bodies.getMeasuredWidth(), MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(bodies.getMeasuredHeight(), MeasureSpec.EXACTLY));
                if (page.header != null) page.header.measure(MeasureSpec.makeMeasureSpec(headings.getMeasuredWidth(), MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(headings.getMeasuredHeight(), MeasureSpec.EXACTLY));
            }
        }
        bodies.requestLayout(); headings.requestLayout();
    }

    private void move(double delta) {
        LocalDate before = position.anchor;
        position.move(delta, bodies.getWidth());
        if (!before.equals(position.anchor)) refill();
        bodies.place(); headings.place();
        int width = bodies.getWidth();
        factory.onPosition(position.anchor, width == 0 ? 0 : position.offset / width, position.nearest(width));
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                horizontal = false; verticalGesture = false;
                downX = lastX = event.getX(); downY = event.getY(); pointerId = event.getPointerId(0);
                if (velocity != null) velocity.recycle();
                velocity = VelocityTracker.obtain(); velocity.addMovement(event);
                boolean running = !scroller.isFinished(); scroller.abortAnimation();
                if (running) { horizontal = true; return true; }
                break;
            case MotionEvent.ACTION_MOVE:
                if (velocity != null) velocity.addMovement(event);
                float dx = event.getX() - downX, dy = event.getY() - downY;
                if (!horizontal && !verticalGesture && Math.max(Math.abs(dx), Math.abs(dy)) > slop) {
                    if (Math.abs(dx) > Math.abs(dy) * 1.15f) {
                        horizontal = true;
                        requestParent(true);
                        return true;
                    }
                    verticalGesture = true;
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                releaseVelocity();
                break;
        }
        return horizontal;
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (velocity != null) velocity.addMovement(event);
        int index = event.findPointerIndex(pointerId);
        if (index < 0) index = 0;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                return true;
            case MotionEvent.ACTION_MOVE:
                float x = event.getX(index);
                move(lastX - x); lastX = x;
                return true;
            case MotionEvent.ACTION_POINTER_UP:
                if (event.getPointerId(event.getActionIndex()) == pointerId) {
                    int next = event.getActionIndex() == 0 ? 1 : 0;
                    pointerId = event.getPointerId(next); lastX = event.getX(next);
                }
                return true;
            case MotionEvent.ACTION_UP:
                int speed = 0;
                if (velocity != null) { velocity.computeCurrentVelocity(1000, maxVelocity); speed = Math.round(-velocity.getXVelocity(pointerId)); }
                horizontal = false; requestParent(false);
                if (Math.abs(speed) >= minVelocity) {
                    snapping = false; lastScrollX = 0;
                    scroller.fling(0, 0, speed, 0, Integer.MIN_VALUE / 2, Integer.MAX_VALUE / 2, 0, 0);
                    postInvalidateOnAnimation();
                } else snap();
                releaseVelocity(); return true;
            case MotionEvent.ACTION_CANCEL:
                horizontal = false; requestParent(false);
                releaseVelocity(); snap(); return true;
            default: return true;
        }
    }

    private void snap() {
        int delta = position.snapDistance(bodies.getWidth());
        if (delta == 0) { move(0); return; }
        snapping = true; lastScrollX = 0;
        scroller.startScroll(0, 0, delta, 0, 180 + Math.min(140, Math.abs(delta) / 3));
        postInvalidateOnAnimation();
    }

    @Override public void computeScroll() {
        if (scroller.computeScrollOffset()) {
            int x = scroller.getCurrX(); move(x - lastScrollX); lastScrollX = x;
            postInvalidateOnAnimation();
        } else if (!horizontal && !snapping && Math.abs(position.offset) > 0.01) snap();
    }

    private void releaseVelocity() { if (velocity != null) { velocity.recycle(); velocity = null; } }
    private void requestParent(boolean disallow) {
        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(disallow);
    }
    @Override protected void onDetachedFromWindow() {
        scroller.abortAnimation(); releaseVelocity(); super.onDetachedFromWindow();
    }
    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        if (oldW > 0 && w != oldW) { scroller.abortAnimation(); position.anchor = currentDate(); position.offset = 0; refill(); }
    }

    private final class Track extends ViewGroup {
        private final boolean header;
        Track(Context context, boolean header) { super(context); this.header = header; setClipChildren(true); }
        @Override protected void onMeasure(int w, int h) {
            int width = MeasureSpec.getSize(w), height = MeasureSpec.getSize(h);
            setMeasuredDimension(width, height);
            for (int i = 0; i < getChildCount(); i++) getChildAt(i).measure(
                    MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
        }
        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) { place(); }
        void place() {
            int width = getMeasuredWidth(); if (width == 0) return;
            for (Map.Entry<LocalDate, Page> entry : pages.entrySet()) {
                int index = 0;
                while (index < 2 && CalendarViewport.page(position.anchor, position.mode, index).isBefore(entry.getKey())) index++;
                while (index > -2 && CalendarViewport.page(position.anchor, position.mode, index).isAfter(entry.getKey())) index--;
                View view = header ? entry.getValue().header : entry.getValue().body;
                if (view != null) {
                    // Layout stays fixed during each page; GPU translation follows the finger exactly.
                    int left = index * width;
                    if (view.getLeft() != left || view.getWidth() != width || view.getHeight() != getMeasuredHeight())
                        view.layout(left, 0, left + width, getMeasuredHeight());
                    view.setTranslationX((float) -position.offset);
                    boolean visible = left - position.offset < width && left + width - position.offset > 0;
                    view.setImportantForAccessibility(visible ? View.IMPORTANT_FOR_ACCESSIBILITY_AUTO : View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
                }
            }
        }
    }
}
