package com.safesip.um.repositories;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

public class MaintenanceValidationTest {

    private static final String VALID_STATION_ID = "ST-01";

    private static final String VALID_NOTIFICATION_ID =
            "NOTIFICATION-A";

    private static final String VALID_TITLE =
            "Filter Maintenance";

    private static final String VALID_MESSAGE =
            "The facilities team is replacing the water filter.";

    private static final String VALID_START_STATUS =
            MaintenanceRepository.STATION_OUT_OF_ORDER;

    private static final List<String> VALID_REPORT_IDS =
            Collections.singletonList("REPORT-A");

    // --------------------------------------------------
    // VALID MAINTENANCE INITIATION
    // --------------------------------------------------

    @Test
    public void singleReportMaintenanceIsAccepted() {

        assertNull(validateStart(VALID_REPORT_IDS));
    }

    @Test
    public void twoReportMaintenanceIsAccepted() {

        assertNull(validateStart(
                Arrays.asList("REPORT-A", "REPORT-B")
        ));
    }

    @Test
    public void maximumThreeReportsAreAccepted() {

        assertNull(validateStart(
                Arrays.asList(
                        "REPORT-A",
                        "REPORT-B",
                        "REPORT-C"
                )
        ));
    }

    @Test
    public void lowPressureInitiationIsAccepted() {

        assertNull(
                MaintenanceRepository.validateMaintenanceInput(
                        VALID_STATION_ID,
                        VALID_REPORT_IDS,
                        VALID_TITLE,
                        VALID_MESSAGE,
                        MaintenanceRepository.STATION_LOW_PRESSURE
                )
        );
    }

    // --------------------------------------------------
    // INVALID REPORT SELECTIONS
    // --------------------------------------------------

    @Test
    public void nullReportListIsRejected() {

        assertNotNull(validateStart(null));
    }

    @Test
    public void emptyReportListIsRejected() {

        assertNotNull(validateStart(
                Collections.emptyList()
        ));
    }

    @Test
    public void fourReportsAreRejected() {

        assertNotNull(validateStart(
                Arrays.asList(
                        "REPORT-A",
                        "REPORT-B",
                        "REPORT-C",
                        "REPORT-D"
                )
        ));
    }

    @Test
    public void duplicateReportIdsAreRejected() {

        assertNotNull(validateStart(
                Arrays.asList("REPORT-A", "REPORT-A")
        ));
    }

    @Test
    public void nullReportIdIsRejected() {

        assertNotNull(validateStart(
                Collections.singletonList(null)
        ));
    }

    @Test
    public void emptyReportIdIsRejected() {

        assertNotNull(validateStart(
                Collections.singletonList("")
        ));
    }

    @Test
    public void whitespaceReportIdIsRejected() {

        assertNotNull(validateStart(
                Collections.singletonList("   ")
        ));
    }

    @Test
    public void reportDocumentPathIsRejected() {

        assertNotNull(validateStart(
                Collections.singletonList("reports/REPORT-A")
        ));
    }

    @Test
    public void reportIdWithSurroundingSpacesIsRejected() {

        assertNotNull(validateStart(
                Collections.singletonList(" REPORT-A ")
        ));
    }

    // --------------------------------------------------
    // INVALID STATION IDS
    // --------------------------------------------------

    @Test
    public void nullStationIdIsRejected() {

        assertNotNull(validateStation(null));
    }

    @Test
    public void emptyStationIdIsRejected() {

        assertNotNull(validateStation(""));
    }

    @Test
    public void stationDocumentPathIsRejected() {

        assertNotNull(validateStation("stations/ST-01"));
    }

    @Test
    public void stationIdWithSurroundingSpacesIsRejected() {

        assertNotNull(validateStation(" ST-01 "));
    }

    // --------------------------------------------------
    // INVALID NOTIFICATION CONTENT
    // --------------------------------------------------

    @Test
    public void emptyMaintenanceTitleIsRejected() {

        assertNotNull(validateContent(
                "",
                VALID_MESSAGE
        ));
    }

    @Test
    public void excessiveMaintenanceTitleIsRejected() {

        assertNotNull(validateContent(
                createText(151),
                VALID_MESSAGE
        ));
    }

    @Test
    public void emptyMaintenanceMessageIsRejected() {

        assertNotNull(validateContent(
                VALID_TITLE,
                ""
        ));
    }

    @Test
    public void excessiveMaintenanceMessageIsRejected() {

        assertNotNull(validateContent(
                VALID_TITLE,
                createText(2001)
        ));
    }

    // --------------------------------------------------
    // INVALID INITIATION STATION CONDITIONS
    // --------------------------------------------------

    @Test
    public void workingStatusAtInitiationIsRejected() {

        assertNotNull(validateStartStatus(
                MaintenanceRepository.STATION_WORKING
        ));
    }

    @Test
    public void unknownInitiationStatusIsRejected() {

        assertNotNull(validateStartStatus("Under Maintenance"));
    }

    @Test
    public void nullInitiationStatusIsRejected() {

        assertNotNull(validateStartStatus(null));
    }

    // --------------------------------------------------
    // VALID MAINTENANCE COMPLETION
    // --------------------------------------------------

    @Test
    public void completionWithWorkingStationIsAccepted() {

        assertNull(validateCompletion(
                VALID_NOTIFICATION_ID,
                MaintenanceRepository.STATION_WORKING
        ));
    }

    @Test
    public void completionWithLowPressureStationIsAccepted() {

        assertNull(validateCompletion(
                VALID_NOTIFICATION_ID,
                MaintenanceRepository.STATION_LOW_PRESSURE
        ));
    }

    @Test
    public void completionWithOutOfOrderStationIsAccepted() {

        assertNull(validateCompletion(
                VALID_NOTIFICATION_ID,
                MaintenanceRepository.STATION_OUT_OF_ORDER
        ));
    }

    // --------------------------------------------------
    // INVALID MAINTENANCE COMPLETION
    // --------------------------------------------------

    @Test
    public void nullCompletionNotificationIdIsRejected() {

        assertNotNull(validateCompletion(
                null,
                MaintenanceRepository.STATION_WORKING
        ));
    }

    @Test
    public void emptyCompletionNotificationIdIsRejected() {

        assertNotNull(validateCompletion(
                "",
                MaintenanceRepository.STATION_WORKING
        ));
    }

    @Test
    public void notificationDocumentPathIsRejected() {

        assertNotNull(validateCompletion(
                "notifications/NOTIFICATION-A",
                MaintenanceRepository.STATION_WORKING
        ));
    }

    @Test
    public void unknownCompletionStatusIsRejected() {

        assertNotNull(validateCompletion(
                VALID_NOTIFICATION_ID,
                "Repaired"
        ));
    }

    @Test
    public void nullCompletionStatusIsRejected() {

        assertNotNull(validateCompletion(
                VALID_NOTIFICATION_ID,
                null
        ));
    }

    // --------------------------------------------------
    // TEST HELPERS
    // --------------------------------------------------

    private String validateStart(List<String> reportIds) {

        return MaintenanceRepository.validateMaintenanceInput(
                VALID_STATION_ID,
                reportIds,
                VALID_TITLE,
                VALID_MESSAGE,
                VALID_START_STATUS
        );
    }

    private String validateStation(String stationId) {

        return MaintenanceRepository.validateMaintenanceInput(
                stationId,
                VALID_REPORT_IDS,
                VALID_TITLE,
                VALID_MESSAGE,
                VALID_START_STATUS
        );
    }

    private String validateContent(
            String title,
            String message
    ) {
        return MaintenanceRepository.validateMaintenanceInput(
                VALID_STATION_ID,
                VALID_REPORT_IDS,
                title,
                message,
                VALID_START_STATUS
        );
    }

    private String validateStartStatus(String stationStatus) {

        return MaintenanceRepository.validateMaintenanceInput(
                VALID_STATION_ID,
                VALID_REPORT_IDS,
                VALID_TITLE,
                VALID_MESSAGE,
                stationStatus
        );
    }

    private String validateCompletion(
            String notificationId,
            String stationStatus
    ) {
        return MaintenanceRepository.validateCompletionInput(
                notificationId,
                stationStatus
        );
    }

    private String createText(int length) {

        StringBuilder text = new StringBuilder();

        for (int index = 0; index < length; index++) {
            text.append("a");
        }

        return text.toString();
    }
}
