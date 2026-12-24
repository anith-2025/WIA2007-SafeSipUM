package com.safesip.um.fragments;

import android.app.AlertDialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Source;
import com.safesip.um.R;
import com.safesip.um.models.Review;
import com.safesip.um.models.StationTriageSummary;
import com.safesip.um.repositories.MaintenanceRepository;
import com.safesip.um.repositories.ReportRepository;
import com.safesip.um.utils.MaintenanceNLPEngine;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class AdminTriageFragment extends Fragment {

    private TextView tvQueueCount;
    private Button btnRefresh;
    private TriageAdapter adapter;
    private final List<StationTriageSummary> activeQueue = new ArrayList<>();

    private FirebaseFirestore db;
    private MaintenanceRepository maintenanceRepository;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_admin_triage, container, false);

        db = FirebaseFirestore.getInstance();
        maintenanceRepository = new MaintenanceRepository();

        tvQueueCount = view.findViewById(R.id.tvQueueCount);
        RecyclerView rvTriageQueue = view.findViewById(R.id.rvTriageQueue);
        btnRefresh = view.findViewById(R.id.btnRefreshTriage);

        rvTriageQueue.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new TriageAdapter(activeQueue, this::handleTriageAction);
        rvTriageQueue.setAdapter(adapter);

        btnRefresh.setOnClickListener(v -> loadTriageFromFirestore());

        loadTriageFromFirestore();
        return view;
    }

    private void loadTriageFromFirestore() {
        btnRefresh.setEnabled(false);
        tvQueueCount.setText("Loading live reports...");

        // Step 1: Load stations to get readable names and activeMaintenanceNotificationId
        db.collection("stations")
                .get(Source.SERVER)
                .addOnSuccessListener(stationSnapshot -> {
                    Map<String, String> stationNames = new HashMap<>();
                    Map<String, String> activeNotifications = new HashMap<>();

                    for (DocumentSnapshot doc : stationSnapshot.getDocuments()) {
                        String id = doc.getId();
                        String name = doc.getString("name");
                        if (name == null || name.trim().isEmpty()) {
                            name = doc.getString("location");
                        }
                        stationNames.put(id, (name == null || name.trim().isEmpty()) ? id : name);

                        String activeNotifId = doc.getString("activeMaintenanceNotificationId");
                        if (activeNotifId != null && !activeNotifId.trim().isEmpty()) {
                            activeNotifications.put(id, activeNotifId);
                        }
                    }

                    // Step 2: Load actual reports from Firestore keeping real document IDs
                    db.collection("reports")
                            .get(Source.SERVER)
                            .addOnSuccessListener(reportSnapshot -> {
                                if (!isAdded()) return;

                                List<Review> reviews = new ArrayList<>();
                                for (DocumentSnapshot doc : reportSnapshot.getDocuments()) {
                                    String stationId = doc.getString("stationId");
                                    String status = doc.getString("status");
                                    Double rating = doc.getDouble("rating");
                                    if (stationId == null || status == null || rating == null) {
                                        continue;
                                    }

                                    String location = stationNames.getOrDefault(stationId, stationId);
                                    String issueCategory = doc.getString("issueCategory");
                                    String feedback = doc.getString("feedback");
                                    String linkedNotifId = doc.getString("maintenanceNotificationId");

                                    reviews.add(new Review(
                                            doc.getId(),
                                            stationId,
                                            location,
                                            issueCategory == null ? "" : issueCategory,
                                            feedback == null ? "" : feedback,
                                            rating,
                                            status,
                                            linkedNotifId
                                    ));
                                }

                                activeQueue.clear();
                                activeQueue.addAll(
                                        MaintenanceNLPEngine.analyzeAndPrioritize(
                                                reviews, activeNotifications
                                        )
                                );
                                adapter.notifyDataSetChanged();
                                updateQueueCount();
                                btnRefresh.setEnabled(true);
                            })
                            .addOnFailureListener(error -> {
                                if (!isAdded()) return;
                                btnRefresh.setEnabled(true);
                                tvQueueCount.setText("Failed to load reports");
                                showToast(error.getMessage() != null
                                        ? error.getMessage()
                                        : "Unable to load reports.");
                            });
                })
                .addOnFailureListener(error -> {
                    if (!isAdded()) return;
                    btnRefresh.setEnabled(true);
                    tvQueueCount.setText("Failed to load stations");
                    showToast(error.getMessage() != null
                            ? error.getMessage()
                            : "Unable to load stations.");
                });
    }

    private void handleTriageAction(StationTriageSummary summary) {
        if (summary.isInProgress()) {
            showCompleteMaintenanceDialog(summary);
        } else {
            showStartMaintenanceDialog(summary);
        }
    }

    private void showStartMaintenanceDialog(StationTriageSummary summary) {
        if (summary.selectedReportIds.isEmpty()) {
            showToast("No unlinked pending reports available for this station.");
            return;
        }

        final String[] statuses = {
                MaintenanceRepository.STATION_OUT_OF_ORDER,
                MaintenanceRepository.STATION_LOW_PRESSURE
        };
        int checkedItem = MaintenanceRepository.STATION_LOW_PRESSURE.equals(summary.recommendedStationStatus)
                ? 1 : 0;
        final int[] selectedIndex = {checkedItem};

        new AlertDialog.Builder(requireContext())
                .setTitle("Start Maintenance: " + summary.location)
                .setSingleChoiceItems(statuses, checkedItem, (d, which) -> selectedIndex[0] = which)
                .setPositiveButton("Start (" + summary.selectedReportIds.size() + " report(s))", (d, w) -> {
                    String title = "Maintenance: " + summary.location;
                    String message = summary.aiSummary;
                    String stationStatus = statuses[selectedIndex[0]];

                    // Enforce MAX_REPORTS_PER_OPERATION (3) safeguard
                    List<String> idsToLink = new ArrayList<>(
                            summary.selectedReportIds.subList(
                                    0,
                                    Math.min(MaintenanceRepository.MAX_REPORTS_PER_OPERATION,
                                            summary.selectedReportIds.size())
                            )
                    );

                    maintenanceRepository.startMaintenance(
                            summary.stationId,
                            idsToLink,
                            title,
                            message,
                            stationStatus,
                            new MaintenanceRepository.StartCallback() {
                                @Override
                                public void onSuccess(String notificationId) {
                                    if (!isAdded()) return;
                                    showToast("Maintenance started for " + summary.location);
                                    loadTriageFromFirestore();
                                }

                                @Override
                                public void onFailure(String errorMessage) {
                                    if (!isAdded()) return;
                                    showToast(errorMessage);
                                }
                            }
                    );
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showCompleteMaintenanceDialog(StationTriageSummary summary) {
        final String[] statuses = {
                MaintenanceRepository.STATION_WORKING,
                MaintenanceRepository.STATION_LOW_PRESSURE,
                MaintenanceRepository.STATION_OUT_OF_ORDER
        };
        final int[] selectedIndex = {0};

        new AlertDialog.Builder(requireContext())
                .setTitle("Complete Maintenance: " + summary.location)
                .setSingleChoiceItems(statuses, 0, (d, which) -> selectedIndex[0] = which)
                .setPositiveButton("Mark Resolved", (d, w) -> {
                    String finalStatus = statuses[selectedIndex[0]];

                    maintenanceRepository.completeMaintenance(
                            summary.activeNotificationId,
                            finalStatus,
                            new MaintenanceRepository.CompleteCallback() {
                                @Override
                                public void onSuccess() {
                                    if (!isAdded()) return;
                                    showToast(summary.location + " marked as resolved.");
                                    loadTriageFromFirestore();
                                }

                                @Override
                                public void onFailure(String errorMessage) {
                                    if (!isAdded()) return;
                                    showToast(errorMessage);
                                }
                            }
                    );
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void updateQueueCount() {
        tvQueueCount.setText(activeQueue.size() + " station(s) need attention");
    }

    private void showToast(String message) {
        Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show();
    }
}