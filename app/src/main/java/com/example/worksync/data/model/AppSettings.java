package com.example.worksync.data.model;

import com.example.worksync.utils.Constants;
import java.io.Serializable;

/**
 * Global application settings stored in Firestore 'app_settings/global'.
 */
public class AppSettings implements Serializable {

    private double defaultHourlyRate;
    private String currencySymbol;
    private int workDayStartHour;
    private int workDayEndHour;
    private int minWorkMinutesForHalfDay;
    private int minWorkMinutesForFullDay;
    private int qrSessionDurationSeconds;
    private String companyName;
    private long currentEnrollmentSequence;

    public AppSettings() {
        this.defaultHourlyRate = Constants.DEFAULT_HOURLY_RATE;
        this.currencySymbol = Constants.DEFAULT_CURRENCY;
        this.workDayStartHour = 9;
        this.workDayEndHour = 18;
        this.minWorkMinutesForHalfDay = 240; // 4 hours
        this.minWorkMinutesForFullDay = 480; // 8 hours
        this.qrSessionDurationSeconds = Constants.QR_SESSION_VALIDITY_SECONDS;
        this.companyName = "WorkSync Inc.";
        this.currentEnrollmentSequence = 0;
    }

    public double getDefaultHourlyRate() {
        return defaultHourlyRate;
    }

    public void setDefaultHourlyRate(double defaultHourlyRate) {
        this.defaultHourlyRate = defaultHourlyRate;
    }

    public String getCurrencySymbol() {
        return currencySymbol;
    }

    public void setCurrencySymbol(String currencySymbol) {
        this.currencySymbol = currencySymbol;
    }

    public int getWorkDayStartHour() {
        return workDayStartHour;
    }

    public void setWorkDayStartHour(int workDayStartHour) {
        this.workDayStartHour = workDayStartHour;
    }

    public int getWorkDayEndHour() {
        return workDayEndHour;
    }

    public void setWorkDayEndHour(int workDayEndHour) {
        this.workDayEndHour = workDayEndHour;
    }

    public int getMinWorkMinutesForHalfDay() {
        return minWorkMinutesForHalfDay;
    }

    public void setMinWorkMinutesForHalfDay(int minWorkMinutesForHalfDay) {
        this.minWorkMinutesForHalfDay = minWorkMinutesForHalfDay;
    }

    public int getMinWorkMinutesForFullDay() {
        return minWorkMinutesForFullDay;
    }

    public void setMinWorkMinutesForFullDay(int minWorkMinutesForFullDay) {
        this.minWorkMinutesForFullDay = minWorkMinutesForFullDay;
    }

    public int getQrSessionDurationSeconds() {
        return qrSessionDurationSeconds;
    }

    public void setQrSessionDurationSeconds(int qrSessionDurationSeconds) {
        this.qrSessionDurationSeconds = qrSessionDurationSeconds;
    }

    public String getCompanyName() {
        return companyName;
    }

    public void setCompanyName(String companyName) {
        this.companyName = companyName;
    }

    public long getCurrentEnrollmentSequence() {
        return currentEnrollmentSequence;
    }

    public void setCurrentEnrollmentSequence(long currentEnrollmentSequence) {
        this.currentEnrollmentSequence = currentEnrollmentSequence;
    }
}
