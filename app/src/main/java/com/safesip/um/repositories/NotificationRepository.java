package com.safesip.um.repositories;

import android.util.Log;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.MetadataChanges;
import com.google.firebase.firestore.Source;
import com.safesip.um.models.MaintenanceNotification;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class NotificationRepository {

    public static final String STATUS_IN_PROGRESS = "In Progress";
    public static final String STATUS_REPAIRED = "Repaired";

    public static final int MAX_ASSOCIATED_REPORTS = 10;

    private static final String TAG = "SafeSipNotifications";

    private final FirebaseAuth auth;
    private final FirebaseFirestore db;

    public NotificationRepository() {
        auth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();
    }

    public interface CreateCallback {
        void onSuccess(String notificationId);
        void onFailure(String errorMessage);
    }

    public interface NotificationsCallback {
        void onSuccess(
                List<MaintenanceNotification> notifications,
                boolean isFromCache
        );

        void onFailure(String errorMessage);
    }

    public interface UpdateCallback {
        void onSuccess();
        void onFailure(String errorMessage);
    }

    // --------------------------------------------------
    // INPUT VALIDATION
    // --------------------------------------------------

    public static String validateNotificationInput(
            String stationId,
            String title,
            String message,
            String status
    ) {
        if (!isValidDocumentId(stationId)) {
            return "Please select a valid water station.";
        }

        if (title == null || title.trim().isEmpty()) {
            return "Notification title is required.";
        }

        if (title.trim().length() > 150) {
            return "Notification title cannot exceed 150 characters.";
        }

        if (message == null || message.trim().isEmpty()) {
            return "Notification message is required.";
        }

        if (message.trim().length() > 2000) {
            return "Notification message cannot exceed 2000 characters.";
        }

        if (!isValidStatus(status)) {
            return "Invalid notification status.";
        }

        return null;
    }

    // Validate the notification and its associated report IDs.
    public static String validateNotificationInput(
            String stationId,
            String title,
            String message,
            String status,
            List<String> reportIds
    ) {
        String validationError = validateNotificationInput(
                stationId,
                title,
                message,
                status
        );

        if (validationError != null) {
            return validationError;
        }

        return validateReportIds(reportIds);
    }

    // Empty lists are permitted for general campus advisories.
    public static String validateReportIds(List<String> reportIds) {

        if (reportIds == null) {
            return "Associated report list is required.";
        }

        if (reportIds.size() > MAX_ASSOCIATED_REPORTS) {
            return "A maintenance operation cannot exceed "
                    + MAX_ASSOCIATED_REPORTS + " reports.";
        }

        Set<String> uniqueIds = new HashSet<>();

        for (String reportId : reportIds) {

            if (!isValidDocumentId(reportId)) {
                return "Invalid associated report ID.";
            }

            if (!reportId.equals(reportId.trim())) {
                return "Report IDs cannot contain surrounding spaces.";
            }

            if (!uniqueIds.add(reportId)) {
                return "Duplicate associated report IDs are not allowed.";
            }
        }

        return null;
    }

    private static boolean isValidStatus(String status) {
        return STATUS_IN_PROGRESS.equals(status)
                || STATUS_REPAIRED.equals(status);
    }

    private static boolean isValidDocumentId(String id) {

        if (id == null) {
            return false;
        }

        String cleanId = id.trim();

        return !cleanId.isEmpty()
                && cleanId.length() <= 150
                && !cleanId.contains("/")
                && !cleanId.equals(".")
                && !cleanId.equals("..")
                && !cleanId.matches("(?s)__.*__");
    }

    // --------------------------------------------------
    // CREATE GENERAL CAMPUS ADVISORY
    // --------------------------------------------------

    public void createNotification(
            String stationId,
            String title,
            String message,
            String status,
            CreateCallback callback
    ) {
        FirebaseUser user = auth.getCurrentUser();

        if (user == null) {
            callback.onFailure("Please sign in first.");
            return;
        }

        String validationError = validateNotificationInput(
                stationId,
                title,
                message,
                status
        );

        if (validationError != null) {
            callback.onFailure(validationError);
            return;
        }

        String userId = user.getUid();
        String cleanStationId = stationId.trim();

        db.collection("stations")
                .document(cleanStationId)
                .get(Source.SERVER)
                .addOnSuccessListener(station -> {

                    if (!isCurrentUser(userId)) {
                        callback.onFailure("Your session has changed.");
                        return;
                    }

                    if (!station.exists()) {
                        callback.onFailure(
                                "The selected station no longer exists."
                        );
                        return;
                    }

                    DocumentReference notificationRef =
                            db.collection("notifications").document();

                    Map<String, Object> notificationData =
                            new HashMap<>();

                    notificationData.put(
                            "stationId", cleanStationId
                    );

                    notificationData.put(
                            "title", title.trim()
                    );

                    notificationData.put(
                            "message", message.trim()
                    );

                    notificationData.put("status", status);

                    // General advisories have no associated reports.
                    notificationData.put(
                            "reportIds",
                            Collections.emptyList()
                    );

                    notificationData.put(
                            "createdAt",
                            FieldValue.serverTimestamp()
                    );

                    notificationRef.set(notificationData)
                            .addOnSuccessListener(unused -> {

                                if (!isCurrentUser(userId)) {
                                    callback.onFailure(
                                            "Your session has changed."
                                    );
                                    return;
                                }

                                callback.onSuccess(
                                        notificationRef.getId()
                                );
                            })
                            .addOnFailureListener(error ->
                                    callback.onFailure(
                                            getErrorMessage(
                                                    error,
                                                    "Unable to create notification."
                                            )
                                    )
                            );
                })
                .addOnFailureListener(error ->
                        callback.onFailure(
                                getErrorMessage(
                                        error,
                                        "Unable to verify the selected station."
                                )
                        )
                );
    }

    // --------------------------------------------------
    // RETRIEVE NOTIFICATIONS
    // --------------------------------------------------

    public void getNotifications(
            NotificationsCallback callback
    ) {
        FirebaseUser user = auth.getCurrentUser();

        if (user == null) {
            callback.onFailure("Please sign in first.");
            return;
        }

        String userId = user.getUid();

        db.collection("notifications")
                .get()
                .addOnSuccessListener(snapshot -> {

                    if (!isCurrentUser(userId)) {
                        callback.onFailure(
                                "Your session has changed."
                        );
                        return;
                    }

                    callback.onSuccess(
                            parseNotifications(
                                    snapshot.getDocuments()
                            ),
                            snapshot.getMetadata().isFromCache()
                    );
                })
                .addOnFailureListener(error ->
                        callback.onFailure(
                                getErrorMessage(
                                        error,
                                        "Unable to retrieve notifications."
                                )
                        )
                );
    }

    // --------------------------------------------------
    // REAL-TIME NOTIFICATION SYNCHRONIZATION
    // --------------------------------------------------

    public ListenerRegistration listenToNotifications(
            NotificationsCallback callback
    ) {
        FirebaseUser user = auth.getCurrentUser();

        if (user == null) {
            callback.onFailure("Please sign in first.");
            return null;
        }

        String userId = user.getUid();

        return db.collection("notifications")
                .addSnapshotListener(
                        MetadataChanges.INCLUDE,
                        (snapshot, error) -> {

                            if (!isCurrentUser(userId)) {
                                return;
                            }

                            if (error != null) {
                                callback.onFailure(
                                        getErrorMessage(
                                                error,
                                                "Notification synchronization failed."
                                        )
                                );
                                return;
                            }

                            if (snapshot == null) {
                                callback.onFailure(
                                        "No notification data received."
                                );
                                return;
                            }

                            callback.onSuccess(
                                    parseNotifications(
                                            snapshot.getDocuments()
                                    ),
                                    snapshot.getMetadata().isFromCache()
                            );
                        }
                );
    }

    // --------------------------------------------------
    // UPDATE GENERAL ADVISORY STATUS
    // --------------------------------------------------

    public void updateNotificationStatus(
            String notificationId,
            String newStatus,
            UpdateCallback callback
    ) {
        FirebaseUser user = auth.getCurrentUser();

        if (user == null) {
            callback.onFailure("Please sign in first.");
            return;
        }

        if (!isValidDocumentId(notificationId)) {
            callback.onFailure("Invalid notification ID.");
            return;
        }

        if (!isValidStatus(newStatus)) {
            callback.onFailure("Invalid notification status.");
            return;
        }

        String userId = user.getUid();

        DocumentReference notificationRef =
                db.collection("notifications")
                        .document(notificationId.trim());

        db.runTransaction(transaction -> {

            if (!isCurrentUser(userId)) {
                throw new FirebaseFirestoreException(
                        "Your session has changed.",
                        FirebaseFirestoreException.Code.ABORTED
                );
            }

            DocumentSnapshot document =
                    transaction.get(notificationRef);

            verifyGeneralAdvisory(document);

            transaction.update(
                    notificationRef,
                    "status",
                    newStatus
            );

            return null;

        }).addOnSuccessListener(unused -> {

            if (!isCurrentUser(userId)) {
                callback.onFailure("Your session has changed.");
                return;
            }

            callback.onSuccess();

        }).addOnFailureListener(error ->
                callback.onFailure(
                        getErrorMessage(
                                error,
                                "Unable to update notification status."
                        )
                )
        );
    }

    // --------------------------------------------------
    // DELETE GENERAL ADVISORY
    // --------------------------------------------------

    public void deleteNotification(
            String notificationId,
            UpdateCallback callback
    ) {
        FirebaseUser user = auth.getCurrentUser();

        if (user == null) {
            callback.onFailure("Please sign in first.");
            return;
        }

        if (!isValidDocumentId(notificationId)) {
            callback.onFailure("Invalid notification ID.");
            return;
        }

        String userId = user.getUid();

        DocumentReference notificationRef =
                db.collection("notifications")
                        .document(notificationId.trim());

        db.runTransaction(transaction -> {

            if (!isCurrentUser(userId)) {
                throw new FirebaseFirestoreException(
                        "Your session has changed.",
                        FirebaseFirestoreException.Code.ABORTED
                );
            }

            DocumentSnapshot document =
                    transaction.get(notificationRef);

            verifyGeneralAdvisory(document);

            transaction.delete(notificationRef);

            return null;

        }).addOnSuccessListener(unused -> {

            if (!isCurrentUser(userId)) {
                callback.onFailure("Your session has changed.");
                return;
            }

            callback.onSuccess();

        }).addOnFailureListener(error ->
                callback.onFailure(
                        getErrorMessage(
                                error,
                                "Unable to delete notification."
                        )
                )
        );
    }

    // Prevent independent modification of report-linked advisories.
    private void verifyGeneralAdvisory(
            DocumentSnapshot document
    ) throws FirebaseFirestoreException {

        if (!document.exists()) {
            throw new FirebaseFirestoreException(
                    "Notification no longer exists.",
                    FirebaseFirestoreException.Code.NOT_FOUND
            );
        }

        List<String> reportIds = parseReportIds(document);

        if (reportIds == null) {
            throw new FirebaseFirestoreException(
                    "Invalid notification report association.",
                    FirebaseFirestoreException.Code.FAILED_PRECONDITION
            );
        }

        if (!reportIds.isEmpty()) {
            throw new FirebaseFirestoreException(
                    "Use the coordinated maintenance workflow "
                            + "to manage this notification.",
                    FirebaseFirestoreException.Code.FAILED_PRECONDITION
            );
        }
    }

    // --------------------------------------------------
    // FIRESTORE DOCUMENT PARSING
    // --------------------------------------------------

    private List<MaintenanceNotification> parseNotifications(
            List<DocumentSnapshot> documents
    ) {
        List<MaintenanceNotification> notifications =
                new ArrayList<>();

        for (DocumentSnapshot document : documents) {

            MaintenanceNotification notification =
                    parseNotification(document);

            if (notification != null) {
                notifications.add(notification);
            }
        }

        // Display the newest notifications first.
        notifications.sort((first, second) -> {

            if (first.getCreatedAt() == null
                    && second.getCreatedAt() == null) {
                return 0;
            }

            if (first.getCreatedAt() == null) {
                return 1;
            }

            if (second.getCreatedAt() == null) {
                return -1;
            }

            return second.getCreatedAt()
                    .compareTo(first.getCreatedAt());
        });

        return notifications;
    }

    private MaintenanceNotification parseNotification(
            DocumentSnapshot document
    ) {
        try {

            String stationId =
                    document.getString("stationId");

            String title =
                    document.getString("title");

            String message =
                    document.getString("message");

            String status =
                    document.getString("status");

            List<String> reportIds =
                    parseReportIds(document);

            String validationError =
                    validateNotificationInput(
                            stationId,
                            title,
                            message,
                            status,
                            reportIds
                    );

            if (validationError != null) {

                Log.w(
                        TAG,
                        "Invalid notification: "
                                + document.getId()
                );

                return null;
            }

            return new MaintenanceNotification(
                    document.getId(),
                    stationId,
                    title,
                    message,
                    status,
                    document.getTimestamp("createdAt"),
                    reportIds
            );

        } catch (RuntimeException error) {

            Log.w(
                    TAG,
                    "Unable to parse notification: "
                            + document.getId(),
                    error
            );

            return null;
        }
    }

    // Safely convert a Firestore array into a list of report IDs.
    private List<String> parseReportIds(
            DocumentSnapshot document
    ) {
        Object rawReportIds = document.get("reportIds");

        if (!(rawReportIds instanceof List<?>)) {
            return null;
        }

        List<?> rawList = (List<?>) rawReportIds;

        List<String> reportIds = new ArrayList<>();

        for (Object value : rawList) {

            if (!(value instanceof String)) {
                return null;
            }

            reportIds.add((String) value);
        }

        if (validateReportIds(reportIds) != null) {
            return null;
        }

        return reportIds;
    }

    // --------------------------------------------------
    // SESSION AND ERROR HANDLING
    // --------------------------------------------------

    private boolean isCurrentUser(String expectedUserId) {

        FirebaseUser currentUser = auth.getCurrentUser();

        return currentUser != null
                && currentUser.getUid().equals(expectedUserId);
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
