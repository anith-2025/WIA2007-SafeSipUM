package com.safesip.um.fragments;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RatingBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButton;
import com.safesip.um.R;

public class ReportFragment extends Fragment {

    private String selectedCategory = "Low Pressure";

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_report, container, false);

        LinearLayout pillHeader = view.findViewById(R.id.pillReportHeader);
        TextView tvTitle = view.findViewById(R.id.tvReportTitle);
        LinearLayout formCard = view.findViewById(R.id.cardReportForm);

        Spinner spinnerStation = view.findViewById(R.id.spinnerWaterStation);
        MaterialButton btnBrokenCooler = view.findViewById(R.id.btnBrokenCooler);
        MaterialButton btnLowPressure = view.findViewById(R.id.btnLowPressure);
        MaterialButton btnDirtyFilter = view.findViewById(R.id.btnDirtyFilter);
        MaterialButton btnLeakingTap = view.findViewById(R.id.btnLeakingTap);
        RatingBar ratingBar = view.findViewById(R.id.ratingBar);
        EditText etFeedbackNote = view.findViewById(R.id.etFeedbackNote);
        MaterialButton btnMediaCapture = view.findViewById(R.id.btnMediaCapture);
        Button btnSubmitReport = view.findViewById(R.id.btnSubmitReport);

        if (spinnerStation != null) {
            String[] sampleStations = {
                    "FSKTM Block A - Ground Floor",
                    "FSKTM Block B - Level 2",
                    "Perpustakaan Utama - Main Lobby",
                    "KK13 Mahallah Aisyah - Pantry"
            };
            ArrayAdapter<String> adapter = new ArrayAdapter<>(
                    requireContext(),
                    android.R.layout.simple_spinner_dropdown_item,
                    sampleStations
            );
            spinnerStation.setAdapter(adapter);
        }

        setupCategoryButton(btnBrokenCooler, "Broken Cooler");
        setupCategoryButton(btnLowPressure, "Low Pressure");
        setupCategoryButton(btnDirtyFilter, "Dirty Filter");
        setupCategoryButton(btnLeakingTap, "Leaking Tap");

        if (btnMediaCapture != null) {
            addSpringBounce(btnMediaCapture);
            btnMediaCapture.setOnClickListener(v -> {
                // TODO (Member 4): Launch camera/gallery photo picker for station report
                Toast.makeText(requireContext(), "Photo picker hook ready for Member 4", Toast.LENGTH_SHORT).show();
            });
        }

        if (btnSubmitReport != null) {
            addSpringBounce(btnSubmitReport);
            btnSubmitReport.setOnClickListener(v -> {
                float rating = ratingBar != null ? ratingBar.getRating() : 4.0f;
                String note = etFeedbackNote != null ? etFeedbackNote.getText().toString().trim() : "";
                // TODO (Member 4 & Member 2): Validate and submit station report + rating
                Toast.makeText(
                        requireContext(),
                        "Selected: " + selectedCategory + " (" + rating + "★)" + (note.isEmpty() ? "" : " • Note ready"),
                        Toast.LENGTH_SHORT
                ).show();
            });
        }

        bounceIn(pillHeader, 0L);
        bounceIn(tvTitle, 60L);
        bounceIn(formCard, 120L);

        return view;
    }

    private void setupCategoryButton(MaterialButton button, String categoryName) {
        if (button == null) return;
        button.setOnClickListener(v -> {
            selectedCategory = categoryName;
            v.animate()
                    .scaleX(0.92f)
                    .scaleY(0.92f)
                    .setDuration(85L)
                    .withEndAction(() -> v.animate()
                            .scaleX(1.04f)
                            .scaleY(1.04f)
                            .setInterpolator(new OvershootInterpolator(2.2f))
                            .setDuration(180L)
                            .withEndAction(() -> v.animate()
                                    .scaleX(1f)
                                    .scaleY(1f)
                                    .setDuration(120L)
                                    .start())
                            .start())
                    .start();
        });
    }

    private void addSpringBounce(View view) {
        view.setOnTouchListener((v, event) -> {
            if (event.getAction() == android.view.MotionEvent.ACTION_DOWN) {
                v.animate().scaleX(0.96f).scaleY(0.96f).setDuration(90L).start();
            } else if (event.getAction() == android.view.MotionEvent.ACTION_UP
                    || event.getAction() == android.view.MotionEvent.ACTION_CANCEL) {
                v.animate().scaleX(1f).scaleY(1f)
                        .setInterpolator(new OvershootInterpolator(2.0f))
                        .setDuration(200L).start();
            }
            return false;
        });
    }

    private void bounceIn(View target, long delay) {
        if (target == null) return;
        target.setAlpha(0f);
        target.setScaleX(0.94f);
        target.setScaleY(0.94f);
        target.setTranslationY(22f);
        target.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .translationY(0f)
                .setInterpolator(new OvershootInterpolator(1.3f))
                .setStartDelay(delay)
                .setDuration(360L)
                .start();
    }
}