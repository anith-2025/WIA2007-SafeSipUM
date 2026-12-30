package com.safesip.um.models;

import java.util.ArrayList;
import java.util.List;

public class StationTriageSummary {
    public String stationId;
    public String location;
    public String severityTag;              // "HIGH", "MEDIUM", "LOW"
    public int priorityScore;
    public List<String> categories = new ArrayList<>();
    public List<String> topKeywords = new ArrayList<>();
    public String aiSummary;
    public int reviewCount;
    public float averageRating;

    // Report & maintenance backend tracking
    public List<String> allReportIds = new ArrayList<>();
    public List<String> selectedReportIds = new ArrayList<>(); // Capped at MAX_REPORTS_PER_OPERATION (3)
    public int eligiblePendingCount;
    public String activeNotificationId;     // From stations/{id}.activeMaintenanceNotificationId
    public String recommendedStationStatus; // "Low Pressure" or "Out of Order"

    public boolean isInProgress() {
        return activeNotificationId != null && !activeNotificationId.trim().isEmpty();
    }
}