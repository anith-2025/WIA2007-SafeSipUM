package com.safesip.um.utils;

import com.safesip.um.models.Review;
import com.safesip.um.models.StationTriageSummary;
import com.safesip.um.repositories.MaintenanceRepository;
import com.safesip.um.repositories.ReportRepository;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class MaintenanceNLPEngineTest {

    @Test
    public void testPrioritizeAndSkipResolvedReports() {
        List<Review> mockReviews = Arrays.asList(
                new Review("r1", "station_fsktm", "FSKTM Block A", "Broken Cooler", "Completely dead, no water", 1.0, ReportRepository.STATUS_PENDING, null),
                new Review("r2", "station_fsktm", "FSKTM Block A", "Leaking Tap", "Water dripping on floor", 3.0, ReportRepository.STATUS_PENDING, null),
                new Review("r3", "station_fsktm", "FSKTM Block A", "Dirty Filter", "Water tastes metallic and rusty", 2.0, ReportRepository.STATUS_RESOLVED, null)
        );

        List<StationTriageSummary> summaries = MaintenanceNLPEngine.analyzeAndPrioritize(mockReviews, Collections.emptyMap());

        assertEquals(1, summaries.size());
        StationTriageSummary summary = summaries.get(0);

        // Resolved report r3 should be skipped, leaving reviewCount = 2
        assertEquals(2, summary.reviewCount);
        assertTrue(summary.allReportIds.contains("r1"));
        assertTrue(summary.allReportIds.contains("r2"));
    }

    @Test
    public void testEnforceMaxReportsPerOperationCap() {
        // Create 5 pending unlinked reports for the same station
        List<Review> mockReviews = Arrays.asList(
                new Review("r1", "station_lib", "Main Library", "Broken Cooler", "Not working", 1.0, ReportRepository.STATUS_PENDING, null),
                new Review("r2", "station_lib", "Main Library", "Broken Cooler", "Broken completely", 1.0, ReportRepository.STATUS_PENDING, null),
                new Review("r3", "station_lib", "Main Library", "Dirty Filter", "Bad taste", 2.0, ReportRepository.STATUS_PENDING, null),
                new Review("r4", "station_lib", "Main Library", "Low Pressure", "Slow flow", 3.0, ReportRepository.STATUS_PENDING, null),
                new Review("r5", "station_lib", "Main Library", "Leaking Tap", "Leaking", 3.0, ReportRepository.STATUS_PENDING, null)
        );

        List<StationTriageSummary> summaries = MaintenanceNLPEngine.analyzeAndPrioritize(mockReviews, Collections.emptyMap());

        assertEquals(1, summaries.size());
        StationTriageSummary summary = summaries.get(0);

        assertEquals(5, summary.eligiblePendingCount);
        // Enforce MAX_REPORTS_PER_OPERATION safeguard (3)
        assertTrue(summary.selectedReportIds.size() <= MaintenanceRepository.MAX_REPORTS_PER_OPERATION);
        assertEquals(3, summary.selectedReportIds.size());
    }
}
