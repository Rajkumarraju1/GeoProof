package com.rkdevstudios.geoproof.ui.camera

import android.app.Application
import android.graphics.Bitmap
import android.location.Location
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.rkdevstudios.geoproof.data.AddressResolver
import com.rkdevstudios.geoproof.data.CompassManager
import com.rkdevstudios.geoproof.data.LocationFix
import com.rkdevstudios.geoproof.data.LocationStatus
import com.rkdevstudios.geoproof.data.LocationTracker
import com.rkdevstudios.geoproof.data.PostalAddress
import com.rkdevstudios.geoproof.data.StampData
import com.rkdevstudios.geoproof.data.StaticMapRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the camera screen renders on top of the viewfinder. */
data class CameraUiState(
    val locationStatus: LocationStatus = LocationStatus.Idle,
    val locationPermissionGranted: Boolean = false,
    val locationPrecise: Boolean = false,
    val fix: LocationFix? = null,
    val address: PostalAddress? = null,
    val headingDegrees: Float? = null,
    /** Satellite tile for the current fix, or null while it is missing (offline card). */
    val mapThumbnail: Bitmap? = null,
    val note: String = "",
)

/**
 * Single source of truth for the camera screen's live readings. It owns the location,
 * compass and map subscriptions for as long as the screen lives, and freezes everything
 * into a [StampData] at the moment of capture.
 */
class CameraViewModel(application: Application) : AndroidViewModel(application) {

    private val context = application.applicationContext
    private val locationTracker = LocationTracker(context)
    private val addressResolver = AddressResolver(context)
    private val compassManager = CompassManager(context)
    private val mapRepository = StaticMapRepository()

    private val _uiState = MutableStateFlow(CameraUiState())
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    private var locationJob: Job? = null
    private var addressJob: Job? = null
    private var mapJob: Job? = null
    private var addressAnchor: LocationFix? = null
    private var lastAddressAttemptMillis = 0L

    init {
        observeCompass()
    }

    fun onLocationPermissionChanged(granted: Boolean, precise: Boolean) {
        _uiState.update {
            it.copy(locationPermissionGranted = granted, locationPrecise = precise)
        }

        if (granted) {
            startLocationUpdates()
        } else {
            stopLocationUpdates()
            _uiState.update {
                it.copy(locationStatus = LocationStatus.Denied, fix = null, address = null)
            }
        }
    }

    /** Re-checks the system location switch; called when the screen resumes. */
    fun refreshLocation() {
        if (!_uiState.value.locationPermissionGranted) return
        startLocationUpdates()
    }

    fun onNoteChanged(note: String) {
        _uiState.update { it.copy(note = note.take(MAX_NOTE_LENGTH)) }
    }

    /** Frozen snapshot for the stamp renderer at the moment the shutter fires. */
    fun stampForCapture(): StampData {
        val state = _uiState.value
        val fix = state.fix
        return StampData(
            latitude = fix?.latitude,
            longitude = fix?.longitude,
            accuracyMeters = fix?.accuracyMeters,
            altitudeMeters = fix?.altitudeMeters,
            headingDegrees = state.headingDegrees,
            address = state.address,
            capturedAtMillis = System.currentTimeMillis(),
            note = state.note.takeIf { it.isNotBlank() },
        )
    }

    /**
     * The satellite tile for the fix being captured, when one is already cached. The capture
     * path never waits on the network: a missing tile becomes the offline card instead.
     */
    fun mapForCapture(): Bitmap? {
        val fix = _uiState.value.fix ?: return null
        return mapRepository.cached(fix.latitude, fix.longitude)
    }

    private fun startLocationUpdates() {
        if (!LocationTracker.isLocationEnabled(context)) {
            stopLocationUpdates()
            _uiState.update { it.copy(locationStatus = LocationStatus.Disabled, fix = null) }
            return
        }

        if (locationJob?.isActive == true) return

        _uiState.update { it.copy(locationStatus = LocationStatus.Searching) }
        locationJob = viewModelScope.launch {
            locationTracker.updates()
                .catch {
                    _uiState.update { state ->
                        state.copy(locationStatus = LocationStatus.Unavailable)
                    }
                }
                .collect { fix ->
                    _uiState.update {
                        it.copy(locationStatus = LocationStatus.Fixed, fix = fix)
                    }
                    refreshMap(fix)
                    resolveAddressIfNeeded(fix)
                }
        }
    }

    private fun stopLocationUpdates() {
        locationJob?.cancel()
        locationJob = null
        addressJob?.cancel()
        addressJob = null
        mapJob?.cancel()
        mapJob = null
    }

    /**
     * Asks the repository for the tile of the latest fix; the repository answers from cache
     * unless the position moved past its refresh radius, so this costs no quota while the
     * phone stands still.
     */
    private fun refreshMap(fix: LocationFix) {
        if (mapJob?.isActive == true) return
        mapJob = viewModelScope.launch {
            val tile = mapRepository.tile(fix.latitude, fix.longitude)
            if (tile != null) {
                _uiState.update { it.copy(mapThumbnail = tile) }
            }
        }
    }

    /**
     * Reverse geocodes only when the phone has moved far enough to matter and not more
     * often than [ADDRESS_THROTTLE_MS], so a stationary device does not hammer the service.
     */
    private fun resolveAddressIfNeeded(fix: LocationFix) {
        val anchor = addressAnchor
        if (anchor != null && distanceMeters(fix, anchor) < ADDRESS_REFRESH_METRES) return
        if (addressJob?.isActive == true) return

        val now = SystemClock.elapsedRealtime()
        if (now - lastAddressAttemptMillis < ADDRESS_THROTTLE_MS) return
        lastAddressAttemptMillis = now

        addressJob = viewModelScope.launch {
            val resolved = addressResolver.reverseGeocode(fix.latitude, fix.longitude)
            if (resolved != null) {
                addressAnchor = fix
                _uiState.update { it.copy(address = resolved) }
            }
        }
    }

    private fun observeCompass() {
        viewModelScope.launch {
            compassManager.headings().collect { heading ->
                _uiState.update { it.copy(headingDegrees = heading) }
            }
        }
    }
}

private const val ADDRESS_REFRESH_METRES = 40f
private const val ADDRESS_THROTTLE_MS = 12_000L
private const val MAX_NOTE_LENGTH = 120

private fun distanceMeters(from: LocationFix, to: LocationFix): Float {
    val result = FloatArray(1)
    Location.distanceBetween(
        from.latitude,
        from.longitude,
        to.latitude,
        to.longitude,
        result
    )
    return result[0]
}
