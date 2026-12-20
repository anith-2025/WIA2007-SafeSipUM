# SafeSip UM — Backend Implementation

## 1. Project Overview

- Course: WIA2007 Mobile Application Development
- Application: SafeSip UM
- Responsibility: Member 2 — Lead Backend & Database Developer
- Firebase project: safesip-um
- Android package: com.safesip.um

SafeSip UM provides information about water stations around Universiti Malaya, allowing campus users to locate stations, report issues and receive maintenance updates. The backend supports the application's authentication, data storage, retrieval, synchronization and coordinated maintenance operations.

## 2. Backend Architecture

The application uses a repository-based architecture to separate Firebase operations from the Android user interface.

The main components are:

- Presentation layer: Android activities and fragments.
- Repository layer: Authentication, station, report, notification and maintenance repositories.
- Authentication layer: Firebase Authentication.
- Database layer: Cloud Firestore.
- Security layer: Firestore Security Rules.
- Testing environment: Firebase Local Emulator Suite, Android unit tests and production verification scripts.

Separating database operations from the user interface improves maintainability, reduces duplicated code and allows different application modules to reuse the same backend services.

## 3. Database Design

Cloud Firestore is used as the application's NoSQL document database.

### 3.1 Users Collection

Collection: `users`

The document ID corresponds to the Firebase Authentication user UID.

| Field | Data Type | Description |
|---|---|---|
| name | String | User's display name |
| email | String | Registered email address |
| role | String | User access role |
| campusLocation | String | User's campus location |
| reportsSubmitted | Integer | Stored report counter |

Supported roles:

- STUDENT_STAFF
- FACILITIES_ADMIN

New users are registered with the STUDENT_STAFF role. Administrator privileges cannot be assigned through ordinary client registration or profile updates.

### 3.2 Stations Collection

Collection: `stations`

| Field | Data Type | Description |
|---|---|---|
| name | String | Water station name |
| category | String | Station location category |
| status | String | Current operational status |
| lat | Number | Latitude |
| lng | Number | Longitude |
| lastUpdated | Timestamp | Last station update |
| activeMaintenanceNotificationId | String, optional | Reference to an active maintenance operation |

Supported station statuses:

- Working
- Low Pressure
- Out of Order

The initial database contains 18 water station records around Universiti Malaya.

Permanent station deletion through ordinary client requests is prohibited to preserve historical report and maintenance references.

### 3.3 Reports Collection

Collection: `reports`

| Field | Data Type | Description |
|---|---|---|
| userId | String | UID of the reporting user |
| stationId | String | Referenced water station |
| issueCategory | String | Reported issue category |
| rating | Number | Station rating from 1 to 5 |
| feedback | String | Additional user feedback |
| photoUrl | String | Optional HTTPS photo URL |
| status | String | Report processing status |
| createdAt | Timestamp | Report submission time |
| maintenanceNotificationId | String, optional | Associated maintenance operation |

Supported issue categories:

- Broken Cooler
- Low Pressure
- Dirty Filter
- Leaking Tap

Supported report statuses:

- Pending
- In Progress
- Resolved

Reports associated with maintenance operations retain their maintenance reference after resolution to preserve historical traceability.

### 3.4 Notifications Collection

Collection: `notifications`

| Field | Data Type | Description |
|---|---|---|
| stationId | String | Referenced water station |
| title | String | Notification title |
| message | String | Maintenance or advisory message |
| status | String | Notification status |
| createdAt | Timestamp | Notification creation time |
| reportIds | Array of strings | Associated report document IDs |

Supported notification statuses:

- In Progress
- Repaired

Notifications with an empty reportIds array represent general station advisories.

Notifications containing associated report IDs represent coordinated maintenance operations.

A coordinated maintenance operation supports a maximum of three associated reports.

The Repaired notification status indicates that the maintenance operation has been completed. The final station status is recorded separately.

## 4. Database Relationships

Although Firestore does not enforce relational foreign keys automatically, document references and security rules are used to maintain logical relationships.

- One user can submit multiple reports.
- One water station can receive multiple reports.
- One water station can have multiple historical notifications.
- One coordinated maintenance notification can reference up to three reports.
- A station can have only one active coordinated maintenance operation at a time.
- A report associated with a maintenance operation cannot be independently reassigned or resolved through ordinary client updates.

These relationships are enforced through repository validation and Firestore Security Rules.

## 5. Repository Implementation

### 5.1 AuthRepository.java

Responsibilities:

- User registration and authentication.
- Firestore user profile creation.
- User profile retrieval.
- Default student/staff role assignment.
- Registration failure handling.
- Authentication and session consistency checks.

### 5.2 StationRepository.kt

Responsibilities:

- Retrieving water station records.
- Listening for real-time station updates.
- Retrieving individual stations by document ID.
- Validating station information.
- Updating station operational status.
- Handling cached and server-provided data.
- Preventing independent updates that conflict with active maintenance operations.

The repository is integrated with MapFragment to display station markers, station information and operational status filters.

### 5.3 ReportRepository.java

Responsibilities:

- Validating report submission data.
- Checking referenced station existence.
- Submitting authenticated user reports.
- Retrieving reports belonging to the current user.
- Retrieving reports for authorized administrators.
- Supporting real-time user report retrieval.
- Updating eligible report statuses.
- Protecting maintenance-associated reports against independent modifications.

Report validation includes station identifiers, issue categories, ratings, feedback length and optional photo URLs.

### 5.4 NotificationRepository.java

Responsibilities:

- Creating general maintenance advisories.
- Retrieving maintenance notifications.
- Supporting real-time notification retrieval.
- Validating notification information.
- Updating eligible advisory statuses.
- Deleting eligible general advisories.
- Protecting coordinated maintenance notifications from independent modifications.

### 5.5 MaintenanceRepository.java

Responsibilities:

- Initiating coordinated maintenance operations.
- Completing coordinated maintenance operations.
- Validating administrator authorization.
- Validating station and report associations.
- Preventing overlapping maintenance operations.
- Maintaining consistency between stations, reports and notifications.

Firestore transactions are used to ensure that related maintenance updates succeed together or fail together.

## 6. Coordinated Maintenance Workflow

### 6.1 Maintenance Initiation

An authorized facilities administrator selects a station and between one and three eligible pending reports.

The transaction performs the following operations:

1. Verifies the administrator's authorization.
2. Checks that the station exists and has no active maintenance operation.
3. Checks that all selected reports exist, belong to the same station and are eligible for maintenance.
4. Creates an In Progress maintenance notification.
5. Updates the station status and active maintenance reference.
6. Updates associated reports to In Progress and records their maintenance reference.

If any required validation fails, the transaction does not complete.

### 6.2 Maintenance Completion

An authorized administrator completes an existing maintenance operation.

The transaction performs the following operations:

1. Verifies administrator authorization.
2. Retrieves the active maintenance notification.
3. Validates the station and associated reports.
4. Updates associated reports to Resolved.
5. Updates the station to its selected final operational status.
6. Removes the station's active maintenance reference.
7. Updates the notification status to Repaired.

Historical report associations are retained.

## 7. Authentication and Access Control

Firebase Authentication provides email and password authentication.

Firestore Security Rules enforce access permissions independently of the Android user interface.

Student/staff users can:

- Access their own user profile.
- Read water station information.
- Submit valid reports under their own UID.
- Retrieve their own reports.
- Read maintenance notifications.

Facilities administrators can additionally:

- Retrieve reports from other users.
- Manage eligible station records.
- Create and manage general maintenance advisories.
- Initiate and complete coordinated maintenance operations.

Unauthorized privilege escalation, invalid data submissions and inconsistent maintenance updates are rejected.

## 8. Real-Time Synchronization

Firestore snapshot listeners are used to receive database changes without requiring users to restart the application.

The station map integrates real-time station retrieval with:

- Status-based marker colours.
- Station status filtering.
- Station search.
- Station information cards.
- Live and cached data handling.

Real-time synchronization was verified using the production database by temporarily changing station ST-01 from Working to Low Pressure and restoring it to Working.

The Android map marker, information window and station details updated automatically in both directions.

## 9. Security and Data Integrity

The backend includes:

- Role-based access control.
- User ownership validation.
- Input validation.
- Document identifier validation.
- Station existence validation.
- Server-generated timestamps for supported client write operations.
- Atomic maintenance transactions.
- Protection against incomplete maintenance updates.
- Protection against conflicting maintenance operations.
- Protection of historical maintenance associations.
- Session consistency checks.
- Default rejection of unauthorized database operations.

The local Firebase emulator uses the isolated demo-safesip-um project to prevent automated emulator tests from modifying production records.

Privileged Firebase service account credentials are maintained outside the Git repository.

## 10. Module Integration Responsibilities

### Authentication and Profile

Firebase authentication and profile retrieval are integrated with the Android login, registration and profile components.

Administrator triage navigation is restricted according to the user's role.

### Water Station Map

Station retrieval, search, filtering and real-time synchronization are integrated with the map module.

### Crowdsourcing and Notifications

The report and notification repositories provide the backend operations required by the crowdsourcing and notification modules.

The final report submission interface, media handling, notification presentation and station selection integration require completion within the corresponding application module.

### AI Maintenance Triage

The maintenance repository provides coordinated maintenance initiation and completion operations for integration with the AI maintenance triage module.

The triage module must retrieve actual Firestore reports, retain associated report identifiers and connect its maintenance actions to the repository.

## 11. Current Limitations

- Report and notification UI integration remains incomplete.
- Photo URL validation is implemented, but actual image upload and storage integration remain incomplete.
- Real-time Firestore notifications are not equivalent to background push notifications.
- The AI maintenance triage interface currently uses sample data.
- Coordinated maintenance has not yet been executed through the actual Android triage interface.
- The student campus location is stored in Firestore but is not currently displayed in the profile interface.
- Some profile statistics remain placeholders.
- The stored reportsSubmitted field is not currently maintained as an authoritative aggregate by report submission operations.
- Formal performance and large-scale load testing have not been completed.

These limitations should be addressed or documented during final module integration and project evaluation.

## 12. Testing

The backend was verified using Android unit tests, Firestore emulator tests, production security verification and Android runtime checks.

The final automated test suites recorded 230 successful test results.

Detailed testing results and verification limitations are documented in TESTING_SUMMARY.md.

## 13. Conclusion

The backend provides the core authentication, database, validation, security and synchronization services required by SafeSip UM.

The repository-based architecture allows application modules to reuse centralized backend operations, while Firestore Security Rules and atomic maintenance transactions protect database consistency.

The remaining work primarily involves connecting the existing backend services to unfinished application interfaces and completing final system integration.