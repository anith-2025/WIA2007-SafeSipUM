package com.safesip.um.fragments;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.RatingBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.safesip.um.R;
import com.safesip.um.models.StationReport;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

// Report history adapter - Member 4
public class ReportHistoryAdapter extends
        RecyclerView.Adapter<ReportHistoryAdapter.ReportViewHolder> {

    private final List<StationReport> reports = new ArrayList<>();
    private final OnPhotoClickListener photoClickListener;

    private final SimpleDateFormat dateFormat =
            new SimpleDateFormat(
                    "dd MMM yyyy, h:mm a",
                    Locale.getDefault()
            );

    public interface OnPhotoClickListener {
        void onPhotoClick(StationReport report);
    }

    public ReportHistoryAdapter(
            OnPhotoClickListener photoClickListener
    ) {
        this.photoClickListener = photoClickListener;
    }

    // Replace the displayed reports with the latest data.
    public void setReports(List<StationReport> newReports) {

        reports.clear();

        if (newReports != null) {
            reports.addAll(newReports);
        }

        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ReportViewHolder onCreateViewHolder(
            @NonNull ViewGroup parent,
            int viewType
    ) {

        View view = LayoutInflater.from(parent.getContext())
                .inflate(
                        R.layout.item_report_history,
                        parent,
                        false
                );

        return new ReportViewHolder(view);
    }

    @Override
    public void onBindViewHolder(
            @NonNull ReportViewHolder holder,
            int position
    ) {

        StationReport report = reports.get(position);

        holder.tvStation.setText(report.getStationId());

        holder.tvCategory.setText(report.getIssueCategory());

        holder.tvStatus.setText(report.getStatus());

        holder.ratingBar.setRating((float) report.getRating());

        String feedback = report.getFeedback();

        holder.tvFeedback.setText(
                feedback == null || feedback.trim().isEmpty()
                        ? "No additional feedback provided."
                        : feedback
        );

        if (report.getCreatedAt() != null) {

            holder.tvDate.setText(
                    dateFormat.format(
                            report.getCreatedAt().toDate()
                    )
            );

        } else {

            holder.tvDate.setText(
                    "Submission time unavailable"
            );
        }

        holder.btnViewPhoto.setOnClickListener(v -> {

            int currentPosition =
                    holder.getAdapterPosition();

            if (currentPosition != RecyclerView.NO_POSITION
                    && photoClickListener != null) {

                photoClickListener.onPhotoClick(
                        reports.get(currentPosition)
                );
            }
        });
    }

    @Override
    public int getItemCount() {
        return reports.size();
    }

    static class ReportViewHolder
            extends RecyclerView.ViewHolder {

        final TextView tvStation;
        final TextView tvCategory;
        final TextView tvStatus;
        final TextView tvFeedback;
        final TextView tvDate;
        final RatingBar ratingBar;
        final MaterialButton btnViewPhoto;

        ReportViewHolder(@NonNull View itemView) {

            super(itemView);

            tvStation = itemView.findViewById(
                    R.id.tvHistoryStation
            );

            tvCategory = itemView.findViewById(
                    R.id.tvHistoryCategory
            );

            tvStatus = itemView.findViewById(
                    R.id.tvHistoryReportStatus
            );

            tvFeedback = itemView.findViewById(
                    R.id.tvHistoryFeedback
            );

            tvDate = itemView.findViewById(
                    R.id.tvHistoryDate
            );

            ratingBar = itemView.findViewById(
                    R.id.ratingHistory
            );

            btnViewPhoto = itemView.findViewById(
                    R.id.btnViewReportPhoto
            );
        }
    }
}