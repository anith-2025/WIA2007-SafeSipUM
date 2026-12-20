package com.safesip.um.repositories;

import com.safesip.um.models.MaintenanceNotification;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class ReportAssociationTest {

    // --------------------------------------------------
    // VALID REPORT ASSOCIATIONS
    // --------------------------------------------------

    @Test
    public void emptyReportListIsAccepted() {
        assertNull(
                NotificationRepository.validateReportIds(
                        Collections.emptyList()
                )
        );
    }

    @Test
    public void singleReportIdIsAccepted() {
        assertNull(
                NotificationRepository.validateReportIds(
                        Collections.singletonList("REPORT-A")
                )
        );
    }

    @Test
    public void multipleUniqueReportIdsAreAccepted() {
        assertNull(
                NotificationRepository.validateReportIds(
                        Arrays.asList(
                                "REPORT-A",
                                "REPORT-B",
                                "REPORT-C"
                        )
                )
        );
    }

    @Test
    public void maximumTenReportIdsAreAccepted() {
        assertNull(
                NotificationRepository.validateReportIds(
                        createReportIds(10)
                )
        );
    }

    @Test
    public void maximumReportIdLengthIsAccepted() {
        assertNull(
                NotificationRepository.validateReportIds(
                        Collections.singletonList(createText(150))
                )
        );
    }

    // --------------------------------------------------
    // INVALID REPORT ASSOCIATIONS
    // --------------------------------------------------

    @Test
    public void nullReportListIsRejected() {
        assertNotNull(
                NotificationRepository.validateReportIds(null)
        );
    }

    @Test
    public void elevenReportIdsAreRejected() {
        assertNotNull(
                NotificationRepository.validateReportIds(
                        createReportIds(11)
                )
        );
    }

    @Test
    public void duplicateReportIdsAreRejected() {
        assertNotNull(
                NotificationRepository.validateReportIds(
                        Arrays.asList(
                                "REPORT-A",
                                "REPORT-A"
                        )
                )
        );
    }

    @Test
    public void nullReportIdIsRejected() {
        assertNotNull(
                NotificationRepository.validateReportIds(
                        Collections.singletonList(null)
                )
        );
    }

    @Test
    public void emptyReportIdIsRejected() {
        assertNotNull(
                NotificationRepository.validateReportIds(
                        Collections.singletonList("")
                )
        );
    }

    @Test
    public void whitespaceOnlyReportIdIsRejected() {
        assertNotNull(
                NotificationRepository.validateReportIds(
                        Collections.singletonList("   ")
                )
        );
    }

    @Test
    public void reportIdWithSurroundingSpacesIsRejected() {
        assertNotNull(
                NotificationRepository.validateReportIds(
                        Collections.singletonList(" REPORT-A ")
                )
        );
    }

    @Test
    public void reportDocumentPathIsRejected() {
        assertNotNull(
                NotificationRepository.validateReportIds(
                        Collections.singletonList("reports/REPORT-A")
                )
        );
    }

    @Test
    public void singleDotReportIdIsRejected() {
        assertNotNull(
                NotificationRepository.validateReportIds(
                        Collections.singletonList(".")
                )
        );
    }

    @Test
    public void doubleDotReportIdIsRejected() {
        assertNotNull(
                NotificationRepository.validateReportIds(
                        Collections.singletonList("..")
                )
        );
    }

    @Test
    public void reservedReportIdIsRejected() {
        assertNotNull(
                NotificationRepository.validateReportIds(
                        Collections.singletonList("__reserved__")
                )
        );
    }

    @Test
    public void excessiveReportIdLengthIsRejected() {
        assertNotNull(
                NotificationRepository.validateReportIds(
                        Collections.singletonList(createText(151))
                )
        );
    }

    // --------------------------------------------------
    // COMBINED NOTIFICATION VALIDATION
    // --------------------------------------------------

    @Test
    public void validGeneralAdvisoryIsAccepted() {
        assertNull(
                NotificationRepository.validateNotificationInput(
                        "ST-01",
                        "Scheduled Maintenance",
                        "Routine station inspection.",
                        "In Progress",
                        Collections.emptyList()
                )
        );
    }

    @Test
    public void validReportLinkedAdvisoryIsAccepted() {
        assertNull(
                NotificationRepository.validateNotificationInput(
                        "ST-01",
                        "Filter Maintenance",
                        "Maintenance team is replacing the filter.",
                        "In Progress",
                        Arrays.asList("REPORT-A", "REPORT-B")
                )
        );
    }

    @Test
    public void invalidNotificationWithValidReportsIsRejected() {
        assertNotNull(
                NotificationRepository.validateNotificationInput(
                        "ST-01",
                        "",
                        "Maintenance is ongoing.",
                        "In Progress",
                        Collections.singletonList("REPORT-A")
                )
        );
    }

    @Test
    public void validNotificationWithInvalidReportsIsRejected() {
        assertNotNull(
                NotificationRepository.validateNotificationInput(
                        "ST-01",
                        "Maintenance",
                        "Maintenance is ongoing.",
                        "In Progress",
                        Arrays.asList("REPORT-A", "REPORT-A")
                )
        );
    }

    // --------------------------------------------------
    // MAINTENANCE NOTIFICATION MODEL
    // --------------------------------------------------

    @Test
    public void defaultConstructorHasNoAssociatedReports() {
        MaintenanceNotification notification =
                new MaintenanceNotification();

        assertTrue(notification.getReportIds().isEmpty());
        assertFalse(notification.hasAssociatedReports());
    }

    @Test
    public void originalConstructorRemainsCompatible() {
        MaintenanceNotification notification =
                new MaintenanceNotification(
                        "NOTIFICATION-A",
                        "ST-01",
                        "Scheduled Maintenance",
                        "Routine inspection.",
                        "In Progress",
                        null
                );

        assertTrue(notification.getReportIds().isEmpty());
        assertFalse(notification.hasAssociatedReports());
    }

    @Test
    public void reportLinkedNotificationPreservesReportIds() {
        List<String> reportIds =
                Arrays.asList("REPORT-A", "REPORT-B");

        MaintenanceNotification notification =
                createNotification(reportIds);

        assertEquals(reportIds, notification.getReportIds());
        assertTrue(notification.hasAssociatedReports());
    }

    @Test
    public void modifyingOriginalListDoesNotChangeNotification() {
        List<String> reportIds = new ArrayList<>();

        reportIds.add("REPORT-A");

        MaintenanceNotification notification =
                createNotification(reportIds);

        reportIds.add("REPORT-B");

        assertEquals(
                Collections.singletonList("REPORT-A"),
                notification.getReportIds()
        );
    }

    @Test(expected = UnsupportedOperationException.class)
    public void returnedReportListCannotBeModified() {
        MaintenanceNotification notification =
                createNotification(
                        Collections.singletonList("REPORT-A")
                );

        notification.getReportIds().add("REPORT-B");
    }

    // --------------------------------------------------
    // TEST HELPERS
    // --------------------------------------------------

    private MaintenanceNotification createNotification(
            List<String> reportIds
    ) {
        return new MaintenanceNotification(
                "NOTIFICATION-A",
                "ST-01",
                "Filter Maintenance",
                "Maintenance is ongoing.",
                "In Progress",
                null,
                reportIds
        );
    }

    private List<String> createReportIds(int count) {
        List<String> reportIds = new ArrayList<>();

        for (int i = 1; i <= count; i++) {
            reportIds.add("REPORT-" + i);
        }

        return reportIds;
    }

    private String createText(int length) {
        StringBuilder text = new StringBuilder();

        for (int i = 0; i < length; i++) {
            text.append("a");
        }

        return text.toString();
    }
}
