package com.mstw.misterwind.model;

import java.util.ArrayList;
import java.util.List;

public class Event {
    public static final String KIND_SCHEDULE = "SCHEDULE";
    public static final String KIND_TODO = "TODO";

    public long id;
    public String title;
    public String notes;
    public String kind;
    public String mode;
    public long startAt;
    public long endAt;
    public String recurrenceLabel;
    public int reminderOffsetMinutes;
    public long reminderAt;
    public boolean completed;
    public boolean important;
    public long tagId;
    public String tagName;
    public String tagColor;
    public long sortIndex;
    public long createdAt;
    public long updatedAt;
    public String timezone;
    public String syncId;
    public long syncVersion;
    public String syncState;
    public long deletedAt;
    public long originalScheduledAt;
    public long focusStartAt;
    public long focusEndAt;
    public long focusDurationMs;
    public long checkinTypeId;
    public boolean allDay;

    public String focusTimeRange() {
        if(focusStartAt<=0 || focusEndAt<=0)return "";
        java.time.ZoneId zone=java.time.ZoneId.systemDefault();
        java.time.ZonedDateTime start=java.time.Instant.ofEpochMilli(focusStartAt).atZone(zone);
        java.time.ZonedDateTime end=java.time.Instant.ofEpochMilli(focusEndAt).atZone(zone);
        java.time.format.DateTimeFormatter format=java.time.format.DateTimeFormatter.ofPattern(
                start.toLocalDate().equals(end.toLocalDate())?"HH:mm:ss":"MM-dd HH:mm:ss");
        return start.format(format)+" – "+end.format(format);
    }

    public boolean isCheckin() { return checkinTypeId > 0; }

    public long overdueDays(java.time.LocalDate day) {
        if (!isTodo() || completed || originalScheduledAt <= 0) return 0;
        return Math.max(0, java.time.temporal.ChronoUnit.DAYS.between(
                com.mstw.misterwind.data.TimeKit.dateOf(originalScheduledAt), day));
    }
    public final List<TimeSegment> segments = new ArrayList<>();

    public boolean isTodo() {
        return KIND_TODO.equals(kind);
    }

    public boolean hasReminder() {
        return reminderOffsetMinutes >= 0 && reminderAt > 0;
    }

    public boolean isScheduledTodo() {
        return isTodo() && startAt > 0 && endAt > startAt;
    }

    public Event copyAt(long occurrenceStart, long occurrenceEnd) {
        Event copy = new Event();
        copy.id = id;
        copy.title = title;
        copy.notes = notes;
        copy.kind = kind;
        copy.mode = mode;
        copy.startAt = occurrenceStart;
        copy.endAt = occurrenceEnd;
        copy.recurrenceLabel = recurrenceLabel;
        copy.reminderOffsetMinutes = reminderOffsetMinutes;
        copy.reminderAt = reminderAt;
        copy.completed = completed;
        copy.important = important;
        copy.tagId = tagId;
        copy.tagName = tagName;
        copy.tagColor = tagColor;
        copy.sortIndex = sortIndex;
        copy.createdAt = createdAt;
        copy.updatedAt = updatedAt;
        copy.timezone = timezone;
        copy.syncId = syncId;
        copy.syncVersion = syncVersion;
        copy.syncState = syncState;
        copy.deletedAt = deletedAt;
        copy.originalScheduledAt = originalScheduledAt;
        copy.focusStartAt = focusStartAt;
        copy.focusEndAt = focusEndAt;
        copy.focusDurationMs = focusDurationMs;
        copy.checkinTypeId = checkinTypeId;
        copy.allDay = allDay;
        copy.segments.addAll(segments);
        return copy;
    }
}
