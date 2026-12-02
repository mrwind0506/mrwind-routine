package com.mstw.misterwind.model;

public class Tag {
    public long id;
    public String name;
    public String color;
    public long createdAt;

    public Tag() {
    }

    public Tag(long id, String name, String color, long createdAt) {
        this.id = id;
        this.name = name;
        this.color = color;
        this.createdAt = createdAt;
    }
}
