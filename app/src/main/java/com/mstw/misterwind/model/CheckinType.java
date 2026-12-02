package com.mstw.misterwind.model;

public class CheckinType {
    public long id;
    public String name;
    public String description;
    public String frequency;
    public long tagId;
    public String tagName;
    public String tagColor;
    public boolean needsPhoto;
    public boolean needsNumber;
    public String numberUnit;
    public boolean needsMood;
    public boolean needsTextCounter;
    public long createdAt;
    public int scheduledMinute = -1;
}
