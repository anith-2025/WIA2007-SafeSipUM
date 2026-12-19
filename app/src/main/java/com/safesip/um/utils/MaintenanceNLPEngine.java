package com.safesip.um.utils;
import com.safesip.um.models.Review;
import com.safesip.um.models.StationTriageSummary;
import java.util.*;

public class MaintenanceNLPEngine {

    // Exact 4 categories from your Google Form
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

    public static List<StationTriageSummary> analyzeAndPrioritize(List<Review> reviews) {
        // Group reviews by stationId
        Map<String, List<Review>> byStation = new LinkedHashMap<>();
        for (Review r : reviews) {
            byStation.computeIfAbsent(r.stationId, k -> new ArrayList<>()).add(r);
        }

        List<StationTriageSummary> results = new ArrayList<>();

        for (Map.Entry<String, List<Review>> entry : byStation.entrySet()) {
            List<Review> stationReviews = entry.getValue();
            StationTriageSummary summary = new StationTriageSummary();
            summary.stationId = entry.getKey();
            summary.location = stationReviews.get(0).location;
            summary.reviewCount = stationReviews.size();

            Map<String, Integer> categoryCounts = new LinkedHashMap<>();
            Map<String, Integer> keywordCounts = new HashMap<>();
            float ratingSum = 0f;
            int score = 0;

            for (Review r : stationReviews) {
                ratingSum += r.rating;
                String text = r.reviewText == null ? "" : r.reviewText.toLowerCase(Locale.ROOT);

                // 1. Categorize & count recurring keywords
                for (Map.Entry<String, List<String>> catEntry : CATEGORY_KEYWORDS.entrySet()) {
                    String category = catEntry.getKey();
                    for (String kw : catEntry.getValue()) {
                        if (text.contains(kw)) {
                            categoryCounts.merge(category, 1, Integer::sum);
                            keywordCounts.merge(kw, 1, Integer::sum);
                            score += getCategoryWeight(category);
                            break; // Count each category once per review
                        }
                    }
                }

                // 2. Factor in rating & user-selected priority (1 = Highest, 4 = Lowest)
                if (r.rating <= 2.0f) score += 2;
                if (r.userPriority > 0) score += (5 - r.userPriority) * 2;
            }

            summary.averageRating = ratingSum / stationReviews.size();
            summary.priorityScore = score;
            summary.severityTag = score >= 12 ? "HIGH" : (score >= 6 ? "MEDIUM" : "LOW");

            // Top categories & recurring keywords
            summary.categories = new ArrayList<>(categoryCounts.keySet());
            summary.topKeywords = getTopKeywords(keywordCounts, 3);

            // 3. Build natural-language AI summary
            summary.aiSummary = buildSummaryText(summary, categoryCounts);
            results.add(summary);
        }

        // Sort highest priority first
        results.sort((a, b) -> Integer.compare(b.priorityScore, a.priorityScore));
        return results;
    }

    private static int getCategoryWeight(String category) {
        // Adjust these weights to match your Google Form survey ranking results
        switch (category) {
            case CAT_CONTAMINATED: return 5;
            case CAT_OUT_OF_ORDER: return 4;
            case CAT_LEAKING:      return 3;
            case CAT_LOW_PRESSURE: return 2;
            default:               return 1;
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
                    "%d reviews (avg %.1f★). No critical maintenance keywords detected.",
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