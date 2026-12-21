package com.safesip.um.models;

import java.util.List;

public class StationTriageSummary {
    public String stationId;
    public String location;
    public String severityTag;          // "HIGH", "MEDIUM", "LOW"
    public int priorityScore;           // Used for sorting
    public List<String> categories;     // Matched complaint categories
    public List<String> topKeywords;    // Recurring keywords found
    public String aiSummary;            // Generated human-readable summary
    public int reviewCount;
    public float averageRating;
    public boolean isResolved = false;  // Toggled by staff on the dashboard
    public List<String> reportIds;      // Real Firestore report IDs (max 3 for maintenance)
}
