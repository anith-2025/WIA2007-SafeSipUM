# Module 4: AI Feedback Analysis, Admin Maintenance Dashboard & AI Logging Implementation (Member 5)

## Overview
Module 4 delivers an automated AI maintenance triage and prioritization engine (`MaintenanceNLPEngine`) combined with a facilities administrator dashboard (`AdminTriageFragment`) that coordinates with Firestore and `MaintenanceRepository`.

---

## Technical Architecture & Implementation Details

### 1. Live Firestore Integration (`AdminTriageFragment.java`)
- **Server Queries**: Directly queries `db.collection("stations")` and `db.collection("reports")` using `Source.SERVER` to fetch live campus data without stale cache interference.
- **Document ID Preservation**: Retains real Firestore document IDs (`doc.getId()`) across stations and reports during review parsing and aggregation.

### 2. AI Scoring & Prioritization Engine (`MaintenanceNLPEngine.java`)
- **Scoring Algorithm**:
  1. **Structured Issue Category Weight**: Evaluates explicit `issueCategory` from Firestore (`Broken Cooler` = 6, `Dirty Filter` = 5, `Leaking Tap` = 4, `Low Pressure` = 3, default = 2).
  2. **Star Rating Weight**: Converts 1★ to 5★ ratings into severity points (`(5.0 - rating) * 2.0`).
  3. **Keyword Boost**: Secondary NLP keyword analysis scanning feedback text against categorical dictionaries (taste, odor, broken, leak, slow), capped at +3 per review.
- **Filtering & Limiting**:
  - Automatically skips already `Resolved` reports from the active triage queue.
  - Enforces the strict safeguard capping linked reports at `MAX_REPORTS_PER_OPERATION` (`3`) per maintenance cycle.
- **Priority Classification**: Categorizes stations into `HIGH`, `MEDIUM`, or `LOW` priority scores and sorts the administrator queue descending by priority.

### 3. Maintenance Repository Integration (`MaintenanceRepository.java`)
- **Coordinated Workflows**: Integrates `startMaintenance(...)` and `completeMaintenance(...)` methods.
- **Database Persistence**: Ensures maintenance operations update station operational status (`Working`, `Low Pressure`, `Out of Order`) and create/resolve notification advisories in Firestore transactions.

### 4. Admin Dashboard UI & Helpers
- **Layout & Adapter**: `fragment_admin_triage.xml` and `TriageAdapter.java` display prioritized station triage cards with AI summaries, review counts, average ratings, and action buttons (`Start Maintenance` / `Mark Resolved`).
- **Alerts & Helpers**: `AdminAlertsHelper.java` assists administrators in reviewing system-wide maintenance alerts and notifications.
