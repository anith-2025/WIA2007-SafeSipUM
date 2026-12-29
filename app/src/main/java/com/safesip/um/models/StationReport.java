package com.safesip.um.models;

import com.google.firebase.Timestamp;

public class StationReport {

    private String id;
    private String userId;
    private String stationId;
    private String issueCategory;
    private double rating;
    private String feedback;
    private String photoUrl;
    private String status;
    private Timestamp createdAt;

    public StationReport() {
        // Required for Firestore object mapping.
    }

    public StationReport(
            String id,
            String userId,
            String stationId,
            String issueCategory,
            double rating,
            String feedback,
            String photoUrl,
            String status,
            Timestamp createdAt
    ) {
        this.id = id;
        this.userId = userId;
        this.stationId = stationId;
        this.issueCategory = issueCategory;
        this.rating = rating;
        this.feedback = feedback;
        this.photoUrl = photoUrl;
        this.status = status;
        this.createdAt = createdAt;
    }

    public String getId() {
        return id;
    }

    public String getUserId() {
        return userId;
    }

    public String getStationId() {
        return stationId;
    }

    public String getIssueCategory() {
        return issueCategory;
    }

    public double getRating() {
        return rating;
    }

    public String getFeedback() {
        return feedback;
    }

    public String getPhotoUrl() {
        return photoUrl;
    }

    public String getStatus() {
        return status;
    }

    public Timestamp getCreatedAt() {
        return createdAt;
    }
}
