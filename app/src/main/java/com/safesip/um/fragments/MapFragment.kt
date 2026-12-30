
package com.safesip.um.fragments

import android.Manifest
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.activity.result.contract.ActivityResultContracts
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.content.res.ColorStateList
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.SupportMapFragment
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.android.gms.maps.model.Marker
import com.google.android.gms.maps.model.MarkerOptions
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.chip.Chip
import com.google.firebase.firestore.ListenerRegistration
import com.safesip.um.R
import com.safesip.um.models.WaterStation
import com.safesip.um.repositories.StationRepository
import com.safesip.um.utils.StationFilterUtils

class MapFragment : Fragment() {

    companion object {
        const val REPORT_REQUEST_KEY = "selected_water_station"
        const val REPORT_STATION_ID = "stationId"
        const val REPORT_STATION_NAME = "stationName"

        private const val TAG = "SafeSipMap"
    }

    private val stationRepository by lazy {
        StationRepository()
    }

    private var stationListener: ListenerRegistration? = null
    private var listenerGeneration = 0

    private var googleMapInstance: GoogleMap? = null
    private var compassFloatAnimator: ObjectAnimator? = null

    private var allStations: List<WaterStation> = emptyList()

    private val activeMarkers = mutableMapOf<String, Marker>()

    private var selectedStation: WaterStation? = null

    private var hasReceivedData = false
    private var isFromCache = false
    private var hasLoadError = false

    private var etSearch: EditText? = null
    private var chipWorking: Chip? = null
    private var chipLowPressure: Chip? = null
    private var chipOutOfOrder: Chip? = null

    private var tvStationCount: TextView? = null
    private var tvPreviewName: TextView? = null
    private var tvPreviewStatus: TextView? = null
    private var tvPreviewDetails: TextView? = null

    private var layoutStatusBadge: LinearLayout? = null
    private var ivStatusDot: ImageView? = null

    private var centerBubble: LinearLayout? = null
    private var tvMapMessageTitle: TextView? = null
    private var tvMapMessageDetails: TextView? = null

    private var btnQuickReport: Button? = null
    private var btnRetryStations: Button? = null

    private var searchWatcher: TextWatcher? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(
            R.layout.fragment_map,
            container,
            false
        )
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?
    ) {
        super.onViewCreated(view, savedInstanceState)

        val headerLayout =
            view.findViewById<LinearLayout>(R.id.mapSearchLayout)

        val previewCard =
            view.findViewById<LinearLayout>(R.id.previewStationCard)

        val ivCompass =
            view.findViewById<ImageView>(R.id.ivMapCompass)

        centerBubble = view.findViewById(R.id.mapCenterBubble)

        etSearch = view.findViewById(R.id.etMapSearch)

        chipWorking = view.findViewById(R.id.chipWorking)
        chipLowPressure = view.findViewById(R.id.chipLowPressure)
        chipOutOfOrder = view.findViewById(R.id.chipOutOfOrder)

        tvStationCount = view.findViewById(R.id.tvStationCount)

        tvPreviewName =
            view.findViewById(R.id.tvPreviewStationName)

        tvPreviewStatus =
            view.findViewById(R.id.tvPreviewStationStatus)

        tvPreviewDetails =
            view.findViewById(R.id.tvPreviewStationDetails)

        layoutStatusBadge =
            view.findViewById(R.id.layoutPreviewStatusBadge)

        ivStatusDot =
            view.findViewById(R.id.ivPreviewStatusDot)

        tvMapMessageTitle =
            view.findViewById(R.id.tvMapMessageTitle)

        tvMapMessageDetails =
            view.findViewById(R.id.tvMapMessageDetails)

        btnQuickReport =
            view.findViewById(R.id.btnQuickReportMap)

        btnRetryStations =
            view.findViewById(R.id.btnRetryStations)

        view.findViewById<View>(R.id.enableMapLocation).setOnClickListener {
            locationRequested = true
            if (hasLocation()) updateLocationLayer()
            else permission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
        view.findViewById<View>(R.id.mapSyncNotice).setOnClickListener { startStationListener() }
        setupFilters()
        setupQuickReport()

        btnRetryStations?.setOnClickListener {
            startStationListener()
        }

        clearPreviewCard("Retrieving water station information...")

        // Preserve the original map animations.
        bounceIn(headerLayout, 0L)
        bounceIn(centerBubble, 90L)
        bounceIn(previewCard, 150L)

        compassFloatAnimator = ObjectAnimator.ofPropertyValuesHolder(
            ivCompass,
            PropertyValuesHolder.ofFloat(
                View.TRANSLATION_Y,
                -4f,
                4f
            )
        ).apply {
            duration = 1500L
            repeatCount = ObjectAnimator.INFINITE
            repeatMode = ObjectAnimator.REVERSE
            start()
        }

        val mapFragment =
            childFragmentManager.findFragmentById(R.id.map)
                    as? SupportMapFragment

        mapFragment?.getMapAsync { googleMap ->

            // Ignore callbacks belonging to a destroyed view.
            if (this.view !== view) {
                return@getMapAsync
            }

            configureMap(googleMap)
        }
    }

    private val ui = Handler(Looper.getMainLooper())
    private var online = true
    private var unavailable = false
    private var monitor: ConnectivityManager.NetworkCallback? = null
    private var locationDialog: AlertDialog? = null
    private var locationRequested = false

    private val syncTimeout = Runnable {
        if (view != null && online && (!hasReceivedData || isFromCache) && !hasLoadError) {
            unavailable = true
            renderFilteredStations()
        }
    }

    private val permission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (view != null) {
            if (granted) updateLocationLayer() else showLocationDenied()
        }
    }

    private fun hasLocation(): Boolean =
        ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    private fun updateLocationLayer() {
        val map = googleMapInstance ?: return
        try {
            map.isMyLocationEnabled = locationRequested && hasLocation()
        } catch (_: SecurityException) {
            showLocationDenied()
        }
    }

    private fun showLocationDenied() {
        locationDialog?.dismiss()
        locationDialog = AlertDialog.Builder(requireContext())
            .setTitle(R.string.map_location_denied)
            .setMessage(R.string.map_location_explain)
            .setNegativeButton(R.string.map_continue) { _, _ -> locationRequested = false }
            .setPositiveButton(R.string.map_settings) { _, _ ->
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", requireContext().packageName, null)))
            }
            .show()
    }

    override fun onResume() {
        super.onResume()
        updateLocationLayer()
    }

    private fun connected(cm: ConnectivityManager): Boolean =
        cm.getNetworkCapabilities(cm.activeNetwork)
            ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true

    override fun onStart() {
        super.onStart()
        val cm = requireNotNull(requireContext().getSystemService(ConnectivityManager::class.java))
        online = connected(cm)
        val callback = object : ConnectivityManager.NetworkCallback() {
            private fun refresh() {
                val owner = this
                ui.post {
                    if (monitor !== owner || view == null) return@post
                    val next = connected(cm)
                    if (online != next) {
                        online = next
                        if (online) startStationListener() else {
                            ui.removeCallbacks(syncTimeout)
                            isFromCache = true
                            updateStationCount()
                            renderFilteredStations()
                        }
                    }
                }
            }
            override fun onAvailable(network: Network) = refresh()
            override fun onLost(network: Network) = refresh()
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = refresh()
        }
        monitor = callback
        cm.registerDefaultNetworkCallback(callback)
        startStationListener()
    }

    override fun onStop() {
        monitor?.let { requireContext().getSystemService(ConnectivityManager::class.java)
            ?.unregisterNetworkCallback(it) }
        monitor = null
        stopStationListener()
        super.onStop()
    }

    // Configure the original Google Maps campus settings.
    private fun configureMap(googleMap: GoogleMap) {

        googleMapInstance = googleMap
        updateLocationLayer()

        // Keep 3D buildings and indoor enabled = false for optimized map rendering and sub-3-second load times
        googleMap.isBuildingsEnabled = false
        googleMap.isIndoorEnabled = false

        try {
            googleMap.uiSettings.isMapToolbarEnabled = true
            googleMap.uiSettings.isZoomControlsEnabled = true
        } catch (_: Exception) {
        }

        googleMap.setMinZoomPreference(15.0f)

        val umBounds = LatLngBounds(
            LatLng(StationFilterUtils.UM_MIN_LAT, StationFilterUtils.UM_MIN_LNG),
            LatLng(StationFilterUtils.UM_MAX_LAT, StationFilterUtils.UM_MAX_LNG)
        )

        googleMap.setLatLngBoundsForCameraTarget(umBounds)

        val umCenter = LatLng(3.1209, 101.6538)

        googleMap.moveCamera(
            CameraUpdateFactory.newLatLngZoom(
                umCenter,
                16f
            )
        )

        googleMap.setOnMarkerClickListener { marker ->

            val station = marker.tag as? WaterStation

            if (station != null) {
                selectedStation = station
                updatePreviewCard(station)
            }

            false
        }

        renderFilteredStations()
    }

    // Subscribe to real-time Firestore station updates.
    private fun startStationListener() {

        stopStationListener()

        val currentView = view ?: return
        val generation = listenerGeneration

        hasLoadError = false

        if (!hasReceivedData) {
            tvStationCount?.text = "Loading..."

            showMapMessage(
                "Loading Campus Map",
                "Retrieving water station information..."
            )
        } else {
            isFromCache = true
            updateStationCount()
        }

        unavailable = false
        if (online) ui.postDelayed(syncTimeout, 10_000L)
        renderFilteredStations()
        stationListener = stationRepository.listenToStations(
            object : StationRepository.StationSyncCallback {

                override fun onSuccess(
                    stations: List<WaterStation>,
                    isFromCache: Boolean
                ) {
                    if (view !== currentView ||
                        generation != listenerGeneration
                    ) {
                        return
                    }

                    val lostFreshData = hasReceivedData && !this@MapFragment.isFromCache
                    allStations = stations

                    this@MapFragment.isFromCache = isFromCache || !online
                    if (!isFromCache) {
                        ui.removeCallbacks(syncTimeout)
                        unavailable = false
                    } else if (online && !unavailable && lostFreshData) {
                        ui.postDelayed(syncTimeout, 10_000L)
                    }

                    hasReceivedData = true
                    hasLoadError = false

                    updateStationCount()
                    renderFilteredStations()
                }

                override fun onServerUnavailable(message: String) {
                    if (view !== currentView || generation != listenerGeneration) return
                    unavailable = true
                    onFailure(message)
                }

                override fun onFailure(errorMessage: String) {

                    if (view !== currentView ||
                        generation != listenerGeneration
                    ) {
                        return
                    }

                    ui.removeCallbacks(syncTimeout)
                    Log.e(TAG, errorMessage)

                    hasLoadError = true
                    isFromCache = true

                    updateStationCount()
                    renderFilteredStations()
                }
            }
        )
    }

    // Remove the listener when the map is no longer active.
    private fun stopStationListener() {
        ui.removeCallbacks(syncTimeout)
        listenerGeneration++
        stationListener?.remove()
        stationListener = null
    }

    private fun updateStationCount() {

        tvStationCount?.text = when {

            hasLoadError && allStations.isEmpty() ->
                "Unavailable"

            hasLoadError ->
                "${allStations.size} Stale"

            !hasReceivedData ->
                "Loading..."

            isFromCache ->
                "${allStations.size} Cached"

            else ->
                "${allStations.size} Stations Live"
        }
    }

    private fun setupFilters() {

        searchWatcher = object : TextWatcher {

            override fun beforeTextChanged(
                s: CharSequence?,
                start: Int,
                count: Int,
                after: Int
            ) {
            }

            override fun onTextChanged(
                s: CharSequence?,
                start: Int,
                before: Int,
                count: Int
            ) {
                renderFilteredStations(
                    moveCameraToResult = true
                )
            }

            override fun afterTextChanged(s: Editable?) {
            }
        }

        etSearch?.addTextChangedListener(searchWatcher)

        val chips = listOf(
            chipWorking,
            chipLowPressure,
            chipOutOfOrder
        )

        chips.forEach { chip ->

            chip?.isCheckable = true

            chip?.setOnCheckedChangeListener { _, checked ->

                chip.chipStrokeWidth =
                    if (checked) {
                        2f * resources.displayMetrics.density
                    } else {
                        resources.displayMetrics.density
                    }

                renderFilteredStations()
            }
        }
    }

    private fun getFilteredStations(): List<WaterStation> {

        val query = etSearch?.text?.toString() ?: ""

        val workingChecked =
            chipWorking?.isChecked == true

        val lowPressureChecked =
            chipLowPressure?.isChecked == true

        val outOfOrderChecked =
            chipOutOfOrder?.isChecked == true

        return StationFilterUtils.filterStations(
            allStations,
            query,
            workingChecked,
            lowPressureChecked,
            outOfOrderChecked
        )
    }

    private fun renderFilteredStations(
        moveCameraToResult: Boolean = false
    ) {

        val map = googleMapInstance

        val filtered = getFilteredStations()

        if (map != null) {
            synchronizeMarkers(map, filtered)
        }

        val issue = stationIssue(online, unavailable, hasLoadError)
        val title = when (issue) {
            StationIssue.OFFLINE -> getString(R.string.map_offline)
            StationIssue.SERVER -> getString(R.string.map_unreachable)
            else -> null
        }
        val cachedNotice = title != null && allStations.isNotEmpty()
        view?.findViewById<TextView>(R.id.mapSyncNotice)?.apply {
            visibility = if (cachedNotice) View.VISIBLE else View.GONE
            if (cachedNotice) text = getString(R.string.map_cache_notice, title.orEmpty())
        }
        if (title != null && !cachedNotice) {
            showMapMessage(title, getString(R.string.map_retry_detail), showRetry = true)
        } else if (issue == StationIssue.OTHER) {

            showMapMessage(
                "Unable to Sync Stations",
                "Check your connection and tap Retry.",
                showRetry = true
            )

        } else if (!hasReceivedData || map == null) {

            showMapMessage(
                "Loading Campus Map",
                "Preparing water station information..."
            )

        } else if (allStations.isEmpty()) {

            if (isFromCache) {
                showMapMessage(
                    "Waiting for Station Data",
                    "No cached stations. Waiting for the server."
                )
            } else {
                showMapMessage(
                    "No Water Stations",
                    "No station records are available."
                )
            }

        } else if (filtered.isEmpty()) {

            showMapMessage(
                "No Matching Stations",
                "Try another search or status filter."
            )

        } else {

            hideMapMessage()
        }

        if (filtered.isEmpty()) {

            selectedStation = null

            val message = when {
                hasLoadError ->
                    "Unable to retrieve station information."

                !hasReceivedData ->
                    "Retrieving water station information..."

                allStations.isEmpty() && isFromCache ->
                    "Waiting for station information."

                allStations.isEmpty() ->
                    "No station records available."

                else ->
                    "No stations match your search or filters."
            }

            clearPreviewCard(message)
            return
        }

        // Preserve the selected station by its unique ID.
        val previousId = selectedStation?.id

        val station = filtered.firstOrNull {
            it.id == previousId
        } ?: filtered.first()

        selectedStation = station

        updatePreviewCard(station)

        val query = etSearch?.text
            ?.toString()
            ?.trim().orEmpty()

        // Only move the camera when the user searches.
        // Database updates must not interrupt map navigation.
        if (moveCameraToResult &&
            query.isNotEmpty() &&
            map != null
        ) {
            map.animateCamera(
                CameraUpdateFactory.newLatLngZoom(
                    LatLng(station.lat, station.lng),
                    17f
                )
            )
        }
    }

    // Update existing markers instead of clearing the whole map.
    private fun synchronizeMarkers(
        map: GoogleMap,
        stations: List<WaterStation>
    ) {

        val visibleIds = stations.map { it.id }.toSet()

        val removedIds = activeMarkers.keys
            .filter { it !in visibleIds }

        removedIds.forEach { stationId ->
            activeMarkers.remove(stationId)?.remove()
        }

        stations.forEach { station ->

            val existingMarker = activeMarkers[station.id]

            val hue = when (station.status) {
                "Working" ->
                    BitmapDescriptorFactory.HUE_GREEN

                "Low Pressure" ->
                    BitmapDescriptorFactory.HUE_YELLOW

                "Out of Order" ->
                    BitmapDescriptorFactory.HUE_RED

                else ->
                    BitmapDescriptorFactory.HUE_BLUE
            }

            if (existingMarker == null) {

                val markerOptions = MarkerOptions()
                    .position(
                        LatLng(station.lat, station.lng)
                    )
                    .title(station.name)
                    .snippet(
                        "${station.status} • ${station.category}"
                    )
                    .icon(
                        BitmapDescriptorFactory.defaultMarker(hue)
                    )

                val marker = map.addMarker(markerOptions)

                if (marker != null) {
                    marker.tag = station
                    activeMarkers[station.id] = marker
                }

            } else {

                val previousStation =
                    existingMarker.tag as? WaterStation

                if (previousStation != station) {

                    val infoWindowWasShown =
                        existingMarker.isInfoWindowShown

                    existingMarker.position =
                        LatLng(station.lat, station.lng)

                    existingMarker.title = station.name

                    existingMarker.snippet =
                        "${station.status} • ${station.category}"

                    existingMarker.setIcon(
                        BitmapDescriptorFactory.defaultMarker(hue)
                    )

                    existingMarker.tag = station

                    if (infoWindowWasShown) {
                        existingMarker.showInfoWindow()
                    }
                }
            }
        }
    }

    private fun updatePreviewCard(station: WaterStation) {

        tvPreviewName?.text = station.name
        tvPreviewStatus?.text = station.status

        val dataLabel = when {
            hasLoadError -> " • Sync unavailable"
            isFromCache -> " • Cached data"
            else -> ""
        }

        tvPreviewDetails?.text =
            "${station.category} • ${station.id}$dataLabel"

        when (station.status) {

            "Working" -> {
                updateStatusAppearance(
                    R.color.mint_card_bg,
                    android.R.drawable.presence_online,
                    R.color.water_royal
                )
            }

            "Low Pressure" -> {
                updateStatusAppearance(
                    R.color.peach_card_bg,
                    android.R.drawable.presence_away,
                    R.color.coral_peach
                )
            }

            "Out of Order" -> {
                updateStatusAppearance(
                    R.color.peach_card_bg,
                    android.R.drawable.presence_busy,
                    R.color.deep_sea_navy
                )
            }
        }

        setQuickReportEnabled(
            !hasLoadError && !isFromCache
        )
    }

    private fun updateStatusAppearance(
        backgroundColor: Int,
        iconResource: Int,
        iconColor: Int
    ) {

        val currentContext = context ?: return

        layoutStatusBadge?.backgroundTintList =
            ColorStateList.valueOf(
                ContextCompat.getColor(
                    currentContext,
                    backgroundColor
                )
            )

        ivStatusDot?.setImageResource(iconResource)

        ivStatusDot?.imageTintList =
            ColorStateList.valueOf(
                ContextCompat.getColor(
                    currentContext,
                    iconColor
                )
            )
    }

    private fun clearPreviewCard(message: String) {

        tvPreviewName?.text = "No station selected"
        tvPreviewStatus?.text = "--"
        tvPreviewDetails?.text = message

        updateStatusAppearance(
            R.color.text_cloud,
            android.R.drawable.presence_invisible,
            R.color.water_royal
        )

        setQuickReportEnabled(false)
    }

    private fun setQuickReportEnabled(enabled: Boolean) {
        btnQuickReport?.isEnabled = enabled
        btnQuickReport?.alpha = if (enabled) 1f else 0.5f
    }

    private fun setupQuickReport() {

        btnQuickReport?.let { button ->

            addSpringPress(button)

            button.setOnClickListener {

                val station = selectedStation
                    ?: return@setOnClickListener

                if (hasLoadError || isFromCache) {
                    return@setOnClickListener
                }

                val bottomNav = activity
                    ?.findViewById<BottomNavigationView>(
                        R.id.bottom_navigation
                    ) ?: return@setOnClickListener

                val result = Bundle().apply {
                    putString(REPORT_STATION_ID, station.id)
                    putString(REPORT_STATION_NAME, station.name)
                }

                // Pass the selected station to ReportFragment.
                parentFragmentManager.setFragmentResult(
                    REPORT_REQUEST_KEY,
                    result
                )

                Toast.makeText(
                    requireContext(),
                    "Reporting for ${station.name}",
                    Toast.LENGTH_SHORT
                ).show()

                bottomNav.selectedItemId = R.id.nav_report
            }
        }
    }

    private fun showMapMessage(
        title: String,
        details: String,
        showRetry: Boolean = false
    ) {

        centerBubble?.visibility = View.VISIBLE

        tvMapMessageTitle?.text = title
        tvMapMessageDetails?.text = details

        btnRetryStations?.visibility =
            if (showRetry) View.VISIBLE else View.GONE

        compassFloatAnimator?.let {
            if (!it.isStarted) {
                it.start()
            }
        }
    }

    private fun hideMapMessage() {
        centerBubble?.visibility = View.GONE
        compassFloatAnimator?.cancel()
    }

    // Original entrance animation.
    private fun bounceIn(target: View?, delay: Long) {

        if (target == null) return

        target.alpha = 0f
        target.scaleX = 0.93f
        target.scaleY = 0.93f
        target.translationY = 22f

        target.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .translationY(0f)
            .setInterpolator(
                OvershootInterpolator(1.3f)
            )
            .setStartDelay(delay)
            .setDuration(360L)
            .start()
    }

    // Original button press animation.
    private fun addSpringPress(v: View) {

        v.setOnTouchListener { view, event ->

            when (event.action) {

                android.view.MotionEvent.ACTION_DOWN -> {

                    view.animate()
                        .scaleX(0.96f)
                        .scaleY(0.96f)
                        .setDuration(90L)
                        .start()
                }

                android.view.MotionEvent.ACTION_UP,
                android.view.MotionEvent.ACTION_CANCEL -> {

                    view.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setInterpolator(
                            OvershootInterpolator(2.0f)
                        )
                        .setDuration(200L)
                        .start()
                }
            }

            false
        }
    }

    override fun onDestroyView() {

        stopStationListener()
        locationDialog?.dismiss()
        locationDialog = null

        compassFloatAnimator?.cancel()
        compassFloatAnimator = null

        etSearch?.removeTextChangedListener(searchWatcher)
        searchWatcher = null

        chipWorking?.setOnCheckedChangeListener(null)
        chipLowPressure?.setOnCheckedChangeListener(null)
        chipOutOfOrder?.setOnCheckedChangeListener(null)

        googleMapInstance?.setOnMarkerClickListener(null)

        activeMarkers.values.forEach { it.remove() }
        activeMarkers.clear()

        googleMapInstance = null

        allStations = emptyList()
        selectedStation = null

        hasReceivedData = false
        isFromCache = false
        hasLoadError = false

        etSearch = null

        chipWorking = null
        chipLowPressure = null
        chipOutOfOrder = null

        tvStationCount = null
        tvPreviewName = null
        tvPreviewStatus = null
        tvPreviewDetails = null

        layoutStatusBadge = null
        ivStatusDot = null

        centerBubble = null
        tvMapMessageTitle = null
        tvMapMessageDetails = null

        btnQuickReport = null
        btnRetryStations = null

        super.onDestroyView()
    }
}
