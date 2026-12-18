package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Construction
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.DetectionSource
import com.example.data.model.GpsTelemetry
import com.example.data.model.HazardSeverity
import com.example.data.model.HazardStatus
import com.example.data.model.HazardType
import com.example.data.model.ImminentAlert
import com.example.data.model.RoadHazard
import com.example.data.model.RoutePlan
import com.example.data.model.RoutePoint
import com.example.location.GeoUtils
import com.example.reports.NotificationDispatcher
import com.example.ui.UiState
import com.example.ui.components.ImminentDangerBanner
import com.example.ui.components.IndustrialCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SeverityPill
import com.example.ui.components.hazardTypeColor
import com.example.ui.components.severityColor
import com.example.ui.theme.AsphaltBlack
import com.example.ui.theme.BlueprintCyan
import com.example.ui.theme.BrushedBorder
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CriticalRed
import com.example.ui.theme.HazardYellow
import com.example.ui.theme.OnHazardYellow
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.SafetyOrange
import com.example.ui.theme.SteelPlate
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale
import kotlin.math.cos
import kotlin.math.pow

private enum class MapTapMode {
    INSPECT,
    DROP_HAZARD,
    SET_DESTINATION
}

@Composable
fun MapRouteScreen(
    currentUserId: String,
    gpsTelemetry: GpsTelemetry,
    hazardsState: UiState<List<RoadHazard>>,
    activeRoutePlan: RoutePlan?,
    imminentAlerts: List<ImminentAlert>,
    onConfirmHazard: (String) -> Unit,
    onResolveHazard: (String) -> Unit,
    onAddHazardAtLocation: (HazardType, HazardSeverity, Double, Double, String, String) -> Unit,
    onComputeRoute: (RoutePoint, String) -> Unit,
    onClearRoute: () -> Unit,
    onWarnWorkzone: (ImminentAlert?) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val hazards = (hazardsState as? UiState.Success)?.data ?: emptyList()
    val activeHazards = remember(hazards) {
        hazards.filter { it.hazardStatus == HazardStatus.ACTIVE }
    }

    var zoomLevel by remember { mutableFloatStateOf(1.0f) }
    var panLatOffset by remember { mutableStateOf(0.0) }
    var panLngOffset by remember { mutableStateOf(0.0) }
    var tapMode by remember { mutableStateOf(MapTapMode.INSPECT) }
    var selectedHazard by remember { mutableStateOf<RoadHazard?>(null) }
    var pendingPinPoint by remember { mutableStateOf<RoutePoint?>(null) }
    var showTypeFilter by remember { mutableStateOf<HazardType?>(null) }

    val filteredHazards = remember(activeHazards, showTypeFilter) {
        if (showTypeFilter == null) activeHazards
        else activeHazards.filter { it.hazardType == showTypeFilter }
    }

    val centerLat = gpsTelemetry.latitude + panLatOffset
    val centerLng = gpsTelemetry.longitude + panLngOffset
    // Base span ~ 0.024 deg (~2.6km) divided by zoomLevel
    val latSpan = 0.024 / zoomLevel.toDouble()
    val cosLat = cos(Math.toRadians(centerLat)).coerceAtLeast(0.25)
    val lngSpan = latSpan / cosLat

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (imminentAlerts.isNotEmpty()) {
            ImminentDangerBanner(
                alert = imminentAlerts.first(),
                onWarnWorkzoneClick = { onWarnWorkzone(imminentAlerts.first()) }
            )
        }

        // Map Mode Selector Chips
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = tapMode == MapTapMode.INSPECT,
                onClick = { tapMode = MapTapMode.INSPECT },
                label = { Text("Inspecter", style = MaterialTheme.typography.labelMedium) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = HazardYellow,
                    selectedLabelColor = OnHazardYellow
                ),
                modifier = Modifier.weight(1f)
            )
            FilterChip(
                selected = tapMode == MapTapMode.DROP_HAZARD,
                onClick = { tapMode = MapTapMode.DROP_HAZARD },
                label = { Text("Poser Danger", style = MaterialTheme.typography.labelMedium) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = SafetyOrange,
                    selectedLabelColor = TextPrimary
                ),
                modifier = Modifier.weight(1f)
            )
            FilterChip(
                selected = tapMode == MapTapMode.SET_DESTINATION,
                onClick = { tapMode = MapTapMode.SET_DESTINATION },
                label = { Text("Destination", style = MaterialTheme.typography.labelMedium) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = BlueprintCyan,
                    selectedLabelColor = OnHazardYellow
                ),
                modifier = Modifier.weight(1f)
            )
        }

        // Tactical Radar & Hazard Map Canvas
        Surface(
            color = AsphaltBlack,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, BrushedBorder),
            modifier = Modifier
                .fillMaxWidth()
                .height(330.dp)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(14.dp))
                        .pointerInput(centerLat, centerLng, latSpan, lngSpan, filteredHazards, tapMode) {
                            detectTapGestures { tapOffset ->
                                val w = size.width.toFloat().coerceAtLeast(1f)
                                val h = size.height.toFloat().coerceAtLeast(1f)
                                val tappedLng = centerLng + ((tapOffset.x / w) - 0.5) * lngSpan
                                val tappedLat = centerLat - ((tapOffset.y / h) - 0.5) * latSpan

                                when (tapMode) {
                                    MapTapMode.DROP_HAZARD -> {
                                        pendingPinPoint = RoutePoint(tappedLat, tappedLng)
                                    }
                                    MapTapMode.SET_DESTINATION -> {
                                        onComputeRoute(
                                            RoutePoint(tappedLat, tappedLng),
                                            String.format(
                                                Locale.US,
                                                "Point (%.4f, %.4f)",
                                                tappedLat,
                                                tappedLng
                                            )
                                        )
                                        tapMode = MapTapMode.INSPECT
                                    }
                                    MapTapMode.INSPECT -> {
                                        val hit = filteredHazards.minByOrNull { hz ->
                                            val hx = (((hz.longitude - centerLng) / lngSpan) + 0.5) * w
                                            val hy = (0.5 - ((hz.latitude - centerLat) / latSpan)) * h
                                            val dx = hx - tapOffset.x
                                            val dy = hy - tapOffset.y
                                            dx * dx + dy * dy
                                        }
                                        if (hit != null) {
                                            val hx = (((hit.longitude - centerLng) / lngSpan) + 0.5) * w
                                            val hy = (0.5 - ((hit.latitude - centerLat) / latSpan)) * h
                                            val distSq = (hx - tapOffset.x).pow(2) + (hy - tapOffset.y).pow(2)
                                            selectedHazard = if (distSq <= 48f.pow(2)) hit else null
                                        } else {
                                            selectedHazard = null
                                        }
                                    }
                                }
                            }
                        }
                        .pointerInput(latSpan, lngSpan) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                val w = size.width.toFloat().coerceAtLeast(1f)
                                val h = size.height.toFloat().coerceAtLeast(1f)
                                panLngOffset -= (dragAmount.x / w) * lngSpan
                                panLatOffset += (dragAmount.y / h) * latSpan
                            }
                        }
                ) {
                    val w = size.width
                    val h = size.height

                    fun toCanvas(lat: Double, lng: Double): Offset {
                        val x = (((lng - centerLng) / lngSpan) + 0.5) * w
                        val y = (0.5 - ((lat - centerLat) / latSpan)) * h
                        return Offset(x.toFloat(), y.toFloat())
                    }

                    // Background industrial blueprint grid
                    val gridCols = 8
                    val gridRows = 8
                    for (i in 1 until gridCols) {
                        val gx = (w / gridCols) * i
                        drawLine(BrushedBorder.copy(alpha = 0.35f), Offset(gx, 0f), Offset(gx, h), 1f)
                    }
                    for (j in 1 until gridRows) {
                        val gy = (h / gridRows) * j
                        drawLine(BrushedBorder.copy(alpha = 0.35f), Offset(0f, gy), Offset(w, gy), 1f)
                    }

                    // GPS concentric radar rings
                    val gpsPt = toCanvas(gpsTelemetry.latitude, gpsTelemetry.longitude)
                    listOf(0.18f, 0.36f, 0.54f).forEach { radiusFactor ->
                        drawCircle(
                            color = BlueprintCyan.copy(alpha = 0.16f),
                            radius = w * radiusFactor,
                            center = gpsPt,
                            style = Stroke(width = 1.5f)
                        )
                    }

                    // Route comparison: Direct (dashed red/orange) vs Safe Detour (cyan/emerald)
                    if (activeRoutePlan != null && activeRoutePlan.directPath.size >= 2) {
                        val directPath = Path().apply {
                            activeRoutePlan.directPath.forEachIndexed { idx, pt ->
                                val c = toCanvas(pt.latitude, pt.longitude)
                                if (idx == 0) moveTo(c.x, c.y) else lineTo(c.x, c.y)
                            }
                        }
                        drawPath(
                            path = directPath,
                            color = CriticalRed.copy(alpha = 0.72f),
                            style = Stroke(
                                width = 5f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
                            )
                        )

                        val safePath = Path().apply {
                            activeRoutePlan.safePath.forEachIndexed { idx, pt ->
                                val c = toCanvas(pt.latitude, pt.longitude)
                                if (idx == 0) moveTo(c.x, c.y) else lineTo(c.x, c.y)
                            }
                        }
                        drawPath(
                            path = safePath,
                            color = SafeEmerald,
                            style = Stroke(width = 8f, cap = StrokeCap.Round)
                        )

                        val destPt = activeRoutePlan.safePath.last()
                        val destOffset = toCanvas(destPt.latitude, destPt.longitude)
                        drawCircle(color = BlueprintCyan, radius = 14f, center = destOffset)
                        drawCircle(color = AsphaltBlack, radius = 6f, center = destOffset)
                    }

                    // Hazard heat zones & markers
                    filteredHazards.forEach { hz ->
                        val c = toCanvas(hz.latitude, hz.longitude)
                        val sevColor = severityColor(hz.hazardSeverity)
                        val typeColor = hazardTypeColor(hz.hazardType)

                        // Danger aura
                        drawCircle(
                            color = sevColor.copy(alpha = 0.18f),
                            radius = if (hz.hazardSeverity == HazardSeverity.CRITICAL) 44f else 30f,
                            center = c
                        )

                        if (hz.hazardType == HazardType.WORKZONE) {
                            // Construction diamond/triangle marker
                            val diamond = Path().apply {
                                moveTo(c.x, c.y - 16f)
                                lineTo(c.x + 15f, c.y)
                                lineTo(c.x, c.y + 16f)
                                lineTo(c.x - 15f, c.y)
                                close()
                            }
                            drawPath(diamond, color = HazardYellow)
                            drawPath(diamond, color = AsphaltBlack, style = Stroke(width = 3f))
                        } else {
                            drawCircle(color = sevColor, radius = 13f, center = c)
                            drawCircle(color = typeColor, radius = 7f, center = c)
                        }

                        if (selectedHazard?.id == hz.id) {
                            drawCircle(
                                color = Color.White,
                                radius = 22f,
                                center = c,
                                style = Stroke(width = 3f)
                            )
                        }
                    }

                    // Live Vehicle GPS Beacon
                    drawCircle(color = BlueprintCyan.copy(alpha = 0.25f), radius = 26f, center = gpsPt)
                    drawCircle(color = BlueprintCyan, radius = 11f, center = gpsPt)
                    drawCircle(color = Color.White, radius = 4.5f, center = gpsPt)
                }

                // Top-left Legend / Status Pill
                Surface(
                    color = AsphaltBlack.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, BrushedBorder),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                ) {
                    Text(
                        text = when (tapMode) {
                            MapTapMode.INSPECT -> "${filteredHazards.size} DANGER(S) ACTIF(S)"
                            MapTapMode.DROP_HAZARD -> "TOUCHEZ LA CARTE POUR SIGNALER"
                            MapTapMode.SET_DESTINATION -> "TOUCHEZ POUR DÉFINIR LA DESTINATION"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = HazardYellow,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }

                // Right-side Map Controls (Zoom In, Zoom Out, Recenter GPS)
                Column(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MapControlButton(
                        icon = Icons.Filled.Add,
                        contentDescription = stringResource(id = R.string.cd_zoom_in),
                        onClick = { zoomLevel = (zoomLevel * 1.4f).coerceAtMost(6f) },
                        testTag = "map_zoom_in"
                    )
                    MapControlButton(
                        icon = Icons.Filled.Remove,
                        contentDescription = stringResource(id = R.string.cd_zoom_out),
                        onClick = { zoomLevel = (zoomLevel / 1.4f).coerceAtLeast(0.35f) },
                        testTag = "map_zoom_out"
                    )
                    MapControlButton(
                        icon = Icons.Filled.MyLocation,
                        contentDescription = stringResource(id = R.string.cd_center_gps),
                        onClick = {
                            panLatOffset = 0.0
                            panLngOffset = 0.0
                            zoomLevel = 1.0f
                        },
                        testTag = "map_center_gps"
                    )
                }
            }
        }

        // Selected Hazard Detail Inspector Card
        selectedHazard?.let { hazard ->
            val distM = GeoUtils.distanceMeters(
                gpsTelemetry.latitude,
                gpsTelemetry.longitude,
                hazard.latitude,
                hazard.longitude
            )
            IndustrialCard(borderColor = severityColor(hazard.hazardSeverity)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (hazard.hazardType == HazardType.WORKZONE) {
                                Icons.Filled.Construction
                            } else {
                                Icons.Filled.Warning
                            },
                            contentDescription = null,
                            tint = hazardTypeColor(hazard.hazardType)
                        )
                        Text(
                            text = hazard.hazardType.labelFr.uppercase(),
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }
                    SeverityPill(severity = hazard.hazardSeverity)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "${hazard.roadName} • à $distM m • ${hazard.confirmations} confirmation(s)",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                if (hazard.description.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = hazard.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onConfirmHazard(hazard.id) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.ThumbUp, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("CONFIRMER", style = MaterialTheme.typography.labelMedium)
                    }
                    if (hazard.userId == currentUserId) {
                        Button(
                            onClick = {
                                onResolveHazard(hazard.id)
                                selectedHazard = null
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SafeEmerald,
                                contentColor = OnHazardYellow
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("RÉSOLU", style = MaterialTheme.typography.labelMedium)
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                NotificationDispatcher.openExternalMaps(
                                    context,
                                    hazard.latitude,
                                    hazard.longitude,
                                    hazard.roadName
                                )
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("GPS", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        // Route Avoidance & Rerouting Card
        IndustrialCard(borderColor = BlueprintCyan) {
            SectionHeader(
                title = "Contournement des pires zones",
                subtitle = "Recalcule un itinéraire évitant nids-de-poule sévères et chantiers",
                badge = if (activeRoutePlan != null) "TRAJET ACTIF" else "PRÊT"
            )
            Spacer(modifier = Modifier.height(10.dp))

            if (activeRoutePlan != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RouteMetricBox(
                        label = "Trajet Direct",
                        value = "${activeRoutePlan.directDistanceMeters} m",
                        sub = "Risque ${activeRoutePlan.directRiskScore}",
                        color = CriticalRed,
                        modifier = Modifier.weight(1f)
                    )
                    RouteMetricBox(
                        label = "Trajet Sécurisé",
                        value = "${activeRoutePlan.reroutedDistanceMeters} m",
                        sub = "Score ${activeRoutePlan.safetyScore}/100",
                        color = SafeEmerald,
                        modifier = Modifier.weight(1f)
                    )
                    RouteMetricBox(
                        label = "Zones Évitées",
                        value = "${activeRoutePlan.hazardsAvoided}",
                        sub = "Dangers contournés",
                        color = HazardYellow,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onClearRoute,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("clear_route_button")
                ) {
                    Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("EFFACER L'ITINÉRAIRE", style = MaterialTheme.typography.labelMedium)
                }
            } else {
                Text(
                    text = "Sélectionnez un axe ou passez en mode « Destination » sur la carte pour tracer la déviation la plus sûre.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            onComputeRoute(
                                RoutePoint(
                                    gpsTelemetry.latitude + 0.011,
                                    gpsTelemetry.longitude + 0.012
                                ),
                                "Zone Nord-Est (+1.5 km)"
                            )
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BlueprintCyan,
                            contentColor = OnHazardYellow
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("compute_detour_ne_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.AltRoute, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("AXE NORD-EST", style = MaterialTheme.typography.labelMedium)
                    }
                    Button(
                        onClick = {
                            onComputeRoute(
                                RoutePoint(
                                    gpsTelemetry.latitude - 0.010,
                                    gpsTelemetry.longitude + 0.014
                                ),
                                "Périphérique Sud-Est (+1.6 km)"
                            )
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = HazardYellow,
                            contentColor = OnHazardYellow
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("compute_detour_se_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.AltRoute, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("AXE SUD-EST", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        // Collaborative Feed / Filter
        IndustrialCard {
            SectionHeader(
                title = "Carte Collaborative (${activeHazards.size})",
                subtitle = "Signalements en temps réel partagés par les conducteurs"
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = showTypeFilter == null,
                    onClick = { showTypeFilter = null },
                    label = { Text("Tous", style = MaterialTheme.typography.labelSmall) }
                )
                FilterChip(
                    selected = showTypeFilter == HazardType.POTHOLE,
                    onClick = { showTypeFilter = HazardType.POTHOLE },
                    label = { Text("Nids-de-poule", style = MaterialTheme.typography.labelSmall) }
                )
                FilterChip(
                    selected = showTypeFilter == HazardType.WORKZONE,
                    onClick = { showTypeFilter = HazardType.WORKZONE },
                    label = { Text("Chantiers", style = MaterialTheme.typography.labelSmall) }
                )
            }
            Spacer(modifier = Modifier.height(8.dp))

            when (hazardsState) {
                is UiState.Loading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = HazardYellow)
                    }
                }
                is UiState.Error -> {
                    Text(
                        text = hazardsState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = CriticalRed
                    )
                }
                is UiState.Success -> {
                    if (filteredHazards.isEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Filled.AddLocationAlt, contentDescription = null, tint = HazardYellow)
                            Text(
                                text = "Aucun danger signalé dans cette catégorie. Utilisez le Radar Caméra ou le mode « Poser Danger » sur la carte.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            filteredHazards.take(8).forEach { hz ->
                                val dist = GeoUtils.distanceMeters(
                                    gpsTelemetry.latitude,
                                    gpsTelemetry.longitude,
                                    hz.latitude,
                                    hz.longitude
                                )
                                Surface(
                                    onClick = { selectedHazard = hz },
                                    color = CarbonSurface,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, BrushedBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${hz.hazardType.labelFr} • ${hz.roadName}",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = TextPrimary
                                            )
                                            Text(
                                                text = "${dist} m • ${hz.confirmations} confirmation(s) • ${hz.detectionSource.labelFr}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = TextSecondary
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        SeverityPill(severity = hz.hazardSeverity)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingPinPoint?.let { pin ->
        QuickHazardReportDialog(
            onDismiss = { pendingPinPoint = null },
            onSubmit = { type, severity, road, desc ->
                onAddHazardAtLocation(
                    type,
                    severity,
                    pin.latitude,
                    pin.longitude,
                    road,
                    desc
                )
                pendingPinPoint = null
                tapMode = MapTapMode.INSPECT
            }
        )
    }
}

@Composable
private fun MapControlButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        color = SteelPlate.copy(alpha = 0.92f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, BrushedBorder)
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier.testTag(testTag)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = HazardYellow,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun RouteMetricBox(
    label: String,
    value: String,
    sub: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = CarbonSurface,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(text = label.uppercase(), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Text(text = value, style = MaterialTheme.typography.titleMedium, color = color, fontWeight = FontWeight.Bold)
            Text(text = sub, style = MaterialTheme.typography.labelSmall, color = TextPrimary)
        }
    }
}
