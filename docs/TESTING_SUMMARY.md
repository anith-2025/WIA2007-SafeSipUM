# SafeSip UM — Backend Testing Summary

## 1. Testing Objectives

Backend testing was conducted to verify:

- Authentication and role-based access control.
- Database input validation.
- User data ownership.
- Station, report and notification operations.
- Coordinated maintenance consistency.
- Protection against unauthorized database operations.
- Real-time station synchronization.
- Compatibility with the production Firebase database.

Testing was performed incrementally during development, followed by final regression and production verification.

## 2. Testing Environments

| Environment | Purpose |
|---|---|
| Android local unit tests | Repository input validation |
| Firebase Local Emulator Suite | Isolated security rules and maintenance testing |
| Production Firebase | Live database security and atomic write verification |
| Android virtual device | Application runtime and interface integration |

The emulator uses demo-safesip-um, while the production Firebase project is safesip-um.

## 3. Final Automated Testing Results

| Test Suite | Passed | Failed |
|---|---:|---:|
| Android unit tests | 98 | 0 |
| Firestore emulator smoke tests | 8 | 0 |
| Firestore baseline regression | 36 | 0 |
| Coordinated maintenance regression | 82 | 0 |
| Production maintenance verification | 6 | 0 |
| Total | 230 | 0 |

All tests in the final listed suites passed.

The total excludes repeated historical test executions and earlier development-stage test results.

These results represent Member 2's completed backend verification before the combined Member 2 and Member 4 corrections.

Member 4 subsequently verified 146 current Firestore rules test cases, including 20 dedicated report photo tests.

The 126 existing Firestore smoke, baseline and maintenance tests overlap with Member 2's results. Therefore, the individual testing totals must not be added together as independent test cases.

## 4. Android Unit Testing

| Test Class | Passed |
|---|---:|
| ExampleUnitTest | 1 |
| MaintenanceValidationTest | 32 |
| NotificationValidationTest | 18 |
| ReportAssociationTest | 26 |
| ReportValidationTest | 16 |
| StationFilterTest | 5 |
| Total | 98 |

Unit testing covered input validation, report associations, notification validation, maintenance constraints and station filtering.

The Android application also compiled successfully and generated a debug APK.

## 5. Firestore Emulator Testing

The final emulator regression contained 126 tests.

### 5.1 Smoke Testing

Eight tests verified basic emulator connectivity and security rules behaviour.

### 5.2 Baseline Regression

Thirty-six tests verified standard authentication, user profile, station, report and notification permissions.

### 5.3 Coordinated Maintenance Testing

Eighty-two tests covered valid and invalid maintenance operations, including:

- Maintenance initiation and completion.
- One, two and three associated reports.
- Unauthorized maintenance requests.
- Invalid station and report identifiers.
- Duplicate report associations.
- Cross-station report associations.
- Missing station and report documents.
- Invalid maintenance statuses.
- Incomplete atomic updates.
- Conflicting maintenance operations.
- Concurrent maintenance requests.
- Protection of active maintenance associations.
- Protection of historical maintenance records.
- Inconsistent database state rejection.
- Station deletion protection.
- General advisory station existence validation.

The emulator tests included both atomic batch operations and JavaScript Firestore transaction implementations that model the Android repository's maintenance workflow.

The emulator database was cleared after testing.

## 6. Production Maintenance Verification

Production verification was performed on 20 December 2026 using the actual safesip-um Firebase project.

Run ID: 8eae0935d979

| Test ID | Description | Expected HTTP Status | Result |
|---|---|---:|---|
| PM01 | Student maintenance initiation rejected | 403 | PASS |
| PM02 | Administrator initiates maintenance with one report | 200 | PASS |
| PM03 | Administrator completes maintenance with one report | 200 | PASS |
| PM04 | Administrator initiates maintenance with three reports | 200 | PASS |
| PM05 | Administrator completes maintenance with three reports | 200 | PASS |
| PM06 | Administrator cannot permanently delete a historical station | 403 | PASS |

All six production tests passed.

Stored station, report and notification states were independently verified after successful maintenance operations.

The production tests used authenticated Firestore REST atomic commits to verify the deployed security rules. They did not directly execute the Android MaintenanceRepository transaction implementation.

### Production Cleanup

The production verification created eight temporary documents:

- Two station documents.
- Four report documents.
- Two notification documents.

All eight documents were removed using privileged cleanup operations, and their absence was verified.

Cleanup failures: 0

Execution exit code: 0

The existing production user profiles and genuine station records were preserved during these automated tests.

## 7. Android Runtime Verification

### 7.1 Student Authentication and Profile

Verified:

- Successful student login.
- Main application navigation.
- Correct student name and email.
- Correct student/staff role display.
- Initial report counter display.
- Administrator triage button hidden from the student account.

During the original runtime verification, the campus location was confirmed in Firestore but was not displayed in the profile interface.

Campus location display was subsequently implemented during the combined integration review and successfully verified for both student and administrator accounts.

### 7.2 Station Map

| Filter | Expected Stations | Observed Stations | Result |
|---|---:|---:|---|
| All | 18 | 18 | PASS |
| Working | 12 | 12 | PASS |
| Low Pressure | 4 | 4 | PASS |
| Out of Order | 2 | 2 | PASS |

Additional checks verified station search, marker selection, station information cards and the live station indicator.

### 7.3 Administrator Authentication and Navigation

Verified:

- Student sign-out.
- Administrator login.
- Correct administrator name and email.
- Correct facilities administrator role display.
- Administrator triage button visibility.
- Successful navigation to the AI maintenance triage interface.

The triage interface currently uses sample reports. Its maintenance actions have not yet been integrated with the backend repository.

### 7.4 Real-Time Synchronization

Station: FSKTM Block A (ST-01)

The station status was temporarily changed using Firebase Console administrative access.

| Operation | Expected Android Behaviour | Result |
|---|---|---|
| Working to Low Pressure | Marker changes from green to yellow | PASS |
| Working to Low Pressure | Station information updates | PASS |
| Low Pressure to Working | Marker changes from yellow to green | PASS |
| Low Pressure to Working | Station information updates | PASS |

The application updated automatically without restarting or manually refreshing the map.

The station's original Working status was restored after verification.

This test verifies real-time synchronization rather than client-side write authorization because Firebase Console administrative edits bypass client security rules.

## 8. Security Hardening During Development

Earlier testing identified several opportunities to strengthen the backend.

The final implementation includes additional protections against:

- Inconsistent maintenance associations.
- Reports omitted from required maintenance updates.
- Incorrect station and report references.
- Independent modification of maintenance-associated records.
- Conflicting maintenance operations.
- Deletion of historical maintenance records.
- Invalid document identifiers.
- Session changes during asynchronous operations.

Historical test evidence is retained to demonstrate the iterative development and verification process.

Earlier failed tests are not included as failures in the final successful regression results.

## 9. Testing Evidence

Detailed evidence is stored under docs/testing.

Key evidence files:

- testing/maintenance-transactions/final_hardened_firestore_regression_results.txt
- testing/maintenance-transactions/production_maintenance_verification_results.txt
- testing/maintenance-transactions/maintenance_firestore_transaction_results.txt
- testing/maintenance-transactions/maintenance_concurrent_batch_results.txt
- testing/maintenance-transactions/maintenance_inconsistent_state_hardened_results.txt
- testing/maintenance-transactions/maintenance_association_protection_results.txt
- testing/maintenance-transactions/maintenance_advisory_station_existence_results.txt

Additional testing directories contain earlier security verification results, validation results and archived Firestore security rules.

## 10. Verification Limitations

The successful automated and runtime tests do not establish that every application feature is complete.

Report submission, camera-origin photo storage, gallery selection, report history, real-time advisories and administrator management were subsequently verified during Member 4 testing.

Detailed evidence and remaining limitations are documented in MEMBER4_TESTING_SUMMARY.md.

The following remain outside the completed verification scope:

- Background push notification delivery.
- Actual Android maintenance transaction execution through the triage interface.
- AI triage integration with live Firestore reports.
- Comprehensive offline and network interruption testing.
- Formal performance and large-scale load testing.
- Complete registration and account lifecycle runtime coverage.
- Exhaustive account-switching and Android backup behaviour testing.

### Combined Integration Corrections

The combined Member 2 and Member 4 review introduced:

- Additional asynchronous authentication UID safeguards.
- Exact administrator role matching.
- Consistent three-report association validation.
- Actual administrator profile statistics.
- Campus location display.
- Profile refresh generation safeguards.
- Photo attachment ownership safeguards.
- Android backup security configuration.

These corrections have been implemented and inspected through Git differences.

### Final Combined Verification Results

The combined application was successfully compiled using:

`gradlew.bat :app:assembleDebug :app:testDebugUnitTest`

The build completed in 11 seconds.

| Verification | Result |
|---|---|
| Android unit tests | 98/98 passed |
| Test failures | 0 |
| Test errors | 0 |
| Skipped tests | 0 |
| Student visual checks | 9/9 passed |
| Student behavioural checks | 4/4 passed |
| Administrator visual checks | 10/10 passed |
| Administrator behavioural checks | 6/6 passed |

The targeted runtime checks confirmed normal authentication, account separation, campus location display, profile refresh, navigation and administrator zero-count statistics.

The original Firestore security and production maintenance verification results were retained as historical evidence. They were not repeated because the relevant Firestore rules and coordinated maintenance implementation were unchanged.

### Final Security Cleanup

- Inspected both unpushed Git commit snapshots for credential indicators.
- Scanned 52 testing evidence files using eight credential detection patterns.
- No matching credential indicators were detected.
- Verified Firebase Android client configuration.
- Extended Git exclusions for additional private credential formats.
- Identified and revoked the temporary Firebase Admin service account key.
- Removed the corresponding local credential file.
- Confirmed that the Firebase Admin SDK service account remained enabled.

The credential inspection was targeted and does not constitute an exhaustive security audit.

## 11. AI-Assisted Development

AI assistance was used during backend implementation to support architecture planning, code development, security rule design, debugging, test development and documentation.

Generated suggestions were evaluated through source code inspection, Android compilation, unit testing, isolated emulator testing, production verification and Android runtime checks.

Earlier failed tests and subsequent successful corrections demonstrate that generated suggestions were not accepted without verification.

## 12. Conclusion

The final automated testing suites recorded 230 successful test results with no failures.

Production maintenance verification confirmed that the deployed Firestore security rules support coordinated maintenance operations involving up to three reports.

Android runtime verification confirmed successful authentication, role-based navigation, station retrieval, status filtering and real-time station synchronization.

The backend is ready for continued application module integration, subject to the remaining verification limitations documented above.