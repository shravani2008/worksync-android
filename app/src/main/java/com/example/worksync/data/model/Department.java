package com.example.worksync.data.model;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.ServerTimestamp;
import java.io.Serializable;

/**
 * Department entity stored in Firestore 'departments/{departmentId}' collection.
 */
public class Department implements Serializable {

    private String departmentId;
    private String name;
    private String code;
    private int activeInternsCount;

    @ServerTimestamp
    private Timestamp createdAt;

    public Department() {}

    public Department(String departmentId, String name, String code) {
        this.departmentId = departmentId;
        this.name = name;
        this.code = code;
        this.activeInternsCount = 0;
    }

    public String getDepartmentId() {
        return departmentId;
    }

    public void setDepartmentId(String departmentId) {
        this.departmentId = departmentId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public int getActiveInternsCount() {
        return activeInternsCount;
    }

    public void setActiveInternsCount(int activeInternsCount) {
        this.activeInternsCount = activeInternsCount;
    }

    public Timestamp getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Timestamp createdAt) {
        this.createdAt = createdAt;
    }

    @Override
    public String toString() {
        return name;
    }
}
