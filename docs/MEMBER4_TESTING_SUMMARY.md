# SafeSip UM - Member 4 Testing Summary

## 1. Contributor Information

- Contributor: Muhammad Izzuddin

- Role: Member 4 - Crowdsourcing, Notifications and Module UI Developer

- Course: WIA2007 Mobile Application Development

- Project: SafeSip UM

- Testing Date: 20 December 2026

- Branch: feat/member4-reporting-notifications-integration

## 2. Testing Objectives

Testing was conducted to verify:

- Correct integration with the existing Firebase backend.

- Reliable water station selection and reporting.

- Correct report validation and submission.

- Camera and gallery attachment functionality.

- Secure photo storage and retrieval.

- Real-time maintenance advisory synchronization.

- Administrator advisory and station management.

- Role-based access restrictions.

- Compatibility with existing application modules.

- Preservation of the existing application interface.

- Successful application compilation after final corrections.

## 3. Testing Environment

| Component | Environment |
| --- | --- |
| Development IDE | Android Studio |
| Operating system | Windows |
| Application language | Java and Kotlin |
| Authentication | Firebase Authentication |
| Database | Cloud Firestore |
| Firebase project | safesip-um |
| Firebase plan | Spark |
| Security testing | Local Firebase Firestore Emulator |
| Emulator project | demo-safesip-um |
| Automated testing | Node.js Firebase Rules Unit Testing |
| Runtime testing | Android emulator |
| Test roles | STUDENT_STAFF and FACILITIES_ADMIN |
| Build system | Gradle |

Automated security tests were conducted using the local Firebase

emulator to avoid modifying production database records.

Manual integration tests were conducted against the configured

SafeSip UM Firebase project using dedicated test accounts and

temporary test records.

## 4. Automated Firestore Security Testing

### 4.1 Report Photo Security Tests

A dedicated automated test suite was implemented in:

firebase-tests/report-photos.rules.test.js

The test suite verifies photo creation, retrieval, ownership,

validation and deletion restrictions.

| Test ID | Test scenario | Result |
| --- | --- | --- |
| RP01 | Create a valid report without a photo | PASS |
| RP02 | Atomically create a report and photo | PASS |
| RP03 | Reject an orphan photo document | PASS |
| RP04 | Reject attachment to an existing report | PASS |
| RP05 | Reject incorrect photo ownership | PASS |
| RP06 | Reject oversized photo data | PASS |
| RP07 | Reject empty photo data | PASS |
| RP08 | Reject unsupported photo content type | PASS |
| RP09 | Allow report owner to retrieve photo | PASS |
| RP10 | Allow administrator to retrieve photo | PASS |
| RP11 | Reject photo retrieval by another student | PASS |
| RP12 | Reject unauthenticated photo retrieval | PASS |
| RP13 | Reject bulk photo listing | PASS |
| RP14 | Reject direct photo modification | PASS |
| RP15 | Reject student photo deletion | PASS |
| RP16 | Reject administrator photo-only deletion | PASS |
| RP17 | Reject report-only deletion when a photo exists | PASS |
| RP18 | Allow atomic deletion of an unassociated report and photo | PASS |
| RP19 | Reject deletion of an associated report and photo | PASS |
| RP20 | Allow owner lookup of a missing photo | PASS |

Result: 20 out of 20 tests passed.

These tests verify Firestore authorization and document constraints.

The synthetic binary test data does not constitute JPEG image

decoding or image quality testing.

### 4.2 Full Regression Test Execution

The existing backend regression suites were executed after adding

the report photo security rules.

| Test suite | Passed |
| --- | ---: |
| Archived baseline security tests | 36 |
| Historical compatibility tests | 6 |
| Current security smoke tests | 8 |
| Current maintenance workflow tests | 82 |
| Current report photo security tests | 20 |
| Total | 152 |

Result: 152 out of 152 tests passed.

Execution time: approximately 24.6 seconds.

The archived baseline and historical compatibility tests are

included for regression and compatibility purposes.

They should not be interpreted as additional tests of the final

production rules configuration.

### 4.3 Enhanced Baseline Verification

The baseline security tests were separately executed against the

enhanced Firestore security rules.

Result: 36 out of 36 tests passed.

### 4.4 Current Rules Coverage Summary

| Current rules test suite | Passed | Failed |
| --- | ---: | ---: |
| Security smoke tests | 8 | 0 |
| Enhanced baseline security tests | 36 | 0 |
| Coordinated maintenance security tests | 82 | 0 |
| Report photo security tests | 20 | 0 |
| Total | 146 | 0 |

All 146 current-rules test cases passed.

This total counts each current-rules test case once and excludes
archived baseline and historical compatibility tests.

The report photo tests are included in the regression results
and are not added again when calculating the total.

The 126 existing smoke, enhanced baseline and coordinated maintenance test cases overlap with Member 2's original backend testing results.

The 20 report photo security test cases extend the existing Firestore security coverage.

Member 2's 230 successful test results and Member 4's 146 current-rules test results must not be added together as independent test cases.

## 5. Firestore Security Rules Deployment

The updated Firestore security rules were deployed after successful

automated testing.

Deployment command:

firebase deploy --only firestore:rules --project safesip-um --config firebase.json

Deployment result: SUCCESS.

A copy of the verified security rules was retained in:

docs/testing/member4/firestore_rules_photo_verified.txt

SHA-256 checksum of the verified rules snapshot:

6D44BDA2040FEC97579F7F42219433CBB1D4A6B120F3EFE03FA2F3F58E1658C9

No further Firestore rules modifications were required during

the final Android source-code corrections.

## 6. Reporting and Station Selection Testing

| Test scenario | Result |
| --- | --- |
| Load actual Firestore water stations | PASS |
| Display station IDs and names | PASS |
| Manually select a water station | PASS |
| Open reporting form from Map module | PASS |
| Automatically select the station passed by Map | PASS |
| Select supported issue categories | PASS |
| Submit rating and written feedback | PASS |
| Store report with Pending status | PASS |
| Generate submission timestamp | PASS |
| Reset report form after successful submission | PASS |

The reporting module was successfully integrated with the existing

ReportRepository and StationRepository.

## 7. Camera and Gallery Testing

### 7.1 Camera Report Submission

A temporary report was submitted using a camera-captured image.

Test details:

- Station: ST-01

- Issue category: Dirty Filter

- Rating: 2

- Initial report status: Pending

- Photo format: JPEG

- Stored photo size: approximately 12 KiB

Observed results:

- Camera image captured successfully.

- Image processed and displayed in the report preview.

- Report submitted successfully.

- Associated photo document created successfully.

- Report and photo document IDs matched.

- Report and photo ownership matched.

- Photo size remained below the configured 150 KiB limit.

- Report form reset after submission.

Result: PASS.

### 7.2 Gallery Selection and Photo Removal

A temporary JPEG image was selected from the Android emulator

gallery.

Observed results:

- Gallery selection opened successfully.

- Selected image was processed successfully.

- Photo preview was displayed.

- Processed image size was approximately 43 KiB.

- Selected photo could be removed before submission.

A report was then submitted without the removed photo.

Test details:

- Station: ST-02

- Issue category: Low Pressure

- Rating: 3

- Initial report status: Pending

The report document was created without an associated photo

document.

Result: PASS.

Gallery image selection and removal were verified. A separate

gallery-origin photo persistence test was not performed because

camera and gallery images use the same processing and submission

mechanism.

## 8. Report History and Photo Retrieval Testing

### 8.1 Administrator Report Viewer

The administrator report viewer was tested using the temporary

reports created during photo testing.

| Test scenario | Result |
| --- | --- |
| Open View Submitted Reports | PASS |
| Display reports belonging to different users | PASS |
| Display station ID and issue category | PASS |
| Display rating, feedback and report status | PASS |
| Display submission date and time | PASS |
| Display reports in newest-first order | PASS |
| Retrieve and display the attached camera photo | PASS |
| Display appropriate message for a missing photo | PASS |
| Close photo viewing dialog | PASS |
| Refresh report list without duplicate records | PASS |
| Return to Profile without crashing | PASS |

### 8.2 Student Report History

The student report history was tested using the student test

account.

| Test scenario | Result |
| --- | --- |
| Open My Reports | PASS |
| Display the student's submitted report | PASS |
| Exclude reports belonging to another account | PASS |
| Display appropriate message for a missing photo | PASS |

Student-owned photo retrieval authorization was verified through

automated Firestore rules testing.

Displaying an actual student-owned attached photo in the Android

interface was not independently tested.

### 8.3 Temporary Report Cleanup

The temporary report and photo documents were removed after

verification.

The reports and reportPhotos collections contained no remaining

temporary test documents following cleanup.

Existing station and user records were retained.

## 9. Real-Time Maintenance Advisory Testing

The Alerts module was tested using a temporary notification

document in Firestore.

The test verified synchronization between Firestore and the

Android interface.

### 9.1 Initial Empty State

Observed results:

- Repaired counter displayed 0.

- In Progress counter displayed 0.

- Empty advisory message was displayed.

- Student administrator controls were hidden.

Result: PASS.

### 9.2 Advisory Creation

A temporary In Progress notification was created through the

Firebase Console.

Observed results:

- In Progress counter increased to 1.

- Repaired counter remained at 0.

- Advisory title and message appeared.

- The interface reflected the database update.

Result: PASS.

### 9.3 Advisory Status Update

The temporary notification status was changed from In Progress

to Repaired.

Observed results:

- In Progress counter decreased to 0.

- Repaired counter increased to 1.

- The advisory remained visible.

- The displayed status changed correctly.

Result: PASS.

### 9.4 Advisory Deletion

The temporary notification was deleted.

Observed results:

- Both counters returned to 0.

- The temporary advisory disappeared.

- The empty advisory message returned.

- No application restart or manual refresh was required.

Result: PASS.

These Firebase Console tests verify real-time synchronization.

They do not independently verify client-side write authorization,

because privileged console operations bypass client security rules.

Client-side administrator operations were tested separately.

## 10. Administrator Management Testing

### 10.1 Create Campus Advisory

A temporary advisory was created through the Android application

using the facilities administrator account.

Test details:

- Station: ST-01

- Title: MEMBER4-TEST - Filter Inspection

- Status: In Progress

Observed results:

- Administrator dialog opened successfully.

- Actual Firestore station records were available.

- Advisory was created successfully.

- In Progress counter increased to 1.

- The advisory appeared in the live feed.

- Administrator action buttons were displayed.

Result: PASS.

### 10.2 Mark Advisory as Repaired

The temporary advisory was marked as repaired through the

Android application.

Observed results:

- Confirmation dialog displayed the selected advisory.

- Successful operation feedback was displayed.

- Repaired counter increased to 1.

- In Progress counter decreased to 0.

- Mark Repaired action was no longer available.

Result: PASS.

### 10.3 Delete Advisory

The temporary advisory was deleted through the Android application.

Observed results:

- Deletion confirmation dialog was displayed.

- Successful deletion feedback was displayed.

- The advisory disappeared.

- Both counters returned to 0.

- The administrator overview reflected the empty notification state.

Result: PASS.

### 10.4 Update Station Condition

Station ST-01 was temporarily changed from Working to Low Pressure

through the administrator interface.

Observed results:

- Station selection dialog displayed actual station information.

- Station status update completed successfully.

- Map marker changed to the Low Pressure colour.

- Map station information displayed Low Pressure.

- The existing station count remained unchanged.

The station was subsequently restored to Working through the

same administrator interface.

The Map module displayed the restored Working status.

Result: PASS.

This test confirms cross-module synchronization when navigating

to the Map module after an administrator station update.

Continuous Map synchronization while the Map screen remains open

was previously verified during Member 2 testing.

### 10.5 Administrator Test Data Cleanup

Following testing:

- Temporary maintenance advisories were deleted.

- Station ST-01 was restored to Working.

- Existing station records were retained.

- No active maintenance association was introduced.

The station lastUpdated timestamp changed naturally as part

of the successful station update operations.

## 11. Role-Based Interface Testing

### Student and Staff Interface

- Personal report history available.

- Campus maintenance advisories available.

- Administrator maintenance overview hidden.

- Administrator management controls hidden.

- Administrator advisory creation unavailable.

- Administrator station status management unavailable.

Result: PASS.

### Facilities Administrator Interface

- Administrator maintenance overview visible.

- Administrator management controls visible.

- Submitted report viewer available.

- Advisory creation dialog available.

- Station status management dialog available.

- AI Maintenance Triage navigation available.

Result: PASS.

Backend authorization was independently verified through automated

Firestore security rules testing.

Individual advisory action buttons for students were not

independently inspected with a populated advisory feed during

the final runtime verification.

## 12. Final Source-Code Review and Corrections

A final source-code review identified several reliability and

maintainability improvements.

| ID | Correction | Status |
| --- | --- | --- |
| M4-01 | Station listener generation protection | Implemented |
| M4-02 | Unavailable pending station selection handling | Implemented |
| M4-03 | Account verification after photo processing | Implemented |
| M4-04 | Administrator overview reset during reconnection | Implemented |
| M4-05 | Minor source-code cleanup | Implemented |

An intermediate compilation error caused by a duplicate method

declaration in ProfileFragment was identified and corrected.

The final consolidated application build completed successfully.

Build command:

gradlew.bat :app:assembleDebug

Final build result:

BUILD SUCCESSFUL in 3s

38 actionable tasks:

- 6 executed

- 32 up-to-date

No compilation errors remained.

Git whitespace validation also completed without whitespace errors.

The existing LF-to-CRLF line-ending warning was observed.

## 13. Final Runtime Verification

Following the targeted Member 4 source-code corrections, the application compiled successfully and manual runtime checks were completed using emulator observations, screenshots and developer confirmations.

A separate final APK installation command result was not retained as verification evidence.

### 13.1 Student Verification

| Test scenario | Result |
| --- | --- |
| Report screen and station dropdown load | PASS |
| Map-to-report station preselection works | PASS |
| Manual station selection works | PASS |
| Gallery photo preview works | PASS |
| Attached photo removal works | PASS |
| Report screen navigation remains stable | PASS |
| My Reports opens correctly | PASS |
| Student Alerts interface hides administrator controls | PASS |

Result: 8 out of 8 checks passed.

### 13.2 Administrator Verification

| Test scenario | Result |
| --- | --- |
| Maintenance Overview displays current advisory counts | PASS |
| Administrator Controls card remains visible | PASS |
| Create Campus Advisory dialog opens and cancels | PASS |
| Update Station Status dialog opens and cancels | PASS |
| View Submitted Reports opens correctly | PASS |
| Review AI Maintenance Triage opens correctly | PASS |
| Navigation between application modules remains stable | PASS |

Result: 7 out of 7 checks passed.

Combined final runtime checklist: 15 out of 15 checks passed.

Screenshots and developer confirmations were used to verify

the final application behaviour.

No additional database write operations were required during

this final focused runtime verification.

Opening AI Maintenance Triage verifies navigation only. It does

not establish that the AI module is integrated with actual

Firestore reports.

## 14. Testing Evidence

The following automated testing evidence files are retained

within the repository:

| Evidence file | Description |
| --- | --- |
| docs/testing/member4/firestore_regression_results.txt | Full 152-test regression execution |
| docs/testing/member4/enhanced_baseline_results.txt | Enhanced 36-test baseline execution |
| docs/testing/member4/firestore_rules_photo_verified.txt | Verified Firestore rules snapshot |

Automated photo security test source:

firebase-tests/report-photos.rules.test.js

Manual runtime verification was supported by Android emulator

screenshots, Firebase Console observations and developer

confirmations during the development process.

Manual screenshots are not claimed to be stored in the repository

unless separately added.

## 15. Known Limitations and Outstanding Testing

The following limitations remain:

- Formal large-scale load and performance testing is outstanding.

- Background Firebase Cloud Messaging notifications are not implemented.

- Process termination during photo selection or compression was not

&#x20; exhaustively tested.

- Account-switching during asynchronous photo processing was not

&#x20; independently reproduced during final runtime testing.

- Offline and prolonged network interruption scenarios were not

&#x20; exhaustively tested.

- Student-owned image display was not independently tested in the

&#x20; Android interface.

- Gallery-origin photo persistence was not independently tested.

- Report history pagination is not implemented.

- Administrator actions on linked maintenance advisories were

&#x20; covered by backend restrictions but were not exhaustively tested

&#x20; through the final Android interface.

- AI Maintenance Triage still uses sample data and requires

&#x20; integration with actual Firestore reports.

- The complete coordinated maintenance workflow has not yet been

&#x20; exercised through the AI administrator interface.

These limitations are recorded to distinguish verified behaviour

from functionality that requires additional cross-member integration

or future testing.

## 16. Final Testing Conclusion

The planned Member 4 implementation has successfully passed:

- 20 dedicated report photo security tests.

- 152 full regression test cases.

- 36 enhanced baseline security tests.

- 146 unique current-rules test cases across the relevant suites.

- Manual report submission and photo attachment testing.

- Manual report history and photo retrieval testing.

- Real-time maintenance advisory synchronization testing.

- Live administrator advisory management testing.

- Live administrator station status update testing.

- Final Android application compilation.

- All 15 final student and administrator runtime checklist items.

The automated test totals overlap and must not be added together

as independent test cases.

The reporting, photo attachment, report history, maintenance

advisory and administrator management modules are ready for

the combined Member 2 and Member 4 integration review.

Remaining cross-member integration issues are documented separately

and do not invalidate the verified Member 4 functionality.

## 17. AI-Assisted Testing Disclosure

ChatGPT was used to assist with test planning, automated test

development, interpretation of terminal output, source-code review,

debugging and documentation preparation.

Testing was executed within the actual development environment.

Test outcomes were evaluated using automated test results,

application builds, database observations, screenshots and

developer confirmations.

AI-generated suggestions were not treated as proof of successful

execution without supporting verification.

## 18. Combined Integration Review

Following the original Member 4 verification, the combined Member 2 and Member 4 review introduced further reliability and security improvements.

| Correction | Implementation status | Verification status |
|---|---|---|
| Photo picker account ownership | Implemented | Source review and normal picker runtime checks passed |
| Selected attachment ownership | Implemented | Normal account separation checks passed |
| Photo submission ownership validation | Implemented | Source review and compilation passed |
| Android application backup restrictions | Implemented | Configuration review and compilation passed |

No additional Firestore security rules modifications were required.

The previous automated security and manual runtime results remain valid as historical verification evidence.

### Final Consolidated Verification

| Verification | Result |
|---|---|
| Application compilation | Passed |
| Android unit tests | 98/98 passed |
| Gallery attachment checks | 5/5 passed |
| Camera attachment checks | 5/5 passed |
| Account separation checks | 5/5 passed |
| Additional production reports submitted | None |

All 15 targeted photo attachment runtime checks passed based on developer confirmations.

Across Member 2 and Member 4 verification stages, the combined automated and production verification coverage consists of 250 distinct test cases:

- 98 Android unit tests.
- 126 existing Firestore security tests.
- 20 additional report photo security tests.
- 6 production maintenance tests.

All recorded test cases passed in their respective verification stages. Only the Android unit tests were rerun during the final combined verification.

The final photo attachment checks did not repeat production report submission or photo retrieval testing.

Exhaustive account-switching, process recreation and Android backup behaviour testing remain outside the completed verification scope.