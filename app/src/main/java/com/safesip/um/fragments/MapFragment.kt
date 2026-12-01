package com.safesip.um.fragments

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.OnMapReadyCallback
import com.google.android.gms.maps.SupportMapFragment
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.android.gms.maps.model.Marker
import com.google.android.gms.maps.model.MarkerOptions
import com.google.android.material.chip.Chip
import com.safesip.um.R
import com.safesip.um.models.WaterStation

class MapFragment : Fragment(), OnMapReadyCallback {

    private var googleMapInstance: GoogleMap? = null
    private var compassFloatAnimator: ObjectAnimator? = null
    private val allStations = listOf(
        WaterStation("1", "FSKTM Block A", "Faculty", "Working", 3.1282, 101.6506),
        WaterStation("2", "Main Library", "Library", "Working", 3.1205, 101.6532),
        WaterStation("3", "KK12 Residential College", "Residential College", "Low Pressure", 3.1235, 101.6480),
        WaterStation("4", "Faculty of Engineering", "Faculty", "Working", 3.1260, 101.6520),
        WaterStation("5", "Faculty of Science", "Faculty", "Working", 3.1220, 101.6550),
        WaterStation("6", "Dewan Tunku Canselor (DTC)", "Event Hall", "Out of Order", 3.1190, 101.6510),
        WaterStation("7", "Perdana Siswa Complex", "Student Center", "Working", 3.1215, 101.6490),
        WaterStation("8", "Akademi Pengajian Islam", "Faculty", "Low Pressure", 3.1245, 101.6560),
        WaterStation("9", "KK8 Residential College", "Residential College", "Working", 3.1160, 101.6470),
        WaterStation("10", "Sports Complex", "Sports", "Working", 3.1175, 101.6580),
        WaterStation("11", "Faculty of Medicine", "Faculty", "Out of Order", 3.1150, 101.6540),
        WaterStation("12", "Faculty of Dentistry", "Faculty", "Working", 3.1155, 101.6525),
        WaterStation("13", "Faculty of Law", "Faculty", "Working", 3.1250, 101.6500),
        WaterStation("14", "Economics & Administration", "Faculty", "Low Pressure", 3.1270, 101.6515),
        WaterStation("15", "Computer Centre", "IT Hub", "Working", 3.1275, 101.6495),
        WaterStation("16", "Pusat Asasi UM", "Foundation", "Working", 3.1300, 101.6460),
        WaterStation("17", "KK10 Residential College", "Residential College", "Working", 3.1140, 101.6490),
        WaterStation("18", "Rimba Ilmu Botanical Garden", "Nature", "Low Pressure", 3.1210, 101.6590)
    )

    private val activeMarkers = mutableMapOf<String, Marker>()
    private var selectedStation: WaterStation? = null

    private var etSearch: EditText? = null
    private var chipWorking: Chip? = null
    private var chipLowPressure: Chip? = null
    private var chipOutOfOrder: Chip? = null
    private var tvPreviewName: TextView? = null
    private var tvPreviewStatus: TextView? = null
    private var tvPreviewDetails: TextView? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.fragment_map, container, false)

        val headerLayout = view.findViewById<LinearLayout>(R.id.mapSearchLayout)
        val centerBubble = view.findViewById<LinearLayout>(R.id.mapCenterBubble)
        val previewCard = view.findViewById<LinearLayout>(R.id.previewStationCard)
        val ivCompass = view.findViewById<ImageView>(R.id.ivMapCompass)
        etSearch = view.findViewById(R.id.etMapSearch)
        chipWorking = view.findViewById(R.id.chipWorking)
        chipLowPressure = view.findViewById(R.id.chipLowPressure)
        chipOutOfOrder = view.findViewById(R.id.chipOutOfOrder)
        val btnQuickReport = view.findViewById<Button>(R.id.btnQuickReportMap)

        if (previewCard != null) {
            val headerRow = previewCard.getChildAt(0) as? ViewGroup
            tvPreviewName = headerRow?.getChildAt(0) as? TextView
            val statusBadge = headerRow?.getChildAt(1) as? ViewGroup
            tvPreviewStatus = statusBadge?.getChildAt(1) as? TextView
            tvPreviewDetails = previewCard.getChildAt(1) as? TextView
        }

        val mapFragment = childFragmentManager.findFragmentById(R.id.map) as? SupportMapFragment
        mapFragment?.getMapAsync(this)

        setupFilters()

        if (btnQuickReport != null) {
            addSpringPress(btnQuickReport)
            btnQuickReport.setOnClickListener {
                val stationName = selectedStation?.name ?: "Water Station"
                android.widget.Toast.makeText(requireContext(), "Reporting for $stationName", android.widget.Toast.LENGTH_SHORT).show()
                val bottomNav = requireActivity().findViewById<com.google.android.material.bottomnavigation.BottomNavigationView>(R.id.bottom_navigation)
                bottomNav?.selectedItemId = R.id.nav_report
            }
        }

        bounceIn(headerLayout, 0L)
        bounceIn(centerBubble, 90L)
        bounceIn(previewCard, 150L)

        if (ivCompass != null) {
            compassFloatAnimator = ObjectAnimator.ofPropertyValuesHolder(
                ivCompass,
                PropertyValuesHolder.ofFloat(View.TRANSLATION_Y, -4f, 4f)
            ).apply {
                duration = 1500L
                repeatCount = ObjectAnimator.INFINITE
                repeatMode = ObjectAnimator.REVERSE
                start()
            }
        }

        return view
    }

    override fun onMapReady(googleMap: GoogleMap) {
        googleMapInstance = googleMap

        // Sub-3-second render optimizations & UM campus bounds
        googleMap.isBuildingsEnabled = false
        googleMap.isIndoorEnabled = false
        try {
            googleMap.uiSettings.isMapToolbarEnabled = true
            googleMap.uiSettings.isZoomControlsEnabled = true
        } catch (_: Exception) {}

        googleMap.setMinZoomPreference(15.0f)
        val umBounds = LatLngBounds(LatLng(3.1120, 101.6450), LatLng(3.1330, 101.6630))
        googleMap.setLatLngBoundsForCameraTarget(umBounds)

        val umCenter = LatLng(3.1209, 101.6538)
        googleMap.moveCamera(CameraUpdateFactory.newLatLngZoom(umCenter, 16f))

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

    private fun setupFilters() {
        etSearch?.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                renderFilteredStations()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        val chipListener = View.OnClickListener { v ->
            (v as? Chip)?.let { chip ->
                chip.isChecked = !chip.isChecked
                renderFilteredStations()
            }
        }

        chipWorking?.isCheckable = true
        chipLowPressure?.isCheckable = true
        chipOutOfOrder?.isCheckable = true

        chipWorking?.setOnClickListener(chipListener)
        chipLowPressure?.setOnClickListener(chipListener)
        chipOutOfOrder?.setOnClickListener(chipListener)
    }

    private fun renderFilteredStations() {
        val map = googleMapInstance ?: return
        map.clear()
        activeMarkers.clear()

        val query = etSearch?.text?.toString()?.lowercase() ?: ""
        val workingChecked = chipWorking?.isChecked == true
        val lowPressureChecked = chipLowPressure?.isChecked == true
        val outOfOrderChecked = chipOutOfOrder?.isChecked == true

        val anyChipChecked = workingChecked || lowPressureChecked || outOfOrderChecked

        val filtered = allStations.filter { station ->
            val matchesQuery = query.isEmpty() ||
                    station.name.lowercase().contains(query) ||
                    station.category.lowercase().contains(query) ||
                    station.status.lowercase().contains(query)

            val matchesStatus = if (!anyChipChecked) {
                true
            } else {
                when (station.status) {
                    "Working" -> workingChecked
                    "Low Pressure" -> lowPressureChecked
                    "Out of Order" -> outOfOrderChecked
                    else -> false
                }
            }

            matchesQuery && matchesStatus
        }

        for (station in filtered) {
            val hue = when (station.status) {
                "Working" -> BitmapDescriptorFactory.HUE_GREEN
                "Low Pressure" -> BitmapDescriptorFactory.HUE_YELLOW
                "Out of Order" -> BitmapDescriptorFactory.HUE_RED
                else -> BitmapDescriptorFactory.HUE_BLUE
            }

            val markerOptions = MarkerOptions()
                .position(LatLng(station.lat, station.lng))
                .title(station.name)
                .snippet("${station.status} • ${station.category}")
                .icon(BitmapDescriptorFactory.defaultMarker(hue))

            val marker = map.addMarker(markerOptions)
            if (marker != null) {
                marker.tag = station
                activeMarkers[station.id] = marker
            }
        }

        if (filtered.isNotEmpty()) {
            if (selectedStation == null || !filtered.contains(selectedStation) || query.isNotEmpty()) {
                selectedStation = filtered.first()
                updatePreviewCard(selectedStation!!)
                if (query.isNotEmpty()) {
                    map.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(selectedStation!!.lat, selectedStation!!.lng), 17f))
                }
            }
        }
    }

    private fun updatePreviewCard(station: WaterStation) {
        tvPreviewName?.text = station.name
        tvPreviewStatus?.text = station.status
        tvPreviewDetails?.text = "${station.category} • Lat: ${station.lat}, Lng: ${station.lng}"
    }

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
            .setInterpolator(OvershootInterpolator(1.3f))
            .setStartDelay(delay)
            .setDuration(360L)
            .start()
    }

    private fun addSpringPress(v: View) {
        v.setOnTouchListener { view, event ->
            when (event.action) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    view.animate().scaleX(0.96f).scaleY(0.96f).setDuration(90L).start()
                }
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                    view.animate().scaleX(1f).scaleY(1f)
                        .setInterpolator(OvershootInterpolator(2.0f))
                        .setDuration(200L).start()
                }
            }
            false
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        compassFloatAnimator?.cancel()
    }
}
