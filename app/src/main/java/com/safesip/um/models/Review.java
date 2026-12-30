package com.safesip.um.models;

public class Review {
    public String reportId;
    public String stationId;
    public String location;
    public String issueCategory;            // "Broken Cooler", "Low Pressure", "Dirty Filter", "Leaking Tap"
    public String reviewText;               // Firestore field: "feedback"
    public double rating;                   // 1.0 to 5.0
    public String status;                   // "Pending", "In Progress", "Resolved"
    public String maintenanceNotificationId; // null if not linked yet

    public Review(
            String reportId,
            String stationId,
            String location,
            String issueCategory,
            String reviewText,
            double rating,
            String status,
            String maintenanceNotificationId
    ) {
        this.reportId = reportId;
        this.stationId = stationId;
        this.location = location;
        this.issueCategory = issueCategory;
        this.reviewText = reviewText;
        this.rating = rating;
        this.status = status;
        this.maintenanceNotificationId = maintenanceNotificationId;
    }
}