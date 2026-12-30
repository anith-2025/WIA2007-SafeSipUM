package com.safesip.um.fragments

import org.junit.Assert.assertEquals
import org.junit.Test

class StationIssueTest {
    @Test fun offlineTakesPriority() {
        assertEquals(StationIssue.OFFLINE, stationIssue(false, true, true))
    }

    @Test fun onlineTimeoutShowsServerMessage() {
        assertEquals(StationIssue.SERVER, stationIssue(true, true, false))
    }

    @Test fun accessFailureIsNotAnOutage() {
        assertEquals(StationIssue.OTHER, stationIssue(true, false, true))
    }

    @Test fun recoveredConnectionClearsMessage() {
        assertEquals(StationIssue.NONE, stationIssue(true, false, false))
    }
}
