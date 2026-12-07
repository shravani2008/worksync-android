package com.example.worksync.data.model;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.ServerTimestamp;
import java.io.Serializable;

/**
 * Attendance record entity stored in Firestore 'attendance/{attendanceId}' collection.
 * ID format: {internId}_{YYYY-MM-DD}
 */
public class AttendanceRecord implements Serializable {

    private String attendanceId;
    private String internId;
    private String internName;
    private String departmentId;
    private String date; // YYYY-MM-DD
    private Timestamp checkInTime;
    private Timestamp checkOutTime;
    private long totalMinutes;
    private double applicableHourlyRate;
    private String workType;
    private String workTypeLabel;
    private String projectName;
    private String status; // NOT_CHECKED_IN, CHECKED_IN, COMPLETED, INCOMPLETE, CORRECTION_PENDING
    private String entryQrSessionId;
    private String exitQrSessionId;
    private boolean isCorrected;
    private String correctionReason;
    private String correctedBy;
    private Timestamp correctedAt;

    @ServerTimestamp
    private Timestamp createdAt;

    @ServerTimestamp
    private Timestamp updatedAt;

    public AttendanceRecord() {
        this.status = AttendanceStatus.NOT_CHECKED_IN.name();
        this.isCorrected = false;
        this.totalMinutes = 0;
        this.applicableHourlyRate = 70.0;
        this.workType = null;
        this.workTypeLabel = null;
        this.projectName = "";
    }

    public double getApplicableHourlyRate() {
        return applicableHourlyRate;
    }

    public void setApplicableHourlyRate(double applicableHourlyRate) {
        this.applicableHourlyRate = applicableHourlyRate;
    }

    public String getWorkType() {
        return workType;
    }

    public void setWorkType(String workType) {
        this.workType = workType;
    }

    public String getWorkTypeLabel() {
        return workTypeLabel;
    }

    public void setWorkTypeLabel(String workTypeLabel) {
        this.workTypeLabel = workTypeLabel;
    }

    public String getProjectName() {
        return projectName;
    }

    public void setProjectName(String projectName) {
        this.projectName = projectName;
    }

    public String getFormattedWorkSummary() {
        return WorkType.formatSummary(workType, workTypeLabel, applicableHourlyRate, projectName);
    }

    public String getAttendanceId() {
        return attendanceId;
    }

    public void setAttendanceId(String attendanceId) {
        this.attendanceId = attendanceId;
    }

    public String getInternId() {
        return internId;
    }

    public void setInternId(String internId) {
        this.internId = internId;
    }

    public String getInternName() {
        return internName;
    }

    public void setInternName(String internName) {
        this.internName = internName;
    }

    public String getDepartmentId() {
        return departmentId;
    }

    public void setDepartmentId(String departmentId) {
        this.departmentId = departmentId;
    }

    public String getDate() {
        return date;
    }

    public void setDate(String date) {
        this.date = date;
    }

    public Timestamp getCheckInTime() {
        return checkInTime;
    }

    public void setCheckInTime(Timestamp checkInTime) {
        this.checkInTime = checkInTime;
    }

    public Timestamp getCheckOutTime() {
        return checkOutTime;
    }

    public void setCheckOutTime(Timestamp checkOutTime) {
        this.checkOutTime = checkOutTime;
    }

    public long getTotalMinutes() {
        return totalMinutes;
    }

    public void setTotalMinutes(long totalMinutes) {
        this.totalMinutes = totalMinutes;
    }

    public double getTotalHours() {
        return totalMinutes / 60.0;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public AttendanceStatus getAttendanceStatus() {
        return AttendanceStatus.fromString(status);
    }

    public String getEntryQrSessionId() {
        return entryQrSessionId;
    }

    public void setEntryQrSessionId(String entryQrSessionId) {
        this.entryQrSessionId = entryQrSessionId;
    }

    public String getExitQrSessionId() {
        return exitQrSessionId;
    }

    public void setExitQrSessionId(String exitQrSessionId) {
        this.exitQrSessionId = exitQrSessionId;
    }

    public boolean isCorrected() {
        return isCorrected;
    }

    public void setCorrected(boolean corrected) {
        isCorrected = corrected;
    }

    public String getCorrectionReason() {
        return correctionReason;
    }

    public void setCorrectionReason(String correctionReason) {
        this.correctionReason = correctionReason;
    }

    public String getCorrectedBy() {
        return correctedBy;
    }

    public void setCorrectedBy(String correctedBy) {
        this.correctedBy = correctedBy;
    }

    public Timestamp getCorrectedAt() {
        return correctedAt;
    }

    public void setCorrectedAt(Timestamp correctedAt) {
        this.correctedAt = correctedAt;
    }

    public Timestamp getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Timestamp createdAt) {
        this.createdAt = createdAt;
    }

    public Timestamp getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Timestamp updatedAt) {
        this.updatedAt = updatedAt;
    }
}
