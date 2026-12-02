package com.mstw.misterwind.data;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class TimeKit {
    private static final ZoneId ZONE = ZoneId.systemDefault();
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.CHINA);
    private static final DateTimeFormatter SHORT_DATE = DateTimeFormatter.ofPattern("MM/dd", Locale.CHINA);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA);
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("MM/dd HH:mm", Locale.CHINA);

    private TimeKit() {
    }

    public static long now() {
        return System.currentTimeMillis();
    }

    public static LocalDate parseDate(String value) {
        return LocalDate.parse(value.trim(), DATE);
    }

    public static LocalTime parseTime(String value) {
        return LocalTime.parse(value.trim(), TIME);
    }

    public static long toMillis(LocalDate date, LocalTime time) {
        return LocalDateTime.of(date, time).atZone(ZONE).toInstant().toEpochMilli();
    }

    public static LocalDate dateOf(long millis) {
        return Instant.ofEpochMilli(millis).atZone(ZONE).toLocalDate();
    }

    public static LocalTime timeOf(long millis) {
        return Instant.ofEpochMilli(millis).atZone(ZONE).toLocalTime();
    }

    public static long startOfDay(LocalDate date) {
        return date.atStartOfDay(ZONE).toInstant().toEpochMilli();
    }

    public static long endOfDay(LocalDate date) {
        return date.plusDays(1).atStartOfDay(ZONE).toInstant().toEpochMilli() - 1;
    }

    public static long startOfWeek(LocalDate date) {
        LocalDate monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        return startOfDay(monday);
    }

    public static long endOfWeek(LocalDate date) {
        LocalDate monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        return endOfDay(monday.plusDays(6));
    }

    public static long startOfMonth(LocalDate date) {
        return startOfDay(date.withDayOfMonth(1));
    }

    public static long endOfMonth(LocalDate date) {
        return endOfDay(date.withDayOfMonth(1).plusMonths(1).minusDays(1));
    }

    public static String todayDateText() {
        return LocalDate.now(ZONE).format(DATE);
    }

    public static String currentTimeText() {
        return LocalTime.now(ZONE).withSecond(0).withNano(0).format(TIME);
    }

    public static String formatDate(long millis) {
        return dateOf(millis).format(DATE);
    }

    public static String formatShortDate(long millis) {
        return dateOf(millis).format(SHORT_DATE);
    }

    public static String formatTime(long millis) {
        return timeOf(millis).format(TIME);
    }

    public static String formatDateTime(long millis) {
        return Instant.ofEpochMilli(millis).atZone(ZONE).format(DATE_TIME);
    }

    public static String formatDateInput(LocalDate date) {
        return date.format(DATE);
    }

    public static String formatTimeInput(LocalTime time) {
        return time.withSecond(0).withNano(0).format(TIME);
    }

    public static long daysUntil(long targetDateMillis) {
        LocalDate today = LocalDate.now(ZONE);
        LocalDate target = dateOf(targetDateMillis);
        return java.time.temporal.ChronoUnit.DAYS.between(today, target);
    }

    public static List<LocalTime[]> parseIntervals(String value) {
        List<LocalTime[]> intervals = new ArrayList<>();
        String[] pieces = value.split(";");
        for (String piece : pieces) {
            String trimmed = piece.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            String[] bounds = trimmed.split("-");
            if (bounds.length != 2) {
                throw new DateTimeParseException("时间段格式应为 HH:mm-HH:mm", trimmed, 0);
            }
            LocalTime start = parseTime(bounds[0]);
            LocalTime end = parseTime(bounds[1]);
            if (!end.isAfter(start)) {
                throw new DateTimeParseException("结束时间必须晚于开始时间", trimmed, 0);
            }
            intervals.add(new LocalTime[]{start, end});
        }
        if (intervals.isEmpty()) {
            throw new DateTimeParseException("至少填写一个时间段", value, 0);
        }
        return intervals;
    }

    public static String eventTimeText(List<com.mstw.misterwind.model.TimeSegment> segments, long startAt, long endAt) {
        if (segments != null && !segments.isEmpty()) {
            if (segments.size() == 1) {
                return segmentText(segments.get(0));
            }
            StringBuilder builder = new StringBuilder();
            for (int i = 0; i < Math.min(segments.size(), 3); i++) {
                if (i > 0) {
                    builder.append(" / ");
                }
                builder.append(segmentText(segments.get(i)));
            }
            if (segments.size() > 3) {
                builder.append(" ...共").append(segments.size()).append("段");
            }
            return builder.toString();
        }
        if (startAt <= 0) {
            return "未定时间";
        }
        if (endAt > startAt) {
            return formatDateTime(startAt) + "-" + formatTime(endAt);
        }
        return formatDateTime(startAt);
    }

    public static String segmentText(com.mstw.misterwind.model.TimeSegment segment) {
        if (segment.endAt <= segment.startAt) {
            return formatDateTime(segment.startAt);
        }
        if (dateOf(segment.startAt).equals(dateOf(segment.endAt))) {
            return formatDateTime(segment.startAt) + "-" + formatTime(segment.endAt);
        }
        return formatDateTime(segment.startAt) + " - " + formatDateTime(segment.endAt);
    }
}
