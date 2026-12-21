package com.safesip.um.fragments;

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
import com.safesip.um.R;
import com.safesip.um.models.StationReport;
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
    private RecyclerView rvTriageQueue;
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
        rvTriageQueue = view.findViewById(R.id.rvTriageQueue);
        Button btnRefresh = view.findViewById(R.id.btnRefreshTriage);

        rvTriageQueue.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new TriageAdapter(activeQueue, (summary, position) -> resolveStationMaintenance(summary, position));
        rvTriageQueue.setAdapter(adapter);

        btnRefresh.setOnClickListener(v -> loadPendingReportsAndTriage());

        loadPendingReportsAndTriage();
        return view;
    }

    private void loadPendingReportsAndTriage() {
        if (!isAdded()) return;
        tvQueueCount.setText("Loading triage queue...");

        db.collection("stations").get().addOnSuccessListener(stationsSnapshot -> {
            Map<String, String> stationNames = new HashMap<>();
            for (DocumentSnapshot doc : stationsSnapshot.getDocuments()) {
                String name = doc.getString("name");
                String cat = doc.getString("category");
                if (name != null) {
                    stationNames.put(doc.getId(), name + (cat != null ? " (" + cat + ")" : ""));
                }
            }

            db.collection("reports")
                    .whereEqualTo("status", ReportRepository.STATUS_PENDING)
                    .get()
                    .addOnSuccessListener(reportsSnapshot -> {
                        if (!isAdded()) return;
                        List<StationReport> reports = new ArrayList<>();
                        for (DocumentSnapshot doc : reportsSnapshot.getDocuments()) {
                            StationReport report = parseReport(doc);
                            if (report != null) {
                                reports.add(report);
                            }
                        }

                        activeQueue.clear();
                        for (StationTriageSummary s : MaintenanceNLPEngine.analyzeAndPrioritize(reports, stationNames)) {
                            if (!s.isResolved) {
                                activeQueue.add(s);
                            }
                        }
                        adapter.notifyDataSetChanged();
                        updateQueueCount();
                    })
                    .addOnFailureListener(e -> {
                        if (!isAdded()) return;
                        Toast.makeText(requireContext(), "Failed to load reports: " + (e.getMessage() != null ? e.getMessage() : "Unknown error"), Toast.LENGTH_SHORT).show();
                        tvQueueCount.setText("Error loading queue");
                    });
        }).addOnFailureListener(e -> {
            if (!isAdded()) return;
            Toast.makeText(requireContext(), "Failed to load stations: " + (e.getMessage() != null ? e.getMessage() : "Unknown error"), Toast.LENGTH_SHORT).show();
        });
    }

    private StationReport parseReport(DocumentSnapshot doc) {
        try {
            String userId = doc.getString("userId");
            String stationId = doc.getString("stationId");
            String issueCategory = doc.getString("issueCategory");
            Double rating = doc.getDouble("rating");
            String feedback = doc.getString("feedback");
            String photoUrl = doc.getString("photoUrl");
            String status = doc.getString("status");

            if (stationId == null || rating == null) return null;

            return new StationReport(
                    doc.getId(),
                    userId != null ? userId : "",
                    stationId,
                    issueCategory != null ? issueCategory : "General Issue",
                    rating,
                    feedback != null ? feedback : "",
                    photoUrl != null ? photoUrl : "",
                    status != null ? status : ReportRepository.STATUS_PENDING,
                    doc.getTimestamp("createdAt")
            );
        } catch (Exception ex) {
            return null;
        }
    }

    private void resolveStationMaintenance(StationTriageSummary summary, int position) {
        if (summary.stationId == null || summary.reportIds == null || summary.reportIds.isEmpty()) {
            Toast.makeText(requireContext(), "No associated reports found for resolution.", Toast.LENGTH_SHORT).show();
            return;
        }

        List<String> reportIdsToUse = new ArrayList<>(summary.reportIds);
        if (reportIdsToUse.size() > MaintenanceRepository.MAX_REPORTS_PER_OPERATION) {
            reportIdsToUse = reportIdsToUse.subList(0, MaintenanceRepository.MAX_REPORTS_PER_OPERATION);
        }

        String title = "Maintenance Resolution: " + summary.location;
        String message = summary.aiSummary != null ? summary.aiSummary : "Resolved via AI Admin Triage.";

        Toast.makeText(requireContext(), "Initiating maintenance for " + summary.stationId + "...", Toast.LENGTH_SHORT).show();

        maintenanceRepository.startMaintenance(
                summary.stationId,
                reportIdsToUse,
                title,
                message,
                MaintenanceRepository.STATION_OUT_OF_ORDER,
                new MaintenanceRepository.StartCallback() {
                    @Override
                    public void onSuccess(String notificationId) {
                        if (!isAdded()) return;
                        maintenanceRepository.completeMaintenance(
                                notificationId,
                                MaintenanceRepository.STATION_WORKING,
                                new MaintenanceRepository.CompleteCallback() {
                                    @Override
                                    public void onSuccess() {
                                        if (!isAdded()) return;
                                        summary.isResolved = true;
                                        if (position >= 0 && position < activeQueue.size()) {
                                            activeQueue.remove(position);
                                            adapter.notifyItemRemoved(position);
                                        } else {
                                            activeQueue.remove(summary);
                                            adapter.notifyDataSetChanged();
                                        }
                                        updateQueueCount();
                                        Toast.makeText(requireContext(),
                                                summary.stationId + " marked as resolved successfully.", Toast.LENGTH_SHORT).show();
                                    }

                                    @Override
                                    public void onFailure(String errorMessage) {
                                        if (!isAdded()) return;
                                        Toast.makeText(requireContext(),
                                                "Failed to complete maintenance: " + errorMessage, Toast.LENGTH_LONG).show();
                                    }
                                }
                        );
                    }

                    @Override
                    public void onFailure(String errorMessage) {
                        if (!isAdded()) return;
                        Toast.makeText(requireContext(),
                                "Failed to start maintenance: " + errorMessage, Toast.LENGTH_LONG).show();
                    }
                }
        );
    }

    private void updateQueueCount() {
        if (tvQueueCount != null) {
            tvQueueCount.setText(activeQueue.size() + " stations need attention");
        }
    }
}
