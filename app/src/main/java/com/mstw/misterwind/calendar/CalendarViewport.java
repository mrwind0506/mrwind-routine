package com.mstw.misterwind.calendar;

import java.time.LocalDate;

/** Date context is independent of the selected presentation and of pixel coordinates. */
public final class CalendarViewport {
    public enum Mode { AGENDA, THREE_DAYS, DAY, MONTH }
    public LocalDate date;
    public Mode mode;

    public CalendarViewport(LocalDate date, Mode mode) {
        this.date = date;
        this.mode = mode;
    }

    public static LocalDate page(LocalDate date, Mode mode, long pages) {
        return mode == Mode.MONTH ? date.plusMonths(pages)
                : date.plusDays(pages * (mode == Mode.THREE_DAYS ? 3 : 1));
    }

    public static LocalDate first(LocalDate center, Mode mode) {
        return mode == Mode.THREE_DAYS ? center.minusDays(1)
                : mode == Mode.MONTH ? center.withDayOfMonth(1) : center;
    }

    /** Rebase every page, keeping pixel coordinates small through arbitrarily long browsing. */
    public static final class Position {
        public LocalDate anchor;
        public double offset;
        public final Mode mode;
        public Position(LocalDate anchor, Mode mode) { this.anchor = anchor; this.mode = mode; }
        public void move(double delta, int width) {
            if (width <= 0) return;
            offset += delta;
            long pages = (long) (offset / width);
            if (pages != 0) {
                anchor = page(anchor, mode, pages);
                offset -= pages * (double) width;
            }
        }
        public LocalDate nearest(int width) {
            return page(anchor, mode, width <= 0 ? 0 : Math.round(offset / width));
        }
        public int snapDistance(int width) {
            return width <= 0 ? 0 : (int) Math.round(Math.round(offset / width) * width - offset);
        }
    }
}
