# SafeSip UM | Member 6 frontend testing summary

**Test date** 31 December 2026 (Malaysia) · **Environment** Android Studio, Medium Phone API 37.0 emulator, debug build

**Scope** Seven manual map scenarios and one automated classification suite. The operator reported successful recovery without tapping Retry. The location scenarios rely on operator confirmation. The timeout was simulated locally. These results do not establish application performance under concurrent load.

## Manual checks

| ID | Action | Observed result | Status and evidence |
|---|---|---|---|
| EH01 | Disconnect after loading the map. | Offline notice appeared with a retry option. | Pass · A |
| EH02 | Restore connectivity without tapping Retry. | The display changed from 18 Cached to 18 Stations Live. The notice disappeared and reporting became available. | Pass · A, B and operator confirmation of no tap |
| EH03 | Request location and deny access. | Permission denial was handled by the location dialog. | Pass · operator confirmation only |
| EH04 | Choose Continue without location and browse the map. | Manual browsing remained available. | Pass · operator confirmation only |
| EH05 | Suppress the first listener registration in a temporary local build while leaving the timeout active. | The map showed Server unreachable and Retry. No station was selected. | Pass · C, simulated timeout |
| EH06 | Tap Retry after the simulated timeout. | The warning cleared. The map showed 18 live stations and enabled reporting for FSKTM Block A. | Pass · D |
| EH07 | Inspect saved stations while offline. | The map showed 18 cached stations, markers and Faculty of Science details. Reporting was disabled. | Pass · A |

## EH08 · Unit tests

[Gradle JUnit XML](testing/member6/frontend/StationIssueTest.xml) · [Test source](../app/src/test/java/com/safesip/um/fragments/StationIssueTest.kt)

Gradle recorded **4 passed, 0 failed, 0 errors, 0 skipped** for the selected suite. The attached XML omits the local hostname.

| Test | Behaviour | Result |
|---|---|---|
| offlineTakesPriority | Offline takes precedence over other error flags. | Pass |
| onlineTimeoutShowsServerMessage | A timeout with connectivity selects the server state. | Pass |
| accessFailureIsNotAnOutage | A generic failure remains distinct from a server outage. | Pass |
| recoveredConnectionClearsMessage | No active flags select the healthy state. | Pass |

Run from the repository root in Windows PowerShell.

~~~powershell
.\gradlew.bat testDebugUnitTest --tests "com.safesip.um.fragments.StationIssueTest"
~~~

## Evidence index

The screenshots were reviewed separately. These are the suggested filenames for the team's evidence folder.

| Reference | Filename | Visible evidence |
|---|---|---|
| A | EH01_Offline_Cached_Data.webp | Offline banner, 18 Cached, ST-05 and disabled report button |
| B | EH02_Internet_Recovery.webp | 18 Stations Live, ST-05 and active report button |
| C | EH05_Server_Unreachable.webp | Server unreachable dialog and Retry |
| D | EH06_Server_Recovery.webp | 18 Stations Live, FSKTM Block A and active report button |

The operator confirmed the temporary timeout simulation was removed. Git showed a clean working tree at d8b9984. A real backend outage was not induced. The unit suite checks classification only. Device permission flows, screen rendering and network transitions were evaluated manually.
