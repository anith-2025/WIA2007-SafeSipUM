
package com.safesip.um.repositories
import com.google.firebase.auth.FirebaseAuth

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Source
import com.safesip.um.models.WaterStation

class StationRepository {

    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()
    private val stationsCollection = db.collection("stations")

    private val validStatuses = setOf(
        "Working",
        "Low Pressure",
        "Out of Order"
    )

    interface StationsCallback {
        fun onSuccess(
            stations: List<WaterStation>,
            isFromCache: Boolean
        )

        fun onFailure(errorMessage: String)
    }

    interface StationSyncCallback : StationsCallback {
        fun onServerUnavailable(message: String)
    }

    interface StationCallback {
        fun onSuccess(station: WaterStation)
        fun onFailure(errorMessage: String)
    }

    interface UpdateCallback {
        fun onSuccess()
        fun onFailure(errorMessage: String)
    }

    // Retrieve all water stations from Firestore.
    fun getStations(callback: StationsCallback) {

        val userId = auth.currentUser?.uid

        if (userId == null) {
            callback.onFailure("Please sign in first.")
            return
        }

        stationsCollection.get()
            .addOnSuccessListener { snapshot ->

                if (!isCurrentUser(userId)) {
                    callback.onFailure("Your session has changed.")
                    return@addOnSuccessListener
                }

                val stations = snapshot.documents
                    .mapNotNull { document ->
                        parseStation(document)
                    }
                    .sortedBy { it.id }

                callback.onSuccess(
                    stations,
                    snapshot.metadata.isFromCache
                )
            }
            .addOnFailureListener { error ->

                if (!isCurrentUser(userId)) {
                    return@addOnFailureListener
                }

                callback.onFailure(
                    error.message ?: "Unable to load water stations."
                )
            }
    }
    // Listen for real-time station changes.
    // Listen for real-time station changes.
    fun listenToStations(
        callback: StationsCallback
    ): ListenerRegistration {

        val userId = auth.currentUser?.uid

        if (userId == null) {
            callback.onFailure("Please sign in first.")

            return ListenerRegistration {
                // No Firestore listener was registered.
            }
        }

        return stationsCollection.addSnapshotListener(
            MetadataChanges.INCLUDE
        ) { snapshot, error ->

            if (!isCurrentUser(userId)) {
                return@addSnapshotListener
            }

            if (error != null) {
                val message = error.message ?: "Station synchronization failed."
                if (callback is StationSyncCallback &&
                    (error.code == FirebaseFirestoreException.Code.UNAVAILABLE ||
                     error.code == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED)
                ) {
                    callback.onServerUnavailable(message)
                } else {
                    callback.onFailure(message)
                }
                return@addSnapshotListener
            }

            if (snapshot == null) {
                callback.onFailure(
                    "No station data received."
                )
                return@addSnapshotListener
            }

            val stations = snapshot.documents
                .mapNotNull { document ->
                    parseStation(document)
                }
                .sortedBy { it.id }

            callback.onSuccess(
                stations,
                snapshot.metadata.isFromCache
            )
        }
    }

    /// Retrieve a specific station using its document ID.
    fun getStationById(
        stationId: String,
        callback: StationCallback
    ) {
        val userId = auth.currentUser?.uid

        if (userId == null) {
            callback.onFailure("Please sign in first.")
            return
        }

        if (NotificationRepository.validateReportIds(
                listOf(stationId)
            ) != null
        ) {
            callback.onFailure("Invalid station ID.")
            return
        }

        stationsCollection.document(stationId)
            .get(Source.SERVER)
            .addOnSuccessListener { document ->

                if (!isCurrentUser(userId)) {
                    callback.onFailure("Your session has changed.")
                    return@addOnSuccessListener
                }

                val station = parseStation(document)

                if (station != null) {
                    callback.onSuccess(station)
                } else {
                    callback.onFailure(
                        "Station not found or invalid station data."
                    )
                }
            }
            .addOnFailureListener { error ->

                if (!isCurrentUser(userId)) {
                    return@addOnFailureListener
                }

                callback.onFailure(
                    error.message ?: "Unable to retrieve station."
                )
            }
    }


    // Update an independent station's operational status.
    // Active maintenance must use MaintenanceRepository.
    fun updateStationStatus(
        stationId: String,
        newStatus: String,
        callback: UpdateCallback
    ) {
        val currentUser = auth.currentUser

        if (currentUser == null) {
            callback.onFailure("Please sign in first.")
            return
        }

        if (NotificationRepository.validateReportIds(
                listOf(stationId)
            ) != null
        ) {
            callback.onFailure("Invalid station ID.")
            return
        }

        if (newStatus !in validStatuses) {
            callback.onFailure("Invalid station status.")
            return
        }

        val userId = currentUser.uid

        val stationRef =
            stationsCollection.document(stationId)

        db.runTransaction { transaction ->

            if (!isCurrentUser(userId)) {
                throw FirebaseFirestoreException(
                    "Your session has changed.",
                    FirebaseFirestoreException.Code.ABORTED
                )
            }

            val station = transaction.get(stationRef)

            if (!station.exists()) {
                throw FirebaseFirestoreException(
                    "The selected station no longer exists.",
                    FirebaseFirestoreException.Code.NOT_FOUND
                )
            }

            // Prevent independent updates during active maintenance.
            if (station.contains("activeMaintenanceNotificationId")) {
                throw FirebaseFirestoreException(
                    "Use the coordinated maintenance workflow " +
                            "to manage this station.",
                    FirebaseFirestoreException.Code.FAILED_PRECONDITION
                )
            }

            if (!isCurrentUser(userId)) {
                throw FirebaseFirestoreException(
                    "Your session has changed.",
                    FirebaseFirestoreException.Code.ABORTED
                )
            }

            val updates = mapOf(
                "status" to newStatus,
                "lastUpdated" to FieldValue.serverTimestamp()
            )

            transaction.update(stationRef, updates)

            Unit

        }.addOnSuccessListener {

            if (!isCurrentUser(userId)) {
                callback.onFailure(
                    "The station update was committed, but " +
                            "your session has changed."
                )
                return@addOnSuccessListener
            }

            callback.onSuccess()

        }.addOnFailureListener { error ->

            callback.onFailure(
                error.message ?: "Unable to update station status."
            )
        }
    }

    private fun isCurrentUser(expectedUserId: String): Boolean {
        return auth.currentUser?.uid == expectedUserId
    }



    // Convert a Firestore document into a WaterStation object.
    private fun parseStation(
        document: DocumentSnapshot
    ): WaterStation? {

        if (!document.exists()) {
            return null
        }

        val data = document.data ?: return null

        val name = data["name"] as? String ?: return null
        val category = data["category"] as? String ?: return null
        val status = data["status"] as? String ?: return null

        val lat = (data["lat"] as? Number)
            ?.toDouble() ?: return null

        val lng = (data["lng"] as? Number)
            ?.toDouble() ?: return null

        if (name.isBlank() || category.isBlank()) {
            return null
        }

        if (status !in validStatuses) {
            return null
        }

        if (!lat.isFinite() || lat !in -90.0..90.0) {
            return null
        }

        if (!lng.isFinite() || lng !in -180.0..180.0) {
            return null
        }

        return WaterStation(
            id = document.id,
            name = name,
            category = category,
            status = status,
            lat = lat,
            lng = lng
        )
    }
}
