package com.safesip.um.utils;

import com.safesip.um.models.Review;
import com.safesip.um.models.StationTriageSummary;
import com.safesip.um.repositories.MaintenanceRepository;
import com.safesip.um.repositories.ReportRepository;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MaintenanceNLPEngine {

    // Exact categories from ReportRepository.VALID_CATEGORIES
    public static final String CAT_BROKEN_COOLER = "Broken Cooler";
    public static final String CAT_DIRTY_FILTER  = "Dirty Filter";
    public static final String CAT_LEAKING_TAP   = "Leaking Tap";
    public static final String CAT_LOW_PRESSURE  = "Low Pressure";

    private static final Map<String, List<String>> CATEGORY_KEYWORDS = new LinkedHashMap<>();

    static {
        CATEGORY_KEYWORDS.put(CAT_DIRTY_FILTER, Arrays.asList(
                "taste", "smell", "odor", "weird", "metallic", "rust", "dirty",
                "cloudy", "murky", "filter", "red light", "expired", "contaminated", "gross"
        ));
        CATEGORY_KEYWORDS.put(CAT_BROKEN_COOLER, Arrays.asList(
                "broken", "dead", "not working", "out of order", "no water",
                "nothing comes out", "power", "off", "unusable", "button stuck", "warm", "hot"
        ));
        CATEGORY_KEYWORDS.put(CAT_LEAKING_TAP, Arrays.asList(
                "leak", "leaking", "drip", "dripping", "puddle", "wet",
                "flood", "slip", "slippery", "overflow", "spill", "wasting"
        ));
        CATEGORY_KEYWORDS.put(CAT_LOW_PRESSURE, Arrays.asList(
                "slow", "weak", "low pressure", "trickle", "barely", "takes forever", "thin stream"
        ));
    }

    private static class ScoredReview {
        final Review review;
        final int score;

        ScoredReview(Review review, int score) {
            this.review = review;
            this.score = score;
        }
    }

    public static List<StationTriageSummary> analyzeAndPrioritize(
            List<Review> reviews,
            Map<String, String> activeNotificationIdsByStation
    ) {
        Map<String, List<Review>> byStation = new LinkedHashMap<>();

        for (Review r : reviews) {
            if (r == null || r.stationId == null) {
                continue;
            }
            // Skip already-resolved reports from the active triage queue
            if (ReportRepository.STATUS_RESOLVED.equals(r.status)) {
                continue;
            }
            byStation.computeIfAbsent(r.stationId, k -> new ArrayList<>()).add(r);
        }

        List<StationTriageSummary> results = new ArrayList<>();

        for (Map.Entry<String, List<Review>> entry : byStation.entrySet()) {
            String stationId = entry.getKey();
            List<Review> stationReviews = entry.getValue();

            StationTriageSummary summary = new StationTriageSummary();
            summary.stationId = stationId;
            summary.location = stationReviews.get(0).location;
            summary.reviewCount = stationReviews.size();
            summary.activeNotificationId = activeNotificationIdsByStation == null
                    ? null
                    : activeNotificationIdsByStation.get(stationId);

            Map<String, Integer> categoryCounts = new LinkedHashMap<>();
            Map<String, Integer> keywordCounts = new HashMap<>();
            List<ScoredReview> eligiblePending = new ArrayList<>();

            double ratingSum = 0.0;
            int totalScore = 0;

            for (Review r : stationReviews) {
                ratingSum += r.rating;
                if (r.reportId != null && !r.reportId.isEmpty()) {
                    summary.allReportIds.add(r.reportId);
                }

                // 1. Primary signal: actual structured issueCategory from Firestore
                int reportScore = getCategoryWeight(r.issueCategory);
                if (r.issueCategory != null && !r.issueCategory.trim().isEmpty()) {
                    categoryCounts.merge(r.issueCategory, 1, Integer::sum);
                }

                // 2. Primary signal: actual star rating (1★ = +8, 2★ = +6, 3★ = +4, 4★ = +2, 5★ = +0)
                double clampedRating = Math.max(1.0, Math.min(5.0, r.rating));
                reportScore += (int) Math.round((5.0 - clampedRating) * 2.0);

                // 3. Secondary NLP signal: recurring keywords in feedback text (capped at +3 per review)
                String text = r.reviewText == null ? "" : r.reviewText.toLowerCase(Locale.ROOT);
                int keywordBoost = 0;
                for (Map.Entry<String, List<String>> catEntry : CATEGORY_KEYWORDS.entrySet()) {
                    for (String kw : catEntry.getValue()) {
                        if (text.contains(kw)) {
                            keywordCounts.merge(kw, 1, Integer::sum);
                            if (keywordBoost < 3) {
                                keywordBoost += 1;
                            }
                            // Only count keyword-inferred category if structured category is missing
                            if (r.issueCategory == null || r.issueCategory.trim().isEmpty()) {
                                categoryCounts.merge(catEntry.getKey(), 1, Integer::sum);
                            }
                            break;
                        }
                    }
                }
                reportScore += keywordBoost;
                totalScore += reportScore;

                // Track Pending reports without an existing maintenanceNotificationId
                boolean isUnlinked = r.maintenanceNotificationId == null
                        || r.maintenanceNotificationId.trim().isEmpty();
                if (ReportRepository.STATUS_PENDING.equals(r.status)
                        && isUnlinked
                        && r.reportId != null
                        && !r.reportId.isEmpty()) {
                    eligiblePending.add(new ScoredReview(r, reportScore));
                }
            }

            // Pick up to MAX_REPORTS_PER_OPERATION (3) highest-priority Pending reports
            eligiblePending.sort((a, b) -> Integer.compare(b.score, a.score));
            summary.eligiblePendingCount = eligiblePending.size();
            int limit = Math.min(MaintenanceRepository.MAX_REPORTS_PER_OPERATION, eligiblePending.size());
            for (int i = 0; i < limit; i++) {
                summary.selectedReportIds.add(eligiblePending.get(i).review.reportId);
            }

            summary.averageRating = (float) (ratingSum / stationReviews.size());
            summary.priorityScore = totalScore;
            summary.severityTag = totalScore >= 18 ? "HIGH" : (totalScore >= 10 ? "MEDIUM" : "LOW");

            summary.categories = new ArrayList<>(categoryCounts.keySet());
            summary.topKeywords = getTopKeywords(keywordCounts);

            String primaryCategory = getPrimaryCategory(categoryCounts);
            summary.recommendedStationStatus = CAT_LOW_PRESSURE.equals(primaryCategory)
                    ? MaintenanceRepository.STATION_LOW_PRESSURE
                    : MaintenanceRepository.STATION_OUT_OF_ORDER;

            summary.aiSummary = buildSummaryText(summary, primaryCategory);
            results.add(summary);
        }

        // Highest priority stations first
        results.sort((a, b) -> Integer.compare(b.priorityScore, a.priorityScore));
        return results;
    }

    private static int getCategoryWeight(String category) {
        if (category == null) {
            return 2;
        }
        switch (category) {
            case CAT_BROKEN_COOLER: return 6;
            case CAT_DIRTY_FILTER:  return 5;
            case CAT_LEAKING_TAP:   return 4;
            case CAT_LOW_PRESSURE:  return 3;
            default:                return 2;
        }
    }

    private static String getPrimaryCategory(Map<String, Integer> categoryCounts) {
        String bestCategory = "General issue";
        int maxCount = -1;
        for (Map.Entry<String, Integer> e : categoryCounts.entrySet()) {
            if (e.getValue() > maxCount) {
                maxCount = e.getValue();
                bestCategory = e.getKey();
            }
        }
        return bestCategory;
    }

    private static List<String> getTopKeywords(Map<String, Integer> counts) {
        List<Map.Entry<String, Integer>> list = new ArrayList<>(counts.entrySet());
        list.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
        List<String> top = new ArrayList<>();
        for (int i = 0; i < Math.min(3, list.size()); i++) {
            top.add(list.get(i).getKey() + " (" + list.get(i).getValue() + "x)");
        }
        return top;
    }

    private static String buildSummaryText(StationTriageSummary s, String primaryIssue) {
        String stateText = s.isInProgress()
                ? "Maintenance in progress."
                : String.format(Locale.ROOT, "Ready to link %d/%d pending report(s).",
                s.selectedReportIds.size(), s.eligiblePendingCount);

        String keywords = s.topKeywords.isEmpty()
                ? "none"
                : String.join(", ", s.topKeywords);

        return String.format(
                Locale.ROOT,
                "%d active report(s) (avg %.1f★). Primary issue: %s. Keywords: %s. %s",
                s.reviewCount, s.averageRating, primaryIssue, keywords, stateText
        );
    }
}