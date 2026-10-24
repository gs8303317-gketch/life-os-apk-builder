package com.govind.smartcalc.model;

public final class Tool {
    public final String id;
    public final String badge;
    public final String title;
    public final String subtitle;
    public final String category;

    public Tool(String id, String badge, String title, String subtitle, String category) {
        this.id = id;
        this.badge = badge;
        this.title = title;
        this.subtitle = subtitle;
        this.category = category;
    }
}
