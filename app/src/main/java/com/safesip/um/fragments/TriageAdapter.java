package com.safesip.um.fragments;

import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.safesip.um.R;
import com.safesip.um.models.StationTriageSummary;
import java.util.List;
import java.util.Locale;

public class TriageAdapter extends RecyclerView.Adapter<TriageAdapter.ViewHolder> {

    public interface OnResolveListener {
        void onResolveClicked(StationTriageSummary summary, int position);
    }

    private final List<StationTriageSummary> items;
    private final OnResolveListener listener;

    public TriageAdapter(List<StationTriageSummary> items, OnResolveListener listener) {
        this.items = items;
        this.listener = listener;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_triage_card, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        StationTriageSummary item = items.get(position);
        holder.tvStationTitle.setText(item.location + " (" + item.stationId + ")");
        holder.tvStationStats.setText(String.format(
                Locale.ROOT, "%d reports • Avg %.1f★", item.reviewCount, item.averageRating));
        holder.tvAiSummary.setText(item.aiSummary);
        holder.tvSeverityBadge.setText(item.severityTag);

        switch (item.severityTag) {
            case "HIGH":
                holder.tvSeverityBadge.setBackgroundColor(Color.parseColor("#D32F2F"));
                break;
            case "MEDIUM":
                holder.tvSeverityBadge.setBackgroundColor(Color.parseColor("#F57C00"));
                break;
            default:
                holder.tvSeverityBadge.setBackgroundColor(Color.parseColor("#388E3C"));
                break;
        }

        holder.btnMarkResolved.setOnClickListener(v -> {
            int pos = holder.getAdapterPosition();
            if (pos != RecyclerView.NO_POSITION && listener != null) {
                listener.onResolveClicked(items.get(pos), pos);
            }
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tvStationTitle, tvSeverityBadge, tvStationStats, tvAiSummary;
        Button btnMarkResolved;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvStationTitle = itemView.findViewById(R.id.tvStationTitle);
            tvSeverityBadge = itemView.findViewById(R.id.tvSeverityBadge);
            tvStationStats = itemView.findViewById(R.id.tvStationStats);
            tvAiSummary = itemView.findViewById(R.id.tvAiSummary);
            btnMarkResolved = itemView.findViewById(R.id.btnMarkResolved);
        }
    }
}
