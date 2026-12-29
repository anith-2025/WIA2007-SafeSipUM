package com.safesip.um.models;

import com.google.firebase.Timestamp;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class MaintenanceNotification {

    private String id;
    private String stationId;
    private String title;
    private String message;
    private String status;
    private Timestamp createdAt;

    private List<String> reportIds = Collections.emptyList();

    public MaintenanceNotification() {
        // Empty constructor for Firestore compatibility.
    }

    // Constructor for general campus advisories.
    public MaintenanceNotification(
            String id,
            String stationId,
            String title,
            String message,
            String status,
            Timestamp createdAt
    ) {
        this(
                id,
                stationId,
                title,
                message,
                status,
                createdAt,
                Collections.emptyList()
        );
    }

    // Constructor for advisories with associated reports.
    public MaintenanceNotification(
            String id,
            String stationId,
            String title,
            String message,
            String status,
            Timestamp createdAt,
            List<String> reportIds
    ) {
        this.id = id;
        this.stationId = stationId;
        this.title = title;
        this.message = message;
        this.status = status;
        this.createdAt = createdAt;

        this.reportIds = reportIds == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(
                new ArrayList<>(reportIds)
        );
    }

    public String getId() {
        return id;
    }

    public String getStationId() {
        return stationId;
    }

    public String getTitle() {
        return title;
    }

    public String getMessage() {
        return message;
    }

    public String getStatus() {
        return status;
    }

    public Timestamp getCreatedAt() {
        return createdAt;
    }

    public List<String> getReportIds() {
        return reportIds;
    }

    public boolean hasAssociatedReports() {
        return !reportIds.isEmpty();
    }
}
