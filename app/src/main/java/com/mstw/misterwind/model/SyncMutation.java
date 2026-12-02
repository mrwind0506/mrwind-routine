package com.mstw.misterwind.model;

public class SyncMutation {
    public long queueId;
    public long eventId;
    public String operation;
    public String payload;
    public int attempts;
}
