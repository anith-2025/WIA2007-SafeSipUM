# Module 2: Interactive Campus Map & Automated Testing Implementation (Member 3)

## Overview
Module 2 provides an interactive, real-time hydration map for Universiti Malaya (UM) students and staff. It integrates Google Maps SDK with Firebase Firestore, status filtering, campus boundary restrictions, performance optimizations, and comprehensive automated testing.

---

## Technical Architecture & Implementation Details

### 1. SDK Integration & Security Configuration
- **Dependencies**: Integrated Google Play Services Maps (`19.0.0`) and Location (`21.3.0`) in `app/build.gradle.kts`.
- **API Key Management**: Externalized `MAPS_API_KEY` via `local.properties` and injected into `AndroidManifest.xml` using Gradle manifest placeholders (`${MAPS_API_KEY}`).
- **Map Container**: Implemented using `FragmentContainerView` (`id: map`) with `SupportMapFragment` inside `fragment_map.xml` and `MapFragment.kt`.

### 2. UM Campus Bounds & Performance Optimization
- **Geographic Restrictions**: Enforced camera bounds via `LatLngBounds(LatLng(3.1120, 101.6450), LatLng(3.1330, 101.6630))` and center `LatLng(3.1209, 101.6538)`. Minimum zoom preference set to `15.0f`.
- **Load Time Optimization (< 3s)**:
  - Disabled 3D buildings (`googleMap.isBuildingsEnabled = false`) and indoor maps (`googleMap.isIndoorEnabled = false`) to streamline rendering.
  - Implemented incremental marker synchronization (`synchronizeMarkers`) instead of clearing and reloading the map on every data update, achieving sub-3-second load and sync times.

### 3. Real-Time Station Sync, Pins & Filtering
- **Data Source**: Subscribed to real-time Firestore station updates (`stations` collection) via `StationRepository` with offline cache fallback (`MetadataChanges.INCLUDE`).
- **Status Indicators**: Interactive map markers color-coded by operational status:
  - 🟢 **Working** (`BitmapDescriptorFactory.HUE_GREEN`)
  - 🟡 **Low Pressure** (`BitmapDescriptorFactory.HUE_YELLOW`)
  - 🔴 **Out of Order** (`BitmapDescriptorFactory.HUE_RED`)
- **Filtering Logic (`StationFilterUtils.kt`)**:
  - Encapsulated filtering predicate logic separating query matching (name, category, status, ID) and status chip toggles (`Working`, `Low Pressure`, `Out of Order`).
  - Search input with real-time `TextWatcher` and material chip toggle listeners.

### 4. Automated Testing
- **Unit Testing (`StationFilterTest.kt`)**: Tests filtering logic and UM campus boundary coordinate checks directly against production code in `StationFilterUtils`.
- **UI Testing (`MapScreenTest.kt`)**: Espresso instrumented tests validating map container display, station count badge, search input typing, and filter chip state toggles (`isChecked()` / `isNotChecked()`).
