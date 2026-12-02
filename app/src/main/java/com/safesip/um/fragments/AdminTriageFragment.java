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
import com.safesip.um.R;
import com.safesip.um.models.Review;
import com.safesip.um.models.StationTriageSummary;
import com.safesip.um.utils.MaintenanceNLPEngine;
import java.util.ArrayList;
import java.util.List;

public class AdminTriageFragment extends Fragment {

    private TextView tvQueueCount;
    private RecyclerView rvTriageQueue;
    private TriageAdapter adapter;
    private final List<StationTriageSummary> activeQueue = new ArrayList<>();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_admin_triage, container, false);

        tvQueueCount = view.findViewById(R.id.tvQueueCount);
        rvTriageQueue = view.findViewById(R.id.rvTriageQueue);
        Button btnRefresh = view.findViewById(R.id.btnRefreshTriage);

        rvTriageQueue.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new TriageAdapter(activeQueue, (summary, position) -> {
            summary.isResolved = true;
            activeQueue.remove(position);
            adapter.notifyItemRemoved(position);
            updateQueueCount();
            Toast.makeText(requireContext(),
                    summary.stationId + " marked as resolved", Toast.LENGTH_SHORT).show();
        });
        rvTriageQueue.setAdapter(adapter);

        btnRefresh.setOnClickListener(v -> runNlpTriage());

        runNlpTriage();
        return view;
    }

    private void runNlpTriage() {
        // TODO: Replace getSampleReviews() with Firestore or assets/reviews.json later
        List<Review> reviews = getSampleReviews();

        activeQueue.clear();
        for (StationTriageSummary s : MaintenanceNLPEngine.analyzeAndPrioritize(reviews)) {
            if (!s.isResolved) {
                activeQueue.add(s);
            }
        }
        adapter.notifyDataSetChanged();
        updateQueueCount();
    }

    private void updateQueueCount() {
        tvQueueCount.setText(activeQueue.size() + " stations need attention");
    }

    private List<Review> getSampleReviews() {
        List<Review> list = new ArrayList<>();
        list.add(new Review("ST-01", "FSKTM Block A - Ground Floor",
                "Water has a weird metallic taste and the filter light is red.", 1.5f, 1));
        list.add(new Review("ST-01", "FSKTM Block A - Ground Floor",
                "Still tastes dirty and smells bad today.", 1.0f, 1));
        list.add(new Review("ST-02", "Main Library Level 2",
                "Tap is leaking nonstop, huge puddle and slippery floor.", 2.0f, 2));
        list.add(new Review("ST-03", "KK12 Café",
                "Water pressure is very slow, takes forever to fill a bottle.", 3.0f, 4));
        return list;
    }
}