package com.safesip.um.fragments

internal enum class StationIssue { OFFLINE, SERVER, OTHER, NONE }

internal fun stationIssue(online: Boolean, unavailable: Boolean, failed: Boolean) = when {
    !online -> StationIssue.OFFLINE
    unavailable -> StationIssue.SERVER
    failed -> StationIssue.OTHER
    else -> StationIssue.NONE
}
