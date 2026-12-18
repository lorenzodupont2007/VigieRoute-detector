package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class HazardType(val labelFr: String, val shortCode: String) {
    POTHOLE("Nid-de-poule", "NDP"),
    WORKZONE("Chantier routier", "CHT"),
    SUBSIDENCE("Affaissement", "AFF"),
    DEBRIS("Débris / Obstacle", "DEB");

    companion object {
        fun fromRaw(raw: String?): HazardType =
            entries.firstOrNull { it.name == raw } ?: POTHOLE
    }
}

enum class HazardSeverity(val labelFr: String, val weight: Double) {
    LOW("Faible", 1.0),
    MODERATE("Modéré", 2.5),
    SEVERE("Sévère", 5.0),
    CRITICAL("Critique", 10.0);

    companion object {
        fun fromRaw(raw: String?): HazardSeverity =
            entries.firstOrNull { it.name == raw } ?: MODERATE
    }
}

enum class HazardStatus(val labelFr: String) {
    ACTIVE("Actif"),
    RESOLVED("Résolu");

    companion object {
        fun fromRaw(raw: String?): HazardStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

enum class DetectionSource(val labelFr: String) {
    CAMERA_AUTO("Caméra Temps Réel"),
    MANUAL_REPORT("Signalement Manuel"),
    SENSOR_IMPACT("Choc Accéléromètre");

    companion object {
        fun fromRaw(raw: String?): DetectionSource =
            entries.firstOrNull { it.name == raw } ?: MANUAL_REPORT
    }
}

enum class DispatchChannel(val labelFr: String) {
    SMS("SMS Instantané"),
    EMAIL("E-mail Autorités"),
    WORKZONE_SOS("Alerte Chantier"),
    PDF_EXPORT("Export PDF")
}

@Keep
@IgnoreExtraProperties
data class RoadHazard(
    @DocumentId val id: String = "",
    val userId: String = "",
    val type: String = HazardType.POTHOLE.name,
    val severity: String = HazardSeverity.MODERATE.name,
    val status: String = HazardStatus.ACTIVE.name,
    val visibility: String = "PUBLIC",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val roadName: String = "",
    val description: String = "",
    val confidence: Long = 0L,
    val confirmations: Long = 1L,
    val source: String = DetectionSource.MANUAL_REPORT.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val hazardType: HazardType get() = HazardType.fromRaw(type)
    val hazardSeverity: HazardSeverity get() = HazardSeverity.fromRaw(severity)
    val hazardStatus: HazardStatus get() = HazardStatus.fromRaw(status)
    val detectionSource: DetectionSource get() = DetectionSource.fromRaw(source)
}

@Keep
@IgnoreExtraProperties
data class AlertConfig(
    @DocumentId val id: String = "",
    val userId: String = "",
    val smsPhone: String = "",
    val emailAddress: String = "",
    val workzonePhone: String = "",
    val workzoneEmail: String = "",
    val autoAudioAlerts: Boolean = true,
    val autoWorkzoneWarning: Boolean = true,
    val alertRadiusMeters: Long = 250L,
    val sensitivityLevel: Long = 2L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DispatchLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val channel: String = DispatchChannel.SMS.name,
    val recipient: String = "",
    val subject: String = "",
    val messageSummary: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SafeTripRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val originLabel: String = "",
    val destinationLabel: String = "",
    val directDistanceMeters: Long = 0L,
    val reroutedDistanceMeters: Long = 0L,
    val hazardsAvoided: Long = 0L,
    val safetyScore: Long = 100L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class GpsTelemetry(
    val latitude: Double = 48.8566,
    val longitude: Double = 2.3522,
    val speedKmh: Float = 0f,
    val accuracyMeters: Float = 12f,
    val bearingDegrees: Float = 0f,
    val hasLiveFix: Boolean = false,
    val updatedAtMs: Long = 0L
)

data class DetectedCandidateBox(
    val leftFraction: Float,
    val topFraction: Float,
    val rightFraction: Float,
    val bottomFraction: Float,
    val confidencePercent: Int,
    val severity: HazardSeverity
)

data class DetectionFrameResult(
    val potholeDetected: Boolean = false,
    val confidencePercent: Int = 0,
    val roadRoughnessIndex: Int = 0,
    val darkAnomalyRatio: Float = 0f,
    val edgeContrastScore: Float = 0f,
    val boxes: List<DetectedCandidateBox> = emptyList(),
    val analyzedAtMs: Long = 0L
)

data class RoutePoint(
    val latitude: Double,
    val longitude: Double
)

data class RoutePlan(
    val originLabel: String,
    val destinationLabel: String,
    val directPath: List<RoutePoint>,
    val safePath: List<RoutePoint>,
    val directDistanceMeters: Int,
    val reroutedDistanceMeters: Int,
    val hazardsAvoided: Int,
    val directRiskScore: Int,
    val safeRiskScore: Int,
    val safetyScore: Int
)

data class ImminentAlert(
    val hazard: RoadHazard,
    val distanceMeters: Int
)

data class DailyTrendPoint(
    val dayLabel: String,
    val potholesCount: Int,
    val workzonesCount: Int,
    val criticalCount: Int
)

data class SectorHealthMetric(
    val sectorName: String,
    val safetyIndex: Int,
    val hazardCount: Int
)

data class SafetyStats(
    val roadQualityIndex: Int = 100,
    val totalActiveHazards: Int = 0,
    val activePotholes: Int = 0,
    val activeWorkzones: Int = 0,
    val criticalHazards: Int = 0,
    val resolvedHazards: Int = 0,
    val totalHazardsAvoided: Int = 0,
    val totalTripsRerouted: Int = 0,
    val severityBreakdown: Map<HazardSeverity, Int> = emptyMap(),
    val dailyTrend: List<DailyTrendPoint> = emptyList(),
    val sectorHealth: List<SectorHealthMetric> = emptyList()
)
