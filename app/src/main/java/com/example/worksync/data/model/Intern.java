package com.example.worksync.data.model;

import com.example.worksync.utils.Constants;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.ServerTimestamp;
import java.io.Serializable;

/**
 * Intern enrollment entity stored in Firestore 'interns/{internId}' collection.
 */
public class Intern implements Serializable {

    private String internId; // e.g. WS-2026-0001
    private String uid; // Linked Firebase Auth UID once intern logs in
    private String fullName;
    private String email;
    private String secondaryEmail;
    private String mobileNumber;
    private String departmentId;
    private String departmentName;
    private Timestamp joiningDate;
    private Timestamp startDate;
    private Timestamp endDate;
    private int durationMonths;
    private double hourlyRate;
    private String status; // ACTIVE, INACTIVE, COMPLETED, SUSPENDED
    private int paidLeaveBalance;
    private int emergencyLeaveBalance;

    @ServerTimestamp
    private Timestamp createdAt;
    private String createdBy;

    @ServerTimestamp
    private Timestamp updatedAt;

    public Intern() {
        // Required for Firestore deserialization
        this.hourlyRate = Constants.DEFAULT_HOURLY_RATE;
        this.status = InternStatus.ACTIVE.name();
        this.paidLeaveBalance = Constants.DEFAULT_PAID_LEAVES_PER_MONTH;
        this.emergencyLeaveBalance = Constants.DEFAULT_EMERGENCY_LEAVES_PER_MONTH;
    }

    public String getInternId() {
        return internId;
    }

    public void setInternId(String internId) {
        this.internId = internId;
    }

    public String getUid() {
        return uid;
    }

    public void setUid(String uid) {
        this.uid = uid;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getSecondaryEmail() {
        return secondaryEmail;
    }

    public void setSecondaryEmail(String secondaryEmail) {
        this.secondaryEmail = secondaryEmail;
    }

    public String getMobileNumber() {
        return mobileNumber;
    }

    public void setMobileNumber(String mobileNumber) {
        this.mobileNumber = mobileNumber;
    }

    public String getDepartmentId() {
        return departmentId;
    }

    public void setDepartmentId(String departmentId) {
        this.departmentId = departmentId;
    }

    public String getDepartmentName() {
        return departmentName;
    }

    public void setDepartmentName(String departmentName) {
        this.departmentName = departmentName;
    }

    public Timestamp getJoiningDate() {
        return joiningDate;
    }

    public void setJoiningDate(Timestamp joiningDate) {
        this.joiningDate = joiningDate;
    }

    public Timestamp getStartDate() {
        return startDate;
    }

    public void setStartDate(Timestamp startDate) {
        this.startDate = startDate;
    }

    public Timestamp getEndDate() {
        return endDate;
    }

    public void setEndDate(Timestamp endDate) {
        this.endDate = endDate;
    }

    public int getDurationMonths() {
        return durationMonths;
    }

    public void setDurationMonths(int durationMonths) {
        this.durationMonths = durationMonths;
    }

    public double getHourlyRate() {
        return hourlyRate;
    }

    public void setHourlyRate(double hourlyRate) {
        this.hourlyRate = hourlyRate;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public InternStatus getInternStatus() {
        return InternStatus.fromString(status);
    }

    public int getPaidLeaveBalance() {
        return paidLeaveBalance;
    }

    public void setPaidLeaveBalance(int paidLeaveBalance) {
        this.paidLeaveBalance = paidLeaveBalance;
    }

    public int getEmergencyLeaveBalance() {
        return emergencyLeaveBalance;
    }

    public void setEmergencyLeaveBalance(int emergencyLeaveBalance) {
        this.emergencyLeaveBalance = emergencyLeaveBalance;
    }

    public Timestamp getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Timestamp createdAt) {
        this.createdAt = createdAt;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(String createdBy) {
        this.createdBy = createdBy;
    }

    public Timestamp getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Timestamp updatedAt) {
        this.updatedAt = updatedAt;
    }
}
