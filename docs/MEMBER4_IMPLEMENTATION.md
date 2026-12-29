# SafeSip UM - Member 4 Implementation Documentation

## 1. Contributor Information

- Contributor: Muhammad Izzuddin

- Role: Member 4 - Crowdsourcing, Notifications and Module UI Developer

- Course: WIA2007 Mobile Application Development

- Project: SafeSip UM

- Semester: 1, 2026/2027

- Development Branch: feat/member4-reporting-notifications-integration

## 2. Implementation Overview

Member 4 is responsible for implementing the crowdsourced water station

reporting functionality, photo attachments, report history, real-time

maintenance advisories and administrator management interfaces.

The implementation integrates the existing Android application interface

with the Firebase backend developed by Member 2.

The existing visual design, navigation structure, colour scheme and

interface animations were preserved wherever possible.

## 3. Functional Requirements Implemented

### FR4-01: Water Station Selection

- Retrieve water station records from Cloud Firestore.

- Populate the report form using actual station IDs and names.

- Allow users to select a water station manually.

- Support automatic station selection when navigating from the Map module.

- Preserve valid station selections during data refreshes.

- Handle unavailable stations and station-loading failures.

- Prevent outdated listener callbacks from modifying the current interface.

### FR4-02: Crowdsourced Issue Reporting

Authenticated users can submit reports concerning campus water stations.

Supported issue categories:

- Broken Cooler

- Low Pressure

- Dirty Filter

- Leaking Tap

Each report supports:

- Water station selection.

- Issue category selection.

- Station rating between 1 and 5.

- Additional written feedback.

- Optional photo attachment.

The application validates the report before submission and prevents

repeated submission while an existing submission is being processed.

Successful reports are stored in Cloud Firestore with an initial

Pending status and a server-generated timestamp.

### FR4-03: Camera and Gallery Photo Attachments

Users can attach an image by:

- Capturing a photo using the device camera.

- Selecting an existing image from the device gallery.

The implementation provides:

- Image preview before submission.

- Removal of an attached image.

- Background image compression.

- Image orientation correction using EXIF information.

- JPEG conversion.

- Maximum compressed image size of 150 KiB.

- Maximum initial processed image dimension of 1280 pixels.

- Temporary camera file cleanup during normal processing.

- UID ownership captured when launching the camera or gallery.

- Ownership verification when receiving and processing a selected image.

- Ownership verification before displaying or submitting an attached photo.

- Pending photo ownership restoration during fragment recreation.

- Attachment ownership cleanup when a photo is removed or successfully submitted.

Photo processing does not run on the main UI thread.

### FR4-04: Report History and Photo Retrieval

Students and staff can access their submitted reports through the

My Reports interface in the Profile module.

Facilities administrators can access submitted reports through the

View Submitted Reports interface.

The report history interface displays:

- Water station ID.

- Issue category.

- Report status.

- Rating.

- Written feedback.

- Submission date and time.

- An option to retrieve an attached photo.

Photos are retrieved only when requested instead of downloading every

photo when the report history screen opens.

Users are informed when a report does not contain an attached photo.

### FR4-05: Real-Time Maintenance Advisories

The Alerts module retrieves maintenance notifications from Firestore

using a real-time snapshot listener.

The interface displays:

- Completed advisory count.

- Active advisory count.

- Recent campus maintenance advisories.

- Advisory title, message and status.

- Loading, empty, cached-data and error states.

- A retry option when notification retrieval fails.

The interface updates when maintenance notification records are

created, modified or deleted.

The counters represent advisory records rather than the number of

distinct water stations.

### FR4-06: Administrator Advisory Management

Verified facilities administrators can:

- Create a campus maintenance advisory.

- Mark an independent advisory as repaired.

- Delete an independent advisory.

Advisory creation supports:

- Water station selection.

- Advisory title.

- Advisory message.

- In Progress or Repaired status.

Administrator actions include input validation, confirmation where

appropriate and feedback indicating success or failure.

Independent advisories do not automatically change station conditions

or resolve submitted reports.

Advisories associated with coordinated maintenance operations must be

managed through the corresponding maintenance workflow.

### FR4-07: Administrator Station Status Management

Facilities administrators can update a water station's condition

through the Alerts module.

Supported station conditions:

- Working

- Low Pressure

- Out of Order

Station updates are performed using the existing StationRepository

developed by Member 2.

Updated station conditions are synchronized with Firestore and

reflected in the Map module.

Stations associated with active coordinated maintenance operations

cannot be independently modified through this interface.

### FR4-08: Role-Based Interface Restrictions

The application distinguishes between:

- STUDENT_STAFF

- FACILITIES_ADMIN

Student and staff users can access reporting, personal report history

and campus maintenance advisories.

Facilities administrators can additionally access submitted reports,

administrator advisory controls and station status management.

Administrator controls are hidden until the administrator role has

been verified.

Firestore security rules provide backend authorization independently

of the visibility of Android interface elements.

## 4. Technical Architecture

The implementation follows the existing repository-based application

architecture.

Android Fragment

&#x20;   -> Repository

&#x20;   -> Firebase Authentication and Cloud Firestore

Firestore changes

&#x20;   -> Snapshot Listener

&#x20;   -> Android Interface

The reporting and notification interfaces reuse the existing

authentication, station, report and notification repositories.

Photo compression is handled separately through ReportPhotoHelper.

Administrator dialog creation and management are handled through

AdminAlertsHelper.

This separation reduces the amount of database and dialog management

logic contained directly within the Android fragments.

## 5. Main Source Files

### Android Java Files

| File | Responsibility |
| --- | --- |
| ReportFragment.java | Station selection, reporting form, validation and photo attachment |
| ReportPhotoHelper.java | Camera file handling, image orientation and compression |
| ReportHistoryFragment.java | Student and administrator report retrieval and photo viewing |
| ReportHistoryAdapter.java | Rendering report history records |
| AlertsFragment.java | Real-time advisories, counters and administrator interface |
| AdminAlertsHelper.java | Administrator advisory and station management dialogs |
| ProfileFragment.java | Navigation to report history and administrator report viewer |
| ReportRepository.java | Atomic report and optional photo submission, and photo retrieval |

### Android Resource Files

| File | Responsibility |
| --- | --- |
| fragment_report.xml | Reporting form and photo preview |
| fragment_alerts.xml | Maintenance advisory and administrator interfaces |
| fragment_profile.xml | Report history navigation buttons |
| fragment_report_history.xml | Report history screen |
| item_report_history.xml | Individual report history item |
| file_paths.xml | FileProvider camera cache configuration |
| AndroidManifest.xml | FileProvider registration |

### Firebase Files

| File | Responsibility |
| --- | --- |
| firestore.rules | Report photo authorization and atomic operation restrictions |
| firebase-tests/report-photos.rules.test.js | Automated photo security rules tests |

## 6. Database Integration

### 6.1 Reports Collection

Collection: reports

Each submitted report contains:

| Field | Description |
| --- | --- |
| userId | UID of the submitting user |
| stationId | Associated water station ID |
| issueCategory | Selected issue category |
| rating | Station rating |
| feedback | Additional written feedback |
| photoUrl | Existing compatibility field |
| status | Current report status |
| createdAt | Server-generated submission timestamp |

New reports use Pending as their initial status.

The photoUrl field remains empty when the separate Firestore photo

document storage mechanism is used.

### 6.2 Report Photos Collection

Collection: reportPhotos

Each optional photo document uses the same document ID as its

associated report.

| Field | Description |
| --- | --- |
| userId | UID of the report owner |
| imageData | Compressed JPEG binary data |
| contentType | image/jpeg |
| createdAt | Server-generated creation timestamp |

The report and its optional photo are created using an atomic

Firestore write batch.

This prevents successful creation of a photo attachment without its

associated report through the supported client workflow.

The photo size is restricted to 150 KiB.

### 6.3 Notifications Collection

Collection: notifications

Maintenance advisory records use the existing notification schema.

| Field | Description |
| --- | --- |
| stationId | Associated water station |
| title | Advisory title |
| message | Advisory description |
| status | In Progress or Repaired |
| createdAt | Server-generated creation timestamp |
| reportIds | Associated report IDs |

General advisories created through the Alerts interface contain an

empty reportIds array.

### 6.4 Stations Collection

The existing stations collection is used for:

- Report station selection.

- Administrator station selection.

- Station condition updates.

- Cross-module synchronization with the Map interface.

No separate duplicate water station collection was introduced.

## 7. Security Implementation

The implementation extends the existing Firestore security rules

developed by Member 2.

Report photo security includes:

- Authentication required for photo creation.

- Photo ownership must match the associated report owner.

- Report and photo creation must occur atomically.

- Maximum photo size enforced by security rules.

- JPEG content type required.

- Photo retrieval restricted to the report owner or an administrator.

- Bulk photo listing prohibited.

- Direct photo modification prohibited.

- Unauthorized photo deletion prohibited.

- Associated report and photo deletion restricted to valid atomic

&#x20; administrator operations.

Administrator operations also reuse existing backend restrictions

for advisory management and station updates.

The application does not rely solely on hidden interface controls

to enforce administrator authorization.

During the combined integration review, photo attachment ownership checks were extended across the camera, gallery, compression, preview and submission lifecycle.

Android application backups were disabled, with explicit cloud backup and device transfer exclusions configured to reduce unnecessary exposure of locally stored application data.

## 8. Reliability and Lifecycle Handling

The implementation includes:

- Removal of Firestore listeners when the relevant screen stops.

- Listener generation checks to reject outdated callbacks.

- View lifecycle checks before asynchronous interface updates.

- Authentication checks for sensitive operations.

- Background image compression.

- Prevention of repeated report submission.

- Disabled controls while relevant operations are processing.

- User feedback for loading, success and failure states.

- Empty-state handling for reports and advisories.

- Protection against unavailable station selections overriding later

&#x20; manual selections.

## 9. Integration with Other Modules

### Member 2 - Backend and Database

Member 4 reuses and extends the existing Firebase repositories,

database structure and security rules developed by Member 2.

### Map Module

The Map module passes the selected water station ID to the Report

module.

Station condition changes made through administrator controls are

reflected in the Map module through Firestore synchronization.

### Profile Module

The Profile module provides navigation to personal report history

and administrator report viewing.

### AI Maintenance Triage Module

The reporting functionality provides actual Firestore report records

for future AI maintenance triage integration.

At the time of this implementation, the AI triage interface still

uses sample data.

Integration of the AI engine with actual submitted reports and the

coordinated maintenance workflow remains a cross-member task.

## 10. Design Decisions

### Separate Photo Documents

Photo attachments are stored separately from the main report

documents to avoid downloading image data whenever report metadata

is retrieved.

Compressed Firestore binary storage was selected to support the

project's current Firebase configuration without introducing a

separate Cloud Storage billing dependency.

This approach is appropriate for the current academic prototype,

but dedicated object storage would be preferable at larger scale.

### Real-Time Advisories

Firestore snapshot listeners were selected to provide live advisory

updates while the relevant application screen is active.

This implementation provides in-app real-time updates rather than

background push notifications.

### Independent Administrator Operations

General maintenance advisories and independent station updates are

kept separate from coordinated maintenance operations.

This prevents general administrator actions from unintentionally

changing associated report statuses or interfering with an active

maintenance workflow.

## 11. Limitations and Future Improvements

- Background push notifications using Firebase Cloud Messaging

&#x20; are not implemented.

- Selected photo bytes may be lost if the Android process is

&#x20; terminated before report submission.

- Temporary camera files may remain following abnormal process

&#x20; termination.

- Report history currently does not implement pagination.

- Large-scale photo storage and database performance require

&#x20; further evaluation.

- Pending network operations may temporarily disable form controls.

- Cached station records may require users to manually reselect

&#x20; a station that was initially unavailable.

- Photo attachment ownership is checked throughout the attachment lifecycle. Exhaustive account-switching and activity recreation scenarios have not been tested, and separate authentication sessions belonging to the same UID are not distinguished.

&#x20; - Photo attachment ownership is checked throughout the attachment lifecycle. Exhaustive account-switching and activity recreation scenarios have not been tested, and separate authentication sessions belonging to the same UID are not distinguished.

- Security rules enforce photo size and declared content type but

&#x20; do not independently decode and validate JPEG image contents.

- AI maintenance triage integration remains a cross-member task.

## 12. Contribution to Sustainable Development Goals

The reporting functionality supports SDG 6: Clean Water and

Sanitation by allowing campus users to identify and report problems

with drinking water facilities.

Maintenance advisories improve awareness of water station conditions

and support more efficient communication between campus users and

facilities administrators.

Reporting leaking taps and encouraging the use of functioning water

refill stations may also support water conservation and reduce

dependence on disposable plastic bottles.

These are intended benefits of the application. Actual environmental

impact has not yet been quantitatively measured.

## 13. AI-Assisted Development Disclosure

ChatGPT was used as a development assistance tool for:

- Implementation planning.

- Android and Firebase integration guidance.

- Source-code generation and review.

- Firestore security rules development and review.

- Debugging compilation and runtime issues.

- Automated test development.

- Documentation preparation.

Generated suggestions were reviewed, integrated and tested within

the Android Studio development environment.

Automated security tests, application builds and manual runtime

verification were used to evaluate the implemented functionality.

AI assistance did not replace the need for developer verification.

## 14. Implementation Status

All planned Member 4 functional implementation stages have been completed.

The original implementation passed compilation, automated Firestore security testing and manual runtime verification.

The combined integration review subsequently introduced additional photo attachment ownership safeguards and Android backup security configuration.

Following the combined integration corrections, the application compiled successfully and all 98 Android unit tests passed.

Targeted photo attachment runtime verification completed successfully:

- Gallery attachment verification: 5/5 checks passed.
- Camera attachment verification: 5/5 checks passed.
- Normal account separation verification: 5/5 checks passed.

No additional reports were submitted during the final verification.

The checks confirmed normal photo selection, compression, preview, removal, camera cancellation and attachment separation following sign-out and account switching.

Exhaustive account changes during outstanding picker callbacks or background compression, process recreation and Android backup behaviour were not independently runtime-tested.

Detailed testing results are documented separately in MEMBER4_TESTING_SUMMARY.md.

Outstanding AI maintenance integration and other cross-member issues remain outside the completed Member 4 implementation scope.