package com.safesip.um.repositories;

import androidx.annotation.Nullable;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.MetadataChanges;
import com.google.firebase.firestore.Source;
import com.safesip.um.models.StationReport;
import com.google.firebase.firestore.Blob;
import com.google.firebase.firestore.WriteBatch;
import com.safesip.um.utils.ReportPhotoHelper;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class ReportRepository {

    private final FirebaseAuth auth;
    private final FirebaseFirestore db;

    public static final String STATUS_PENDING = "Pending";
    public static final String STATUS_IN_PROGRESS = "In Progress";
    public static final String STATUS_RESOLVED = "Resolved";

    private static final Set<String> VALID_CATEGORIES =
            Collections.unmodifiableSet(
                    new HashSet<>(Arrays.asList(
                            "Broken Cooler",
                            "Low Pressure",
                            "Dirty Filter",
                            "Leaking Tap"
                    ))
            );

    private static final Set<String> VALID_STATUSES =
            Collections.unmodifiableSet(
                    new HashSet<>(Arrays.asList(
                            STATUS_PENDING,
                            STATUS_IN_PROGRESS,
                            STATUS_RESOLVED
                    ))
            );

    public ReportRepository() {
        auth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();
    }

    public interface SubmitCallback {
        void onSuccess(String reportId);
        void onFailure(String errorMessage);
    }

    public interface ReportsCallback {
        void onSuccess(
                List<StationReport> reports,
                boolean isFromCache
        );

        void onFailure(String errorMessage);
    }

    public interface UpdateCallback {
        void onSuccess();
        void onFailure(String errorMessage);
    }
    // Photo retrieval callback - Member 4
    public interface PhotoCallback {
        void onSuccess(@Nullable byte[] photoBytes);
        void onFailure(String errorMessage);
    }

    // Validate report input before database submission.
    public static String validateReportInput(
            String stationId,
            String issueCategory,
            double rating,
            String feedback,
            String photoUrl
    ) {
        if (NotificationRepository.validateReportIds(
                Collections.singletonList(stationId)) != null) {

            return "Please select a valid water station.";
        }

        if (!VALID_CATEGORIES.contains(issueCategory)) {
            return "Please select a valid issue category.";
        }

        if (Double.isNaN(rating) ||
                Double.isInfinite(rating) ||
                rating < 1 ||
                rating > 5) {
            return "Rating must be between 1 and 5 stars.";
        }

        if (feedback != null &&
                feedback.trim().length() > 2000) {
            return "Feedback cannot exceed 2000 characters.";
        }

        if (photoUrl != null &&
                !photoUrl.trim().isEmpty()) {

            if (!photoUrl.trim().matches("https://.+")) {
                return "Invalid uploaded photo URL.";
            }

            if (photoUrl.trim().length() > 4096) {
                return "Photo URL is too long.";
            }
        }

        return null;
    }


    // Submit a new station report without an attached image.
    public void submitReport(
            String stationId,
            String issueCategory,
            double rating,
            String feedback,
            String photoUrl,
            SubmitCallback callback
    ) {
        submitReport(
                stationId,
                issueCategory,
                rating,
                feedback,
                photoUrl,
                null,
                callback
        );
    }

    // Submit a report with an optional compressed photo.
    public void submitReport(
            String stationId,
            String issueCategory,
            double rating,
            String feedback,
            String photoUrl,
            byte[] photoBytes,
            SubmitCallback callback
    ) {
        FirebaseUser currentUser = auth.getCurrentUser();

        if (currentUser == null) {
            callback.onFailure(
                    "Please sign in before submitting a report."
            );
            return;
        }

        String validationError = validateReportInput(
                stationId,
                issueCategory,
                rating,
                feedback,
                photoUrl
        );

        if (validationError != null) {
            callback.onFailure(validationError);
            return;
        }

        if (photoBytes != null) {

            if (photoBytes.length == 0 ||
                    photoBytes.length > ReportPhotoHelper.MAX_PHOTO_BYTES) {

                callback.onFailure(
                        "Invalid photo size. Maximum size is 150 KiB."
                );
                return;
            }

            if (photoUrl != null && !photoUrl.trim().isEmpty()) {
                callback.onFailure(
                        "Only one photo attachment is supported."
                );
                return;
            }
        }

        final byte[] safePhotoBytes =
                photoBytes == null ? null : photoBytes.clone();

        final String userId = currentUser.getUid();
        final String cleanStationId = stationId.trim();

        final String cleanFeedback =
                feedback == null ? "" : feedback.trim();

        final String cleanPhotoUrl =
                photoUrl == null ? "" : photoUrl.trim();

        // Confirm that the station exists on the server.
        db.collection("stations")
                .document(cleanStationId)
                .get(Source.SERVER)
                .addOnSuccessListener(stationDocument -> {

                    if (!stationDocument.exists()) {
                        callback.onFailure(
                                "The selected station no longer exists."
                        );
                        return;
                    }

                    FirebaseUser activeUser =
                            auth.getCurrentUser();

                    if (activeUser == null ||
                            !userId.equals(activeUser.getUid())) {

                        callback.onFailure(
                                "Your session has changed. Please sign in again."
                        );
                        return;
                    }

                    DocumentReference reportDocument =
                            db.collection("reports").document();

                    Map<String, Object> reportData =
                            new HashMap<>();

                    reportData.put("userId", userId);
                    reportData.put("stationId", cleanStationId);
                    reportData.put("issueCategory", issueCategory);
                    reportData.put("rating", rating);
                    reportData.put("feedback", cleanFeedback);
                    reportData.put("photoUrl", cleanPhotoUrl);
                    reportData.put("status", STATUS_PENDING);

                    reportData.put(
                            "createdAt",
                            FieldValue.serverTimestamp()
                    );

                    // Save the report and optional photo atomically.
                    WriteBatch batch = db.batch();

                    batch.set(reportDocument, reportData);

                    if (safePhotoBytes != null) {

                        DocumentReference photoDocument =
                                db.collection("reportPhotos")
                                        .document(reportDocument.getId());

                        Map<String, Object> photoData =
                                new HashMap<>();

                        photoData.put("userId", userId);

                        photoData.put(
                                "imageData",
                                Blob.fromBytes(safePhotoBytes)
                        );

                        photoData.put("contentType", "image/jpeg");

                        photoData.put(
                                "createdAt",
                                FieldValue.serverTimestamp()
                        );

                        batch.set(photoDocument, photoData);
                    }

                    batch.commit()
                            .addOnSuccessListener(unused -> {

                                if (!isCurrentUser(userId)) {
                                    callback.onFailure(
                                            "The report was submitted, but your "
                                                    + "session has changed. Refresh "
                                                    + "after signing in again."
                                    );
                                    return;
                                }

                                callback.onSuccess(
                                        reportDocument.getId()
                                );
                            })
                            .addOnFailureListener(error ->
                                    callback.onFailure(
                                            getErrorMessage(
                                                    error,
                                                    "Unable to submit report."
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


    // Retrieve reports belonging to the signed-in user.
    public void getMyReports(ReportsCallback callback) {

        FirebaseUser currentUser = auth.getCurrentUser();

        if (currentUser == null) {
            callback.onFailure("Please sign in first.");
            return;
        }

        String userId = currentUser.getUid();

        db.collection("reports")
                .whereEqualTo("userId", userId)
                .get()
                .addOnSuccessListener(snapshot -> {

                    if (!isCurrentUser(userId)) {
                        callback.onFailure(
                                "Your session has changed."
                        );
                        return;
                    }

                    callback.onSuccess(
                            parseReports(snapshot.getDocuments()),
                            snapshot.getMetadata().isFromCache()
                    );
                })
                .addOnFailureListener(error ->
                        callback.onFailure(
                                getErrorMessage(
                                        error,
                                        "Unable to retrieve your reports."
                                )
                        )
                );
    }

    // Listen for changes to the signed-in user's reports.
    public ListenerRegistration listenToMyReports(
            ReportsCallback callback
    ) {
        FirebaseUser currentUser = auth.getCurrentUser();

        if (currentUser == null) {
            callback.onFailure("Please sign in first.");
            return null;
        }

        String userId = currentUser.getUid();

        return db.collection("reports")
                .whereEqualTo("userId", userId)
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
                                                "Report synchronization failed."
                                        )
                                );
                                return;
                            }

                            if (snapshot == null) {
                                callback.onFailure(
                                        "No report data received."
                                );
                                return;
                            }

                            callback.onSuccess(
                                    parseReports(
                                            snapshot.getDocuments()
                                    ),
                                    snapshot.getMetadata().isFromCache()
                            );
                        }
                );
    }

    // Retrieve all reports for facilities administration.
    // Firestore security rules enforce administrator access.
    public void getAllReports(ReportsCallback callback) {

        FirebaseUser currentUser = auth.getCurrentUser();

        if (currentUser == null) {
            callback.onFailure("Please sign in first.");
            return;
        }

        String userId = currentUser.getUid();

        db.collection("reports")
                .get(Source.SERVER)
                .addOnSuccessListener(snapshot -> {

                    if (!isCurrentUser(userId)) {
                        callback.onFailure(
                                "Your session has changed."
                        );
                        return;
                    }

                    callback.onSuccess(
                            parseReports(snapshot.getDocuments()),
                            false
                    );
                })
                .addOnFailureListener(error ->
                        callback.onFailure(
                                getErrorMessage(
                                        error,
                                        "Unable to retrieve maintenance reports."
                                )
                        )
                );
    }


    // Update an independent report's progress.
    // Report-linked maintenance must use MaintenanceRepository.
    public void updateReportStatus(
            String reportId,
            String newStatus,
            UpdateCallback callback
    ) {
        FirebaseUser currentUser = auth.getCurrentUser();

        if (currentUser == null) {
            callback.onFailure("Please sign in first.");
            return;
        }

        if (NotificationRepository.validateReportIds(
                Collections.singletonList(reportId)) != null) {

            callback.onFailure("Invalid report ID.");
            return;
        }

        if (!VALID_STATUSES.contains(newStatus)) {
            callback.onFailure("Invalid report status.");
            return;
        }

        final String userId = currentUser.getUid();

        final DocumentReference reportRef =
                db.collection("reports").document(reportId);

        db.runTransaction(transaction -> {

            if (!isCurrentUser(userId)) {
                throw new FirebaseFirestoreException(
                        "Your session has changed.",
                        FirebaseFirestoreException.Code.ABORTED
                );
            }

            DocumentSnapshot report =
                    transaction.get(reportRef);

            if (!report.exists()) {
                throw new FirebaseFirestoreException(
                        "The selected report no longer exists.",
                        FirebaseFirestoreException.Code.NOT_FOUND
                );
            }

            // Preserve coordinated maintenance consistency.
            if (report.contains("maintenanceNotificationId")) {
                throw new FirebaseFirestoreException(
                        "Use the coordinated maintenance workflow "
                                + "to manage this report.",
                        FirebaseFirestoreException.Code.FAILED_PRECONDITION
                );
            }

            if (!isCurrentUser(userId)) {
                throw new FirebaseFirestoreException(
                        "Your session has changed.",
                        FirebaseFirestoreException.Code.ABORTED
                );
            }

            transaction.update(
                    reportRef,
                    "status",
                    newStatus
            );

            return null;

        }).addOnSuccessListener(unused -> {

            if (!isCurrentUser(userId)) {
                callback.onFailure(
                        "The report update was committed, but "
                                + "your session has changed."
                );
                return;
            }

            callback.onSuccess();

        }).addOnFailureListener(error ->
                callback.onFailure(
                        getErrorMessage(
                                error,
                                "Unable to update report status."
                        )
                )
        );
    }



    // Retrieve an individual report photo - Member 4
    public void getReportPhoto(
            String reportId,
            PhotoCallback callback
    ) {
        FirebaseUser currentUser = auth.getCurrentUser();

        if (currentUser == null) {
            callback.onFailure("Please sign in first.");
            return;
        }

        if (NotificationRepository.validateReportIds(
                Collections.singletonList(reportId)) != null) {
            callback.onFailure("Invalid report ID.");
            return;
        }

        final String userId = currentUser.getUid();

        db.collection("reportPhotos")
                .document(reportId)
                .get(Source.SERVER)
                .addOnSuccessListener(snapshot -> {
                    FirebaseUser activeUser = auth.getCurrentUser();

                    if (activeUser == null ||
                            !userId.equals(activeUser.getUid())) {
                        callback.onFailure(
                                "Your session has changed. Please try again."
                        );
                        return;
                    }

                    if (!snapshot.exists()) {
                        callback.onSuccess(null);
                        return;
                    }

                    Blob imageData = snapshot.getBlob("imageData");
                    String contentType =
                            snapshot.getString("contentType");

                    if (imageData == null ||
                            !"image/jpeg".equals(contentType)) {
                        callback.onFailure("Invalid report photo.");
                        return;
                    }

                    byte[] photoBytes = imageData.toBytes();

                    if (photoBytes.length == 0 ||
                            photoBytes.length >
                                    ReportPhotoHelper.MAX_PHOTO_BYTES) {
                        callback.onFailure("Invalid report photo size.");
                        return;
                    }

                    callback.onSuccess(photoBytes);
                })
                .addOnFailureListener(error -> {
                    callback.onFailure(
                            "Unable to retrieve the report photo."
                    );
                });
    }


    // Convert Firestore documents into report objects.
    private List<StationReport> parseReports(
            List<DocumentSnapshot> documents
    ) {
        List<StationReport> reports = new ArrayList<>();

        for (DocumentSnapshot document : documents) {

            StationReport report = parseReport(document);

            if (report != null) {
                reports.add(report);
            }
        }

        // Sort newest reports first.
        reports.sort((first, second) -> {

            if (first.getCreatedAt() == null &&
                    second.getCreatedAt() == null) {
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

        return reports;
    }

    private StationReport parseReport(
            DocumentSnapshot document
    ) {
        try {
            String userId = document.getString("userId");
            String stationId = document.getString("stationId");

            String issueCategory =
                    document.getString("issueCategory");

            Double rating = document.getDouble("rating");

            String feedback = document.getString("feedback");
            String photoUrl = document.getString("photoUrl");
            String status = document.getString("status");

            if (userId == null ||
                    userId.trim().isEmpty() ||
                    rating == null ||
                    !VALID_STATUSES.contains(status)) {

                return null;
            }

            String validationError = validateReportInput(
                    stationId,
                    issueCategory,
                    rating,
                    feedback,
                    photoUrl
            );

            if (validationError != null) {
                return null;
            }

            return new StationReport(
                    document.getId(),
                    userId,
                    stationId,
                    issueCategory,
                    rating,
                    feedback == null ? "" : feedback,
                    photoUrl == null ? "" : photoUrl,
                    status,
                    document.getTimestamp("createdAt")
            );

        } catch (RuntimeException error) {

            android.util.Log.w(
                    "SafeSipReports",
                    "Invalid report document: " + document.getId(),
                    error
            );

            return null;
        }
    }

    private boolean isCurrentUser(String expectedUserId) {

        FirebaseUser currentUser = auth.getCurrentUser();

        return currentUser != null &&
                expectedUserId.equals(currentUser.getUid());
    }

    private String getErrorMessage(
            Exception error,
            String fallbackMessage
    ) {
        return error.getMessage() == null
                ? fallbackMessage
                : error.getMessage();
    }
}
