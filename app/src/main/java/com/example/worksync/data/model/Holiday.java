package com.example.worksync.data.model;

import java.io.Serializable;

/**
 * Holiday entity stored in Firestore 'holidays/{holidayId}' collection.
 */
public class Holiday implements Serializable {

    private String holidayId;
    private String name;
    private String date; // YYYY-MM-DD
    private boolean isOptional;

    public Holiday() {}

    public Holiday(String holidayId, String name, String date, boolean isOptional) {
        this.holidayId = holidayId;
        this.name = name;
        this.date = date;
        this.isOptional = isOptional;
    }

    public String getHolidayId() {
        return holidayId;
    }

    public void setHolidayId(String holidayId) {
        this.holidayId = holidayId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDate() {
        return date;
    }

    public void setDate(String date) {
        this.date = date;
    }

    public boolean isOptional() {
        return isOptional;
    }

    public void setOptional(boolean optional) {
        isOptional = optional;
    }
}
