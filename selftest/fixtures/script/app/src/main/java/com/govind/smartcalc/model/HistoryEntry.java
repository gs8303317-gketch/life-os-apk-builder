package com.govind.smartcalc.model;

public final class HistoryEntry {
    public long id;
    public String tool;
    public String title;
    public String detail;
    public String result;
    public long createdAt;
    public boolean favorite;

    public HistoryEntry() {}

    public HistoryEntry(String tool, String title, String detail, String result) {
        this.tool = tool;
        this.title = title;
        this.detail = detail;
        this.result = result;
        this.createdAt = System.currentTimeMillis();
    }
}
