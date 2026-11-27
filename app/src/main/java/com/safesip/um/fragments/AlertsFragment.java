package com.safesip.um.fragments;

import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.safesip.um.R;

public class AlertsFragment extends Fragment {

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_alerts, container, false);

        LinearLayout pillHeader = view.findViewById(R.id.pillAlertsHeader);
        TextView tvTitle = view.findViewById(R.id.tvAlertsTitle);
        LinearLayout cardAIAnalysis = view.findViewById(R.id.cardAIAnalysis);
        ImageView ivTriageMascot = view.findViewById(R.id.ivTriageMascot);
        TextView tvMascotSpeech = view.findViewById(R.id.tvMascotSpeech);
        TextView tvAiReportOverview = view.findViewById(R.id.tvAiReportOverview);

        LinearLayout cardRepaired = view.findViewById(R.id.cardRepairedSummary);
        TextView tvRepairedCount = view.findViewById(R.id.tvRepairedCount);

        LinearLayout cardInProgress = view.findViewById(R.id.cardInProgressSummary);
        TextView tvInProgressCount = view.findViewById(R.id.tvInProgressCount);

        LinearLayout cardTrends = view.findViewById(R.id.cardStationTrends);
        ImageView ivWaveGraph = view.findViewById(R.id.ivWaveGraph);

        LinearLayout cardAlertsFeed = view.findViewById(R.id.cardAlertsFeed);
        LinearLayout containerAlertsList = view.findViewById(R.id.containerAlertsList);

        if (tvRepairedCount != null) {
            tvRepairedCount.setText("12");
        }
        if (tvInProgressCount != null) {
            tvInProgressCount.setText("3");
        }

        boolean isAdmin = false;
        if (cardAIAnalysis != null) {
            cardAIAnalysis.setVisibility(isAdmin ? View.VISIBLE : View.GONE);
            if (isAdmin) {
                if (tvMascotSpeech != null) {
                    tvMascotSpeech.setText("Sippy is monitoring urgent station tickets!");
                }
                if (tvAiReportOverview != null) {
                    tvAiReportOverview.setText(
                            "High priority: 1 broken cooler at FSKTM Level 1 & 1 low pressure alert at Perpustakaan Utama."
                    );
                }
            }
        }

        if (ivTriageMascot != null) {
            ivTriageMascot.setOnClickListener(v -> animateMascotBounce(v));
        }

        if (ivWaveGraph != null) {
            ivWaveGraph.setOnClickListener(v -> animateSubtlePulse(v));
        }

        if (cardRepaired != null) {
            cardRepaired.setOnClickListener(v -> animateCardTap(v));
        }

        if (cardInProgress != null) {
            cardInProgress.setOnClickListener(v -> animateCardTap(v));
        }

        if (containerAlertsList != null) {
            containerAlertsList.removeAllViews();
            addAlertItem(
                    containerAlertsList,
                    "KK13 Mahallah Aisyah • Filter Replaced",
                    "Water tastes crisp and cold again after routine filter maintenance.",
                    "Repaired"
            );
            addAlertItem(
                    containerAlertsList,
                    "FSKTM Block A • Low Pressure",
                    "Slightly slower flow during peak class hours; maintenance team checked.",
                    "In Progress"
            );
            addAlertItem(
                    containerAlertsList,
                    "Perpustakaan Utama • Cooler Check",
                    "Chiller unit scheduled for inspection; ambient and filtered tap available.",
                    "In Progress"
            );
        }

        animateEntrance(pillHeader, 0);
        animateEntrance(tvTitle, 40);
        animateEntrance(cardAIAnalysis, 80);
        animateEntrance(cardRepaired, 100);
        animateEntrance(cardInProgress, 130);
        animateEntrance(cardTrends, 160);
        animateEntrance(cardAlertsFeed, 190);

        return view;
    }

    private void addAlertItem(@NonNull LinearLayout parent,
                              @NonNull String title,
                              @NonNull String detail,
                              @NonNull String status) {
        LinearLayout row = new LinearLayout(requireContext());
        row.setOrientation(LinearLayout.VERTICAL);
        row.setBackgroundResource(R.drawable.bg_art_pill);
        row.setBackgroundTintList(ColorStateList.valueOf(0xFFEBF6FE));
        int padH = dpToPx(14);
        int padV = dpToPx(10);
        row.setPadding(padH, padV, padH, padV);

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        params.topMargin = dpToPx(8);
        row.setLayoutParams(params);

        TextView tvItemTitle = new TextView(requireContext());
        tvItemTitle.setText(title + " • " + status);
        tvItemTitle.setTextColor(requireContext().getColor(R.color.text_inky));
        tvItemTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        tvItemTitle.setTypeface(tvItemTitle.getTypeface(), Typeface.BOLD);

        TextView tvItemDetail = new TextView(requireContext());
        tvItemDetail.setText(detail);
        tvItemDetail.setTextColor(requireContext().getColor(R.color.text_muted_blue));
        tvItemDetail.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        LinearLayout.LayoutParams detailParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        detailParams.topMargin = dpToPx(2);
        tvItemDetail.setLayoutParams(detailParams);

        row.addView(tvItemTitle);
        row.addView(tvItemDetail);
        parent.addView(row);
    }

    private int dpToPx(int dp) {
        return Math.round(dp * requireContext().getResources().getDisplayMetrics().density);
    }

    private void animateEntrance(@Nullable View v, long delayMs) {
        if (v == null || v.getVisibility() != View.VISIBLE) return;
        v.setAlpha(0f);
        v.setTranslationY(12f);
        v.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(delayMs)
                .setDuration(240)
                .start();
    }

    private void animateCardTap(@NonNull View v) {
        v.animate()
                .scaleX(0.98f)
                .scaleY(0.98f)
                .setDuration(80)
                .withEndAction(() -> v.animate().scaleX(1f).scaleY(1f).setDuration(120).start())
                .start();
    }

    private void animateMascotBounce(@NonNull View v) {
        v.animate()
                .scaleX(1.14f)
                .scaleY(1.14f)
                .setDuration(110)
                .withEndAction(() -> v.animate().scaleX(1f).scaleY(1f).setDuration(140).start())
                .start();
    }

    private void animateSubtlePulse(@NonNull View v) {
        v.animate()
                .scaleX(0.99f)
                .scaleY(0.99f)
                .setDuration(90)
                .withEndAction(() -> v.animate().scaleX(1f).scaleY(1f).setDuration(120).start())
                .start();
    }
}