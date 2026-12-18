package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.VigieRouteRepository
import com.example.data.model.AlertConfig
import com.example.data.model.DailyTrendPoint
import com.example.data.model.DetectionFrameResult
import com.example.data.model.DetectionSource
import com.example.data.model.DispatchChannel
import com.example.data.model.DispatchLog
import com.example.data.model.GpsTelemetry
import com.example.data.model.HazardSeverity
import com.example.data.model.HazardStatus
import com.example.data.model.HazardType
import com.example.data.model.ImminentAlert
import com.example.data.model.RoadHazard
import com.example.data.model.RoutePlan
import com.example.data.model.RoutePoint
import com.example.data.model.SafeTripRecord
import com.example.data.model.SafetyStats
import com.example.data.model.SectorHealthMetric
import com.example.detection.ShockReading
import com.example.location.GeoUtils
import com.example.location.RouteOptimizer
import com.google.firebase.firestore.FirebaseFirestoreException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

class VigieRouteViewModel(
    private val repository: VigieRouteRepository,
    val currentUserId: String,
    val operatorEmail: String
) : ViewModel() {

    val hazardsState: StateFlow<UiState<List<RoadHazard>>> = repository.observePublicHazards()
        .map<List<RoadHazard>, UiState<List<RoadHazard>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing hazards", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Erreur de chargement des dangers"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    val alertConfigState: StateFlow<AlertConfig> = repository.observeAlertConfig(currentUserId)
        .map { cfg ->
            cfg ?: AlertConfig(
                userId = currentUserId,
                autoAudioAlerts = true,
                autoWorkzoneWarning = true,
                alertRadiusMeters = 250L,
                sensitivityLevel = 2L
            )
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing alert config", firestoreError ?: error)
            emit(AlertConfig(userId = currentUserId))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = AlertConfig(userId = currentUserId)
        )

    val dispatchLogsState: StateFlow<UiState<List<DispatchLog>>> = repository.observeDispatchLogs(currentUserId)
        .map<List<DispatchLog>, UiState<List<DispatchLog>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing dispatch logs", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Erreur de chargement de l'historique"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    val tripsState: StateFlow<List<SafeTripRecord>> = repository.observeTrips(currentUserId)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing trips", firestoreError ?: error)
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptyList()
        )

    private val _gpsTelemetry = MutableStateFlow(GpsTelemetry())
    val gpsTelemetry: StateFlow<GpsTelemetry> = _gpsTelemetry.asStateFlow()

    private val _detectionFrame = MutableStateFlow(DetectionFrameResult())
    val detectionFrame: StateFlow<DetectionFrameResult> = _detectionFrame.asStateFlow()

    private val _shockReading = MutableStateFlow(ShockReading())
    val shockReading: StateFlow<ShockReading> = _shockReading.asStateFlow()

    private val _autoCaptureEnabled = MutableStateFlow(false)
    val autoCaptureEnabled: StateFlow<Boolean> = _autoCaptureEnabled.asStateFlow()

    private val _audioAlertsEnabled = MutableStateFlow(true)
    val audioAlertsEnabled: StateFlow<Boolean> = _audioAlertsEnabled.asStateFlow()

    private val _sensitivityLevel = MutableStateFlow(2)
    val sensitivityLevel: StateFlow<Int> = _sensitivityLevel.asStateFlow()

    private val _activeRoutePlan = MutableStateFlow<RoutePlan?>(null)
    val activeRoutePlan: StateFlow<RoutePlan?> = _activeRoutePlan.asStateFlow()

    private val _selectedDestination = MutableStateFlow<RoutePoint?>(null)
    val selectedDestination: StateFlow<RoutePoint?> = _selectedDestination.asStateFlow()

    private val _actionFeedback = MutableStateFlow<String?>(null)
    val actionFeedback: StateFlow<String?> = _actionFeedback.asStateFlow()

    private var lastAutoReportMs = 0L

    val imminentAlerts: StateFlow<List<ImminentAlert>> = combine(
        hazardsState,
        gpsTelemetry,
        alertConfigState
    ) { state, gps, config ->
        val hazards = (state as? UiState.Success)?.data ?: emptyList()
        GeoUtils.findImminentHazards(
            currentLat = gps.latitude,
            currentLng = gps.longitude,
            hazards = hazards,
            radiusMeters = config.alertRadiusMeters.toInt().coerceIn(50, 2000)
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = emptyList()
    )

    val safetyStats: StateFlow<SafetyStats> = combine(
        hazardsState,
        tripsState
    ) { state, trips ->
        val allHazards = (state as? UiState.Success)?.data ?: emptyList()
        computeSafetyStats(allHazards, trips)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = SafetyStats()
    )

    fun updateGpsTelemetry(telemetry: GpsTelemetry) {
        _gpsTelemetry.value = telemetry
    }

    fun updateCameraDetection(
        result: DetectionFrameResult,
        onNewAutoCapture: (HazardSeverity) -> Unit
    ) {
        _detectionFrame.value = result
        if (result.potholeDetected && _autoCaptureEnabled.value) {
            val now = System.currentTimeMillis()
            if (now - lastAutoReportMs >= 12_000L) {
                lastAutoReportMs = now
                val topSeverity = result.boxes.maxByOrNull { it.confidencePercent }?.severity
                    ?: HazardSeverity.MODERATE
                val gps = _gpsTelemetry.value
                viewModelScope.launch {
                    val res = repository.reportHazard(
                        type = HazardType.POTHOLE,
                        severity = topSeverity,
                        latitude = gps.latitude,
                        longitude = gps.longitude,
                        roadName = "Secteur GPS (${String.format(Locale.US, "%.4f, %.4f", gps.latitude, gps.longitude)})",
                        description = "Détection caméra temps réel (Indice ${result.confidencePercent}%)",
                        confidence = result.confidencePercent,
                        source = DetectionSource.CAMERA_AUTO
                    )
                    if (res.isSuccess) {
                        _actionFeedback.value = "Nid-de-poule enregistré automatiquement sur la carte."
                        onNewAutoCapture(topSeverity)
                    } else {
                        _actionFeedback.value = res.exceptionOrNull()?.localizedMessage
                    }
                }
            }
        }
    }

    fun updateShockReading(reading: ShockReading) {
        _shockReading.value = reading
    }

    fun toggleAutoCapture(enabled: Boolean) {
        _autoCaptureEnabled.value = enabled
    }

    fun toggleAudioAlerts(enabled: Boolean) {
        _audioAlertsEnabled.value = enabled
    }

    fun setSensitivityLevel(level: Int) {
        _sensitivityLevel.value = level.coerceIn(1, 3)
    }

    fun clearFeedback() {
        _actionFeedback.value = null
    }

    fun showFeedback(message: String) {
        _actionFeedback.value = message
    }

    fun reportManualHazard(
        type: HazardType,
        severity: HazardSeverity,
        roadName: String,
        description: String,
        latitude: Double = _gpsTelemetry.value.latitude,
        longitude: Double = _gpsTelemetry.value.longitude,
        confidence: Int = 95,
        source: DetectionSource = DetectionSource.MANUAL_REPORT
    ) {
        viewModelScope.launch {
            val result = repository.reportHazard(
                type = type,
                severity = severity,
                latitude = latitude,
                longitude = longitude,
                roadName = roadName,
                description = description,
                confidence = confidence,
                source = source
            )
            _actionFeedback.value = if (result.isSuccess) {
                "${type.labelFr} signalé et partagé aux autres conducteurs."
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Échec du signalement."
            }
        }
    }

    fun confirmHazard(hazardId: String) {
        viewModelScope.launch {
            val res = repository.confirmHazard(hazardId)
            _actionFeedback.value = if (res.isSuccess) {
                "Confirmation enregistrée (+1)."
            } else {
                res.exceptionOrNull()?.localizedMessage ?: "Impossible de confirmer."
            }
        }
    }

    fun resolveHazard(hazardId: String) {
        viewModelScope.launch {
            val res = repository.resolveHazard(hazardId)
            _actionFeedback.value = if (res.isSuccess) {
                "Danger marqué comme résolu."
            } else {
                res.exceptionOrNull()?.localizedMessage ?: "Impossible de clôturer."
            }
        }
    }

    fun computeDetourRoute(
        destination: RoutePoint,
        destinationLabel: String,
        onComputed: (RoutePlan) -> Unit = {}
    ) {
        val gps = _gpsTelemetry.value
        val origin = RoutePoint(gps.latitude, gps.longitude)
        val hazards = (hazardsState.value as? UiState.Success)?.data ?: emptyList()

        _selectedDestination.value = destination
        val plan = RouteOptimizer.computeSafeRoute(
            origin = origin,
            destination = destination,
            originLabel = "Position GPS",
            destinationLabel = destinationLabel,
            hazards = hazards
        )
        _activeRoutePlan.value = plan
        onComputed(plan)

        viewModelScope.launch {
            repository.saveTripRecord(
                originLabel = plan.originLabel,
                destinationLabel = plan.destinationLabel,
                directDistanceMeters = plan.directDistanceMeters,
                reroutedDistanceMeters = plan.reroutedDistanceMeters,
                hazardsAvoided = plan.hazardsAvoided,
                safetyScore = plan.safetyScore
            )
        }
    }

    fun clearRoutePlan() {
        _activeRoutePlan.value = null
        _selectedDestination.value = null
    }

    fun saveAlertConfig(
        smsPhone: String,
        emailAddress: String,
        workzonePhone: String,
        workzoneEmail: String,
        autoAudioAlerts: Boolean,
        autoWorkzoneWarning: Boolean,
        alertRadiusMeters: Int,
        sensitivityLevel: Int
    ) {
        _audioAlertsEnabled.value = autoAudioAlerts
        _sensitivityLevel.value = sensitivityLevel.coerceIn(1, 3)
        viewModelScope.launch {
            val res = repository.saveAlertConfig(
                smsPhone = smsPhone,
                emailAddress = emailAddress,
                workzonePhone = workzonePhone,
                workzoneEmail = workzoneEmail,
                autoAudioAlerts = autoAudioAlerts,
                autoWorkzoneWarning = autoWorkzoneWarning,
                alertRadiusMeters = alertRadiusMeters,
                sensitivityLevel = sensitivityLevel
            )
            _actionFeedback.value = if (res.isSuccess) {
                "Paramètres d'alerte et contacts d'urgence enregistrés."
            } else {
                res.exceptionOrNull()?.localizedMessage ?: "Échec d'enregistrement."
            }
        }
    }

    fun logDispatchEvent(
        channel: DispatchChannel,
        recipient: String,
        subject: String,
        summary: String
    ) {
        val gps = _gpsTelemetry.value
        viewModelScope.launch {
            repository.logDispatch(
                channel = channel,
                recipient = recipient,
                subject = subject,
                messageSummary = summary,
                latitude = gps.latitude,
                longitude = gps.longitude
            )
        }
    }

    private fun computeSafetyStats(
        allHazards: List<RoadHazard>,
        trips: List<SafeTripRecord>
    ): SafetyStats {
        val active = allHazards.filter { it.hazardStatus == HazardStatus.ACTIVE }
        val resolved = allHazards.count { it.hazardStatus == HazardStatus.RESOLVED }
        val activePotholes = active.count { it.hazardType == HazardType.POTHOLE }
        val activeWorkzones = active.count { it.hazardType == HazardType.WORKZONE }
        val critical = active.count { it.hazardSeverity == HazardSeverity.CRITICAL }

        val totalPenalty = active.sumOf { it.hazardSeverity.weight * 3.0 }
        val iqr = (100.0 - totalPenalty).roundToInt().coerceIn(10, 100)

        val breakdown = HazardSeverity.entries.associateWith { sev ->
            active.count { it.hazardSeverity == sev }
        }

        val dayFormat = SimpleDateFormat("dd/MM", Locale.FRANCE)
        val cal = Calendar.getInstance()
        val last7Days = (6 downTo 0).map { offset ->
            val dayCal = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -offset) }
            val label = dayFormat.format(dayCal.time)
            val startOfDay = (dayCal.clone() as Calendar).apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val endOfDay = startOfDay + 86_400_000L

            val dayHazards = allHazards.filter { h ->
                val ts = h.createdAt?.toDate()?.time ?: System.currentTimeMillis()
                ts in startOfDay until endOfDay
            }
            DailyTrendPoint(
                dayLabel = label,
                potholesCount = dayHazards.count { it.hazardType == HazardType.POTHOLE },
                workzonesCount = dayHazards.count { it.hazardType == HazardType.WORKZONE },
                criticalCount = dayHazards.count { it.hazardSeverity == HazardSeverity.CRITICAL }
            )
        }

        val sectorHealth = active
            .groupBy { it.roadName.ifBlank { "Secteur GPS" } }
            .map { (road, list) ->
                val penalty = list.sumOf { it.hazardSeverity.weight * 7.0 }
                SectorHealthMetric(
                    sectorName = road,
                    safetyIndex = (100.0 - penalty).roundToInt().coerceIn(10, 100),
                    hazardCount = list.size
                )
            }
            .sortedBy { it.safetyIndex }
            .take(5)

        return SafetyStats(
            roadQualityIndex = iqr,
            totalActiveHazards = active.size,
            activePotholes = activePotholes,
            activeWorkzones = activeWorkzones,
            criticalHazards = critical,
            resolvedHazards = resolved,
            totalHazardsAvoided = trips.sumOf { it.hazardsAvoided.toInt() },
            totalTripsRerouted = trips.size,
            severityBreakdown = breakdown,
            dailyTrend = last7Days,
            sectorHealth = sectorHealth
        )
    }

    private companion object {
        const val TAG = "VigieRouteVM"
        const val STOP_TIMEOUT_MS = 5000L
    }
}
