# SafeSip UM | Member 6 frontend implementation

**Author** AmmarRusydi99 · **Branch** `feat/member6-performance-testing` · **Module** Campus map

[Implementation commit](https://github.com/anith-2025/WIA2007-SafeSipUM/commit/30b4ec0) · [Test commit](https://github.com/anith-2025/WIA2007-SafeSipUM/commit/d8b9984) · [Test results](MEMBER6_TESTING_SUMMARY.md)

## What users see

| Condition | Behaviour | Recovery |
|---|---|---|
| No validated connection | Saved stations remain visible when available. The map labels stale data and disables quick reporting. With no stations, the central message offers Retry. | Restoring connectivity restarts the station listener. A fresh snapshot restores live reporting. |
| Location access denied | A dialog explains that station browsing is still available. | Continue without location, or open Android settings and grant access. |
| No fresh station data after 10 seconds, or Firestore unavailable or deadline exceeded | The map reports that live station updates are unavailable. Cached stations remain labelled when present. | Retry starts a new subscription. A fresh response clears the warning. |
| Other listener failure | The map displays a general synchronization failure. | Retry without treating every error as a server outage. |

## Code changes

All source paths below are relative to `app/src/main`.

| File | Change |
|---|---|
| [AndroidManifest.xml](../app/src/main/AndroidManifest.xml) | Adds network state access. |
| [MapFragment.kt](../app/src/main/java/com/safesip/um/fragments/MapFragment.kt) | Observes the default network, controls the timeout and Retry, requests approximate location on demand, and updates the map after returning from settings. |
| [StationIssue.kt](../app/src/main/java/com/safesip/um/fragments/StationIssue.kt) | Classifies offline, server, other and healthy states in priority order. |
| [StationRepository.kt](../app/src/main/java/com/safesip/um/repositories/StationRepository.kt) | Exposes an optional callback for Firestore UNAVAILABLE and DEADLINE_EXCEEDED errors. |
| [fragment_map.xml](../app/src/main/res/layout/fragment_map.xml) | Adds a location action and an accessible status notice above the map. |
| [strings.xml](../app/src/main/res/values/strings.xml) | Provides dialog, timeout, offline and recovery text. |

## Lifecycle and limitations

The fragment registers a connectivity callback while started and removes it when stopped. Restarting the Firestore listener removes the previous registration and invalidates stale callbacks. A fresh snapshot clears the timeout. The location dialog is dismissed when the view is destroyed.

A validated network does not guarantee that Firestore is reachable. A slow response can also trigger the 10-second warning. This threshold controls error feedback and is separate from the 3-second map performance target. The change does not modify Firestore rules or production data.
