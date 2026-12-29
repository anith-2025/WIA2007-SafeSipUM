package com.safesip.um.repositories;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.Transaction;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class MaintenanceRepository {

    public static final int MAX_REPORTS_PER_OPERATION = 3;

    public static final String STATION_WORKING = "Working";
    public static final String STATION_LOW_PRESSURE = "Low Pressure";
    public static final String STATION_OUT_OF_ORDER = "Out of Order";

    private static final String ADMIN_ROLE = "FACILITIES_ADMIN";

    private static final String REPORT_ASSOCIATION =
            "maintenanceNotificationId";

    private static final String STATION_ASSOCIATION =
            "activeMaintenanceNotificationId";

    private final FirebaseAuth auth;
    private final FirebaseFirestore db;

    public MaintenanceRepository() {
        auth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();
    }

    public interface StartCallback {
        void onSuccess(String notificationId);
        void onFailure(String errorMessage);
    }

    public interface CompleteCallback {
        void onSuccess();
        void onFailure(String errorMessage);
    }

    // --------------------------------------------------
    // INPUT VALIDATION
    // --------------------------------------------------

    public static String validateMaintenanceInput(
            String stationId,
            List<String> reportIds,
            String title,
            String message,
            String stationStatus
    ) {
        if (!isValidDocumentId(stationId)) {
            return "Invalid water station ID.";
        }

        String validationError =
                NotificationRepository.validateNotificationInput(
                        stationId,
                        title,
                        message,
                        NotificationRepository.STATUS_IN_PROGRESS,
                        reportIds
                );

        if (validationError != null) {
            return validationError;
        }

        if (reportIds.isEmpty()) {
            return "Select at least one report.";
        }

        if (reportIds.size() > MAX_REPORTS_PER_OPERATION) {
            return "A maintenance operation cannot exceed "
                    + MAX_REPORTS_PER_OPERATION + " reports.";
        }

        if (!STATION_LOW_PRESSURE.equals(stationStatus)
                && !STATION_OUT_OF_ORDER.equals(stationStatus)) {

            return "Select Low Pressure or Out of Order "
                    + "when starting maintenance.";
        }

        return null;
    }

    public static String validateCompletionInput(
            String notificationId,
            String stationStatus
    ) {
        if (!isValidDocumentId(notificationId)) {
            return "Invalid maintenance notification ID.";
        }

        if (!isValidStationStatus(stationStatus)) {
            return "Select a valid final station condition.";
        }

        return null;
    }

    private static boolean isValidDocumentId(String id) {

        if (id == null) {
            return false;
        }

        return NotificationRepository.validateReportIds(
                Collections.singletonList(id)
        ) == null;
    }

    private static boolean isValidStationStatus(String status) {
        return STATION_WORKING.equals(status)
                || STATION_LOW_PRESSURE.equals(status)
                || STATION_OUT_OF_ORDER.equals(status);
    }

    // --------------------------------------------------
    // INITIATE COORDINATED MAINTENANCE
    // --------------------------------------------------

    public void startMaintenance(
            String stationId,
            List<String> reportIds,
            String title,
            String message,
            String stationStatus,
            StartCallback callback
    ) {
        FirebaseUser user = auth.getCurrentUser();

        if (user == null) {
            callback.onFailure("Please sign in first.");
            return;
        }

        // Copy the selection so that it cannot be changed
        // by the UI while the transaction is running.
        final List<String> selectedReportIds =
                reportIds == null
                        ? null
                        : new ArrayList<>(reportIds);

        String validationError = validateMaintenanceInput(
                stationId,
                selectedReportIds,
                title,
                message,
                stationStatus
        );

        if (validationError != null) {
            callback.onFailure(validationError);
            return;
        }

        final String userId = user.getUid();

        final DocumentReference stationRef =
                db.collection("stations").document(stationId);

        // Generate the ID once, outside the transaction.
        // Firestore may retry the transaction automatically.
        final DocumentReference notificationRef =
                db.collection("notifications").document();

        final String notificationId =
                notificationRef.getId();

        final List<DocumentReference> reportRefs =
                new ArrayList<>();

        for (String reportId : selectedReportIds) {
            reportRefs.add(
                    db.collection("reports").document(reportId)
            );
        }

        db.runTransaction(transaction -> {

            // All reads must occur before any writes.
            verifyAdministrator(transaction, userId);

            DocumentSnapshot station =
                    transaction.get(stationRef);

            verifyStation(station);

            if (station.contains(STATION_ASSOCIATION)) {
                throw invalidState(
                        "This station already has an active "
                                + "maintenance association."
                );
            }

            for (DocumentReference reportRef : reportRefs) {

                DocumentSnapshot report =
                        transaction.get(reportRef);

                verifyReport(
                        report,
                        stationId,
                        ReportRepository.STATUS_PENDING
                );

                if (report.contains(REPORT_ASSOCIATION)) {
                    throw invalidState(
                            "A selected report is already "
                                    + "associated with maintenance."
                    );
                }
            }

            verifyCurrentSession(userId);

            // Prepare the maintenance notification.
            Map<String, Object> notificationData =
                    new HashMap<>();

            notificationData.put("stationId", stationId);
            notificationData.put("title", title.trim());
            notificationData.put("message", message.trim());

            notificationData.put(
                    "status",
                    NotificationRepository.STATUS_IN_PROGRESS
            );

            notificationData.put(
                    "reportIds",
                    selectedReportIds
            );

            notificationData.put(
                    "createdAt",
                    FieldValue.serverTimestamp()
            );

            // Prepare the station update.
            Map<String, Object> stationUpdates =
                    new HashMap<>();

            stationUpdates.put("status", stationStatus);

            stationUpdates.put(
                    "lastUpdated",
                    FieldValue.serverTimestamp()
            );

            stationUpdates.put(
                    STATION_ASSOCIATION,
                    notificationId
            );

            // Prepare the report updates.
            Map<String, Object> reportUpdates =
                    new HashMap<>();

            reportUpdates.put(
                    "status",
                    ReportRepository.STATUS_IN_PROGRESS
            );

            reportUpdates.put(
                    REPORT_ASSOCIATION,
                    notificationId
            );

            // Commit all changes in one transaction.
            transaction.set(
                    notificationRef,
                    notificationData
            );

            transaction.update(
                    stationRef,
                    stationUpdates
            );

            for (DocumentReference reportRef : reportRefs) {
                transaction.update(
                        reportRef,
                        reportUpdates
                );
            }

            return notificationId;

        }).addOnSuccessListener(createdNotificationId -> {

            if (!isCurrentUser(userId)) {
                callback.onFailure(
                        "Maintenance was committed, but your "
                                + "session has changed. Refresh "
                                + "after signing in again."
                );
                return;
            }

            callback.onSuccess(createdNotificationId);

        }).addOnFailureListener(error ->
                callback.onFailure(
                        getErrorMessage(
                                error,
                                "Unable to initiate maintenance."
                        )
                )
        );
    }

    // --------------------------------------------------
    // COMPLETE COORDINATED MAINTENANCE
    // --------------------------------------------------

    public void completeMaintenance(
            String notificationId,
            String finalStationStatus,
            CompleteCallback callback
    ) {
        FirebaseUser user = auth.getCurrentUser();

        if (user == null) {
            callback.onFailure("Please sign in first.");
            return;
        }

        String validationError = validateCompletionInput(
                notificationId,
                finalStationStatus
        );

        if (validationError != null) {
            callback.onFailure(validationError);
            return;
        }

        final String userId = user.getUid();

        final DocumentReference notificationRef =
                db.collection("notifications")
                        .document(notificationId);

        db.runTransaction(transaction -> {

            // All reads must occur before any writes.
            verifyAdministrator(transaction, userId);

            DocumentSnapshot notification =
                    transaction.get(notificationRef);

            if (!notification.exists()) {
                throw notFound(
                        "Maintenance notification no longer exists."
                );
            }

            if (!NotificationRepository.STATUS_IN_PROGRESS.equals(
                    notification.get("status"))) {

                throw invalidState(
                        "This maintenance operation is not in progress."
                );
            }

            List<String> reportIds =
                    readAssociatedReportIds(notification);

            Object rawStationId =
                    notification.get("stationId");

            if (!(rawStationId instanceof String)
                    || !isValidDocumentId((String) rawStationId)) {

                throw invalidState(
                        "Invalid maintenance station association."
                );
            }

            String stationId = (String) rawStationId;

            DocumentReference stationRef =
                    db.collection("stations").document(stationId);

            DocumentSnapshot station =
                    transaction.get(stationRef);

            verifyStation(station);

            if (!notificationId.equals(
                    station.get(STATION_ASSOCIATION))) {

                throw invalidState(
                        "The station is not associated with "
                                + "this maintenance operation."
                );
            }

            List<DocumentReference> reportRefs =
                    new ArrayList<>();

            for (String reportId : reportIds) {

                DocumentReference reportRef =
                        db.collection("reports").document(reportId);

                DocumentSnapshot report =
                        transaction.get(reportRef);

                verifyReport(
                        report,
                        stationId,
                        ReportRepository.STATUS_IN_PROGRESS
                );

                if (!notificationId.equals(
                        report.get(REPORT_ASSOCIATION))) {

                    throw invalidState(
                            "A report belongs to a different "
                                    + "maintenance operation."
                    );
                }

                reportRefs.add(reportRef);
            }

            verifyCurrentSession(userId);

            // Preserve the historical report associations.
            for (DocumentReference reportRef : reportRefs) {

                transaction.update(
                        reportRef,
                        "status",
                        ReportRepository.STATUS_RESOLVED
                );
            }

            // Update the actual station condition and
            // remove its active maintenance reference.
            Map<String, Object> stationUpdates =
                    new HashMap<>();

            stationUpdates.put(
                    "status",
                    finalStationStatus
            );

            stationUpdates.put(
                    "lastUpdated",
                    FieldValue.serverTimestamp()
            );

            stationUpdates.put(
                    STATION_ASSOCIATION,
                    FieldValue.delete()
            );

            transaction.update(
                    stationRef,
                    stationUpdates
            );

            transaction.update(
                    notificationRef,
                    "status",
                    NotificationRepository.STATUS_REPAIRED
            );

            return null;

        }).addOnSuccessListener(unused -> {

            if (!isCurrentUser(userId)) {
                callback.onFailure(
                        "Maintenance completion was committed, "
                                + "but your session has changed. "
                                + "Refresh after signing in again."
                );
                return;
            }

            callback.onSuccess();

        }).addOnFailureListener(error ->
                callback.onFailure(
                        getErrorMessage(
                                error,
                                "Unable to complete maintenance."
                        )
                )
        );
    }

    // --------------------------------------------------
    // TRANSACTION VALIDATION
    // --------------------------------------------------

    private void verifyAdministrator(
            Transaction transaction,
            String userId
    ) throws FirebaseFirestoreException {

        verifyCurrentSession(userId);

        DocumentReference profileRef =
                db.collection("users").document(userId);

        DocumentSnapshot profile =
                transaction.get(profileRef);

        if (!profile.exists()
                || !ADMIN_ROLE.equals(profile.get("role"))) {

            throw new FirebaseFirestoreException(
                    "Facilities administrator access is required.",
                    FirebaseFirestoreException.Code.PERMISSION_DENIED
            );
        }
    }

    private void verifyStation(
            DocumentSnapshot station
    ) throws FirebaseFirestoreException {

        if (!station.exists()) {
            throw notFound(
                    "The selected water station no longer exists."
            );
        }

        Object status = station.get("status");

        if (!(status instanceof String)
                || !isValidStationStatus((String) status)) {

            throw invalidState(
                    "The water station has an invalid status."
            );
        }
    }

    private void verifyReport(
            DocumentSnapshot report,
            String expectedStationId,
            String expectedStatus
    ) throws FirebaseFirestoreException {

        if (!report.exists()) {
            throw notFound(
                    "A selected report no longer exists."
            );
        }

        if (!expectedStationId.equals(
                report.get("stationId"))) {

            throw invalidState(
                    "All selected reports must belong "
                            + "to the same water station."
            );
        }

        if (!expectedStatus.equals(report.get("status"))) {
            throw invalidState(
                    "A selected report is not in the "
                            + "required " + expectedStatus + " state."
            );
        }
    }

    private List<String> readAssociatedReportIds(
            DocumentSnapshot notification
    ) throws FirebaseFirestoreException {

        Object rawReportIds =
                notification.get("reportIds");

        if (!(rawReportIds instanceof List<?>)) {
            throw invalidState(
                    "Invalid maintenance report association."
            );
        }

        List<String> reportIds = new ArrayList<>();

        for (Object value : (List<?>) rawReportIds) {

            if (!(value instanceof String)) {
                throw invalidState(
                        "Invalid associated report ID."
                );
            }

            reportIds.add((String) value);
        }

        String validationError =
                NotificationRepository.validateReportIds(
                        reportIds
                );

        if (validationError != null) {
            throw invalidState(validationError);
        }

        if (reportIds.isEmpty()) {
            throw invalidState(
                    "General advisories cannot be completed "
                            + "through coordinated maintenance."
            );
        }

        if (reportIds.size() > MAX_REPORTS_PER_OPERATION) {
            throw invalidState(
                    "Maintenance report limit exceeded."
            );
        }

        return reportIds;
    }

    // --------------------------------------------------
    // SESSION AND ERROR HANDLING
    // --------------------------------------------------

    private boolean isCurrentUser(String expectedUserId) {

        FirebaseUser user = auth.getCurrentUser();

        return user != null
                && expectedUserId.equals(user.getUid());
    }

    private void verifyCurrentSession(
            String expectedUserId
    ) throws FirebaseFirestoreException {

        if (!isCurrentUser(expectedUserId)) {

            throw new FirebaseFirestoreException(
                    "Your session has changed.",
                    FirebaseFirestoreException.Code.ABORTED
            );
        }
    }

    private FirebaseFirestoreException invalidState(
            String message
    ) {
        return new FirebaseFirestoreException(
                message,
                FirebaseFirestoreException.Code.FAILED_PRECONDITION
        );
    }

    private FirebaseFirestoreException notFound(
            String message
    ) {
        return new FirebaseFirestoreException(
                message,
                FirebaseFirestoreException.Code.NOT_FOUND
        );
    }

    private String getErrorMessage(
            Exception error,
            String fallbackMessage
    ) {
        if (error != null && error.getMessage() != null) {
            return error.getMessage();
        }

        return fallbackMessage;
    }
}
