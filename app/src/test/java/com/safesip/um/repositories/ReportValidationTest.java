
package com.safesip.um.repositories;

import org.junit.Test;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

public class ReportValidationTest {

    @Test
    public void validReportIsAccepted() {
        assertNull(
                ReportRepository.validateReportInput(
                        "ST-01",
                        "Dirty Filter",
                        2,
                        "Water has an unusual taste.",
                        ""
                )
        );
    }

    @Test
    public void emptyStationIdIsRejected() {
        assertNotNull(
                ReportRepository.validateReportInput(
                        "",
                        "Low Pressure",
                        3,
                        "",
                        ""
                )
        );
    }

    @Test
    public void invalidStationPathIsRejected() {
        assertNotNull(
                ReportRepository.validateReportInput(
                        "stations/ST-01",
                        "Low Pressure",
                        3,
                        "",
                        ""
                )
        );
    }

    @Test
    public void invalidCategoryIsRejected() {
        assertNotNull(
                ReportRepository.validateReportInput(
                        "ST-01",
                        "Unknown Category",
                        3,
                        "",
                        ""
                )
        );
    }

    @Test
    public void zeroRatingIsRejected() {
        assertNotNull(
                ReportRepository.validateReportInput(
                        "ST-01",
                        "Broken Cooler",
                        0,
                        "",
                        ""
                )
        );
    }

    @Test
    public void ratingAboveFiveIsRejected() {
        assertNotNull(
                ReportRepository.validateReportInput(
                        "ST-01",
                        "Broken Cooler",
                        6,
                        "",
                        ""
                )
        );
    }

    @Test
    public void invalidNumericRatingIsRejected() {
        assertNotNull(
                ReportRepository.validateReportInput(
                        "ST-01",
                        "Broken Cooler",
                        Double.NaN,
                        "",
                        ""
                )
        );
    }

    @Test
    public void minimumRatingIsAccepted() {
        assertNull(
                ReportRepository.validateReportInput(
                        "ST-01",
                        "Leaking Tap",
                        1,
                        "",
                        ""
                )
        );
    }

    @Test
    public void maximumRatingIsAccepted() {
        assertNull(
                ReportRepository.validateReportInput(
                        "ST-01",
                        "Leaking Tap",
                        5,
                        "",
                        ""
                )
        );
    }

    @Test
    public void emptyOptionalFieldsAreAccepted() {
        assertNull(
                ReportRepository.validateReportInput(
                        "ST-01",
                        "Low Pressure",
                        3,
                        null,
                        null
                )
        );
    }

    @Test
    public void maximumFeedbackLengthIsAccepted() {

        String feedback = createFeedback(2000);

        assertNull(
                ReportRepository.validateReportInput(
                        "ST-01",
                        "Dirty Filter",
                        2,
                        feedback,
                        ""
                )
        );
    }

    @Test
    public void excessiveFeedbackLengthIsRejected() {

        String feedback = createFeedback(2001);

        assertNotNull(
                ReportRepository.validateReportInput(
                        "ST-01",
                        "Dirty Filter",
                        2,
                        feedback,
                        ""
                )
        );
    }

    @Test
    public void localPhotoPathIsRejected() {
        assertNotNull(
                ReportRepository.validateReportInput(
                        "ST-01",
                        "Dirty Filter",
                        2,
                        "",
                        "content://media/photo/123"
                )
        );
    }

    @Test
    public void httpsPhotoUrlIsAccepted() {
        assertNull(
                ReportRepository.validateReportInput(
                        "ST-01",
                        "Dirty Filter",
                        2,
                        "",
                        "https://example.com/photo.jpg"
                )
        );
    }
    @Test
    public void malformedStationIdsAreRejected() {

        String[] invalidIds = {
                null,
                " ST-01",
                "ST-01 ",
                ".",
                "..",
                "__reserved__",
                createFeedback(151)
        };

        for (String stationId : invalidIds) {

            assertNotNull(
                    ReportRepository.validateReportInput(
                            stationId,
                            "Dirty Filter",
                            2,
                            "",
                            ""
                    )
            );
        }
    }

    @Test
    public void incompleteHttpsPhotoUrlIsRejected() {

        assertNotNull(
                ReportRepository.validateReportInput(
                        "ST-01",
                        "Dirty Filter",
                        2,
                        "",
                        "https://"
                )
        );
    }
    private String createFeedback(int length) {

        StringBuilder builder = new StringBuilder();

        for (int i = 0; i < length; i++) {
            builder.append("a");
        }

        return builder.toString();
    }
}
