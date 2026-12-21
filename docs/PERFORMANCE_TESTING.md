# SafeSip UM — Performance & Load Testing Documentation (Member 6)

## Overview
This document outlines the Non-Functional Requirements (NFR) targets, testing methodology, and evaluation plan for the SafeSip UM Android application backend (Firebase Firestore / Cloud Functions / Map services).

## Non-Functional Requirements (NFR) Targets
1. **Map & Station Data Load Time**:
   - **Target**: `< 3.0 seconds` time-to-interactive for map rendering and station status queries.
   - **Load Condition**: Up to **50 concurrent users** querying station availability and submitting telemetry/reports simultaneously.
2. **System Stability & Concurrency**:
   - **Target**: Zero unhandled exceptions, zero transaction deadlocks/aborts due to resource contention, and 99.9% success rate on transactional writes (`MaintenanceRepository` and `ReportRepository`).
   - **Load Condition**: Up to **100 concurrent users** performing read/write operations during peak campus hours.

## Test Methodology
- **Tooling**: Firebase Emulator Suite combined with automated concurrent load-testing harness scripts (or Artillery / k6 / JUnit concurrency test suites).
- **Network Simulation**: Standard campus Wi-Fi / LTE simulation (latencies between 50ms - 250ms).
- **Execution Strategy**:
  1. Spin up local Firebase Firestore emulator and Auth emulator.
  2. Simulate concurrent client threads executing `StationRepository.getStations()`, `ReportRepository.submitReport()`, and `MaintenanceRepository.startMaintenance()`.
  3. Measure latency percentiles (p50, p95, p99) and transaction error rates.

---

## Performance Test Results

> [!IMPORTANT]
> **Status**: `[PENDING EXECUTION]`
> *Actual benchmark execution on a live staging/production environment or high-concurrency emulator cluster is pending formal QA deployment.*

| Test Scenario | Target Metric | Measured Metric | Status |
| :--- | :--- | :--- | :--- |
| **Map / Station Load (50 Concurrent Users)** | `< 3.0s` load time | `[PENDING EXECUTION]` | `[PENDING]` |
| **Transaction Concurrency (100 Concurrent Users)** | `100%` transaction integrity / 0 deadlocks | `[PENDING EXECUTION]` | `[PENDING]` |
| **Report Submission Latency** | `< 2.0s` end-to-end | `[PENDING EXECUTION]` | `[PENDING]` |
| **Memory / CPU Profiling (Android Profiler)** | `< 150MB` heap footprint, `< 5%` CPU idle | `[PENDING EXECUTION]` | `[PENDING]` |

## Next Steps for Member 6
1. Configure and run the Firebase Emulator Suite load test script against local Firestore instances.
2. Record p95 response times under 50 and 100 concurrent user loads.
3. Update this document with verified empirical numbers upon test completion.
