package com.mstw.misterwind.model;

public class TimeSegment {
    public long id;
    public long eventId;
    public long startAt;
    public long endAt;

    public TimeSegment(long startAt, long endAt) {
        this(0, 0, startAt, endAt);
    }

    public TimeSegment(long id, long eventId, long startAt, long endAt) {
        this.id = id;
        this.eventId = eventId;
        this.startAt = startAt;
        this.endAt = endAt;
    }
}
