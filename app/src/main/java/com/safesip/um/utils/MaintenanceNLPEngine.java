package com.safesip.um.utils;

import com.safesip.um.models.StationReport;
import com.safesip.um.models.StationTriageSummary;
import java.util.*;

public class MaintenanceNLPEngine {

    public static final String CAT_CONTAMINATED = "Bad taste / contaminated water / broken filter";
    public static final String CAT_OUT_OF_ORDER = "Completely out of order";
    public static final String CAT_LEAKING      = "Leaking (water wastage / slip hazard)";
    public static final String CAT_LOW_PRESSURE = "Low water pressure";

    private static final Map<String, List<String>> CATEGORY_KEYWORDS = new LinkedHashMap<>();

    static {
        CATEGORY_KEYWORDS.put(CAT_CONTAMINATED, Arrays.asList(
                "taste", "smell", "odor", "weird", "metallic", "rust", "dirty",
                "cloudy", "murky", "filter", "red light", "expired", "contaminated", "gross"
        ));
        CATEGORY_KEYWORDS.put(CAT_OUT_OF_ORDER, Arrays.asList(
                "broken", "dead", "not working", "out of order", "no water",
                "nothing comes out", "power", "off", "unusable", "button stuck"
        ));
        CATEGORY_KEYWORDS.put(CAT_LEAKING, Arrays.asList(
                "leak", "leaking", "drip", "dripping", "puddle", "wet",
                "flood", "slip", "slippery", "overflow", "spill", "wasting"
        ));
        CATEGORY_KEYWORDS.put(CAT_LOW_PRESSURE, Arrays.asList(
                "slow", "weak", "low pressure", "trickle", "barely", "takes forever", "thin stream"
        ));
    }

    public static List<StationTriageSummary> analyzeAndPrioritize(
            List<StationReport> reports,
            Map<String, String> stationNames
    ) {
        Map<String, List<StationReport>> byStation = new LinkedHashMap<>();
        for (StationReport r : reports) {
            if (r.getStationId() != null) {
                byStation.computeIfAbsent(r.getStationId(), k -> new ArrayList<>()).add(r);
            }
        }

        List<StationTriageSummary> results = new ArrayList<>();

        for (Map.Entry<String, List<StationReport>> entry : byStation.entrySet()) {
            String stationId = entry.getKey();
            List<StationReport> stationReports = entry.getValue();

            StationTriageSummary summary = new StationTriageSummary();
            summary.stationId = stationId;
            summary.location = stationNames != null && stationNames.containsKey(stationId)
                    ? stationNames.get(stationId)
                    : "Water Station " + stationId;
            summary.reviewCount = stationReports.size();
            summary.reportIds = new ArrayList<>();

            Map<String, Integer> categoryCounts = new LinkedHashMap<>();
            Map<String, Integer> keywordCounts = new HashMap<>();
            float ratingSum = 0f;
            int score = 0;

            for (StationReport r : stationReports) {
                if (r.getId() != null) {
                    summary.reportIds.add(r.getId());
                }
                ratingSum += (float) r.getRating();

                // 1. Consider actual issue categories from report
                String issueCat = r.getIssueCategory();
                if (issueCat != null) {
                    categoryCounts.merge(issueCat, 1, Integer::sum);
                    score += getIssueCategoryWeight(issueCat);
                }

                // 2. Consider rating (lower rating = higher priority)
                if (r.getRating() <= 2.0f) {
                    score += 4;
                } else if (r.getRating() <= 3.0f) {
                    score += 2;
                }

                // 3. Text feedback keyword analysis
                String text = r.getFeedback() == null ? "" : r.getFeedback().toLowerCase(Locale.ROOT);
                for (Map.Entry<String, List<String>> catEntry : CATEGORY_KEYWORDS.entrySet()) {
                    String category = catEntry.getKey();
                    for (String kw : catEntry.getValue()) {
                        if (text.contains(kw)) {
                            categoryCounts.merge(category, 1, Integer::sum);
                            keywordCounts.merge(kw, 1, Integer::sum);
                            score += 1;
                            break;
                        }
                    }
                }
            }

            summary.averageRating = ratingSum / stationReports.size();
            summary.priorityScore = score;
            summary.severityTag = score >= 12 ? "HIGH" : (score >= 6 ? "MEDIUM" : "LOW");

            summary.categories = new ArrayList<>(categoryCounts.keySet());
            summary.topKeywords = getTopKeywords(keywordCounts, 3);
            summary.aiSummary = buildSummaryText(summary, categoryCounts);

            results.add(summary);
        }

        results.sort((a, b) -> Integer.compare(b.priorityScore, a.priorityScore));
        return results;
    }

    private static int getIssueCategoryWeight(String issueCategory) {
        if (issueCategory == null) return 2;
        switch (issueCategory) {
            case "Broken Cooler": return 5;
            case "Dirty Filter": return 5;
            case "Leaking Tap": return 4;
            case "Low Pressure": return 3;
            default: return 3;
        }
    }

    private static List<String> getTopKeywords(Map<String, Integer> counts, int limit) {
        List<Map.Entry<String, Integer>> list = new ArrayList<>(counts.entrySet());
        list.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
        List<String> top = new ArrayList<>();
        for (int i = 0; i < Math.min(limit, list.size()); i++) {
            top.add(list.get(i).getKey() + " (" + list.get(i).getValue() + "x)");
        }
        return top;
    }

    private static String buildSummaryText(StationTriageSummary s, Map<String, Integer> catCounts) {
        if (catCounts.isEmpty()) {
            return String.format(Locale.ROOT,
                    "%d reports (avg %.1f★). No critical maintenance keywords detected.",
                    s.reviewCount, s.averageRating);
        }
        String primaryIssue = catCounts.entrySet().stream()
                .max(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey)
                .orElse("General issue");

        String keywords = s.topKeywords.isEmpty() ? "none" : String.join(", ", s.topKeywords);
        return String.format(Locale.ROOT,
                "%d reports (avg %.1f★). Primary issue: %s. Recurring keywords: %s.",
                s.reviewCount, s.averageRating, primaryIssue, keywords);
    }
}
