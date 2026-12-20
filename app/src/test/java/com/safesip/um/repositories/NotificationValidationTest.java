package com.safesip.um.repositories;

import org.junit.Test;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

public class NotificationValidationTest {

    @Test
    public void validInProgressNotificationIsAccepted() {
        assertNull(
                NotificationRepository.validateNotificationInput(
                        "ST-01",
                        "Low Pressure",
                        "Maintenance team is investigating.",
                        "In Progress"
                )
        );
    }

    @Test
    public void validRepairedNotificationIsAccepted() {
        assertNull(
                NotificationRepository.validateNotificationInput(
                        "ST-02",
                        "Filter Replacement",
                        "The filter has been replaced.",
                        "Repaired"
                )
        );
    }

    @Test
    public void emptyStationIdIsRejected() {
        assertNotNull(
                NotificationRepository.validateNotificationInput(
                        "",
                        "Maintenance",
                        "Maintenance is ongoing.",
                        "In Progress"
                )
        );
    }

    @Test
    public void nullStationIdIsRejected() {
        assertNotNull(
                NotificationRepository.validateNotificationInput(
                        null,
                        "Maintenance",
                        "Maintenance is ongoing.",
                        "In Progress"
                )
        );
    }

    @Test
    public void invalidStationPathIsRejected() {
        assertNotNull(
                NotificationRepository.validateNotificationInput(
                        "stations/ST-01",
                        "Maintenance",
                        "Maintenance is ongoing.",
                        "In Progress"
                )
        );
    }

    @Test
    public void reservedStationIdIsRejected() {
        assertNotNull(
                NotificationRepository.validateNotificationInput(
                        "..",
                        "Maintenance",
                        "Maintenance is ongoing.",
                        "In Progress"
                )
        );
    }

    @Test
    public void excessiveStationIdLengthIsRejected() {
        assertNotNull(
                NotificationRepository.validateNotificationInput(
                        createText(151),
                        "Maintenance",
                        "Maintenance is ongoing.",
                        "In Progress"
                )
        );
    }

    @Test
    public void emptyTitleIsRejected() {
        assertNotNull(
                NotificationRepository.validateNotificationInput(
                        "ST-01",
                        "",
                        "Maintenance is ongoing.",
                        "In Progress"
                )
        );
    }

    @Test
    public void whitespaceOnlyTitleIsRejected() {
        assertNotNull(
                NotificationRepository.validateNotificationInput(
                        "ST-01",
                        "   ",
                        "Maintenance is ongoing.",
                        "In Progress"
                )
        );
    }

    @Test
    public void maximumTitleLengthIsAccepted() {
        assertNull(
                NotificationRepository.validateNotificationInput(
                        "ST-01",
                        createText(150),
                        "Maintenance is ongoing.",
                        "In Progress"
                )
        );
    }

    @Test
    public void excessiveTitleLengthIsRejected() {
        assertNotNull(
                NotificationRepository.validateNotificationInput(
                        "ST-01",
                        createText(151),
                        "Maintenance is ongoing.",
                        "In Progress"
                )
        );
    }

    @Test
    public void emptyMessageIsRejected() {
        assertNotNull(
                NotificationRepository.validateNotificationInput(
                        "ST-01",
                        "Maintenance",
                        "",
                        "In Progress"
                )
        );
    }

    @Test
    public void whitespaceOnlyMessageIsRejected() {
        assertNotNull(
                NotificationRepository.validateNotificationInput(
                        "ST-01",
                        "Maintenance",
                        "   ",
                        "In Progress"
                )
        );
    }

    @Test
    public void maximumMessageLengthIsAccepted() {
        assertNull(
                NotificationRepository.validateNotificationInput(
                        "ST-01",
                        "Maintenance",
                        createText(2000),
                        "In Progress"
                )
        );
    }

    @Test
    public void excessiveMessageLengthIsRejected() {
        assertNotNull(
                NotificationRepository.validateNotificationInput(
                        "ST-01",
                        "Maintenance",
                        createText(2001),
                        "In Progress"
                )
        );
    }

    @Test
    public void invalidStatusIsRejected() {
        assertNotNull(
                NotificationRepository.validateNotificationInput(
                        "ST-01",
                        "Maintenance",
                        "Maintenance is ongoing.",
                        "Unknown Status"
                )
        );
    }

    @Test
    public void nullStatusIsRejected() {
        assertNotNull(
                NotificationRepository.validateNotificationInput(
                        "ST-01",
                        "Maintenance",
                        "Maintenance is ongoing.",
                        null
                )
        );
    }

    @Test
    public void reportStatusIsRejectedAsNotificationStatus() {
        assertNotNull(
                NotificationRepository.validateNotificationInput(
                        "ST-01",
                        "Maintenance",
                        "Maintenance is ongoing.",
                        "Pending"
                )
        );
    }

    private String createText(int length) {
        StringBuilder text = new StringBuilder();

        for (int i = 0; i < length; i++) {
            text.append("a");
        }

        return text.toString();
    }
}
