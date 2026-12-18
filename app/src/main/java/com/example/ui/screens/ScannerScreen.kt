package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AddAlert
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Construction
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.model.DetectionFrameResult
import com.example.data.model.DetectionSource
import com.example.data.model.GpsTelemetry
import com.example.data.model.HazardSeverity
import com.example.data.model.HazardType
import com.example.data.model.ImminentAlert
import com.example.detection.PotholeFrameAnalyzer
import com.example.detection.ShockReading
import com.example.ui.components.DrawHudCornerBrackets
import com.example.ui.components.HazardStripeBar
import com.example.ui.components.ImminentDangerBanner
import com.example.ui.components.IndustrialCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.TelemetryBadge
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
import java.util.concurrent.Executors

@Composable
fun ScannerScreen(
    gpsTelemetry: GpsTelemetry,
    detectionFrame: DetectionFrameResult,
    shockReading: ShockReading,
    autoCaptureEnabled: Boolean,
    audioAlertsEnabled: Boolean,
    sensitivityLevel: Int,
    imminentAlerts: List<ImminentAlert>,
    onToggleAutoCapture: (Boolean) -> Unit,
    onToggleAudioAlerts: (Boolean) -> Unit,
    onSensitivityChange: (Int) -> Unit,
    onCameraFrameAnalyzed: (DetectionFrameResult) -> Unit,
    onManualReport: (HazardType, HazardSeverity, String, String, DetectionSource) -> Unit,
    onTriggerWorkzoneSos: (ImminentAlert?) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    var showReportDialog by remember { mutableStateOf(false) }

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
                onWarnWorkzoneClick = { onTriggerWorkzoneSos(imminentAlerts.first()) }
            )
        }

        // Camera Viewfinder + Industrial HUD Overlay
        Surface(
            color = SteelPlate,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(
                width = if (detectionFrame.potholeDetected) 2.dp else 1.dp,
                color = if (detectionFrame.potholeDetected) CriticalRed else BrushedBorder
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(310.dp)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (hasCameraPermission) {
                    CameraXRoadPreview(
                        sensitivityProvider = { sensitivityLevel },
                        onFrameResult = onCameraFrameAnalyzed,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(14.dp))
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(AsphaltBlack)
                            .padding(20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CameraAlt,
                                contentDescription = null,
                                tint = HazardYellow,
                                modifier = Modifier.size(40.dp)
                            )
                            Text(
                                text = "CAMÉRA DÉTECTION CHAUSSÉE",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = "Autorisez la caméra pour analyser la route en temps réel et détecter les nids-de-poule.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Button(
                                onClick = {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = HazardYellow,
                                    contentColor = OnHazardYellow
                                ),
                                modifier = Modifier.testTag("grant_camera_button")
                            ) {
                                Text("ACTIVER LA CAMÉRA", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }

                // HUD Reticle + Detected Pothole Bounding Boxes Overlay
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(14.dp)
                ) {
                    val bracketColor = if (detectionFrame.potholeDetected) CriticalRed else HazardYellow
                    DrawHudCornerBrackets(
                        scope = this,
                        color = bracketColor,
                        strokeWidthPx = 5f,
                        cornerLengthPx = 36f
                    )

                    // Road ROI Trapezoid Guide
                    val roiTop = size.height * 0.42f
                    val roiBottom = size.height * 0.92f
                    drawRect(
                        color = HazardYellow.copy(alpha = 0.25f),
                        topLeft = Offset(size.width * 0.12f, roiTop),
                        size = Size(size.width * 0.76f, roiBottom - roiTop),
                        style = Stroke(width = 2f)
                    )

                    // Detected anomalies
                    detectionFrame.boxes.forEach { box ->
                        val c = severityColor(box.severity)
                        val left = box.leftFraction * size.width
                        val top = box.topFraction * size.height
                        val w = (box.rightFraction - box.leftFraction) * size.width
                        val h = (box.bottomFraction - box.topFraction) * size.height
                        drawRect(
                            color = c.copy(alpha = 0.28f),
                            topLeft = Offset(left, top),
                            size = Size(w, h)
                        )
                        drawRect(
                            color = c,
                            topLeft = Offset(left, top),
                            size = Size(w, h),
                            style = Stroke(width = 4f)
                        )
                    }
                }

                // Top HUD Status Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = AsphaltBlack.copy(alpha = 0.84f),
                        border = BorderStroke(
                            1.dp,
                            if (detectionFrame.potholeDetected) CriticalRed else HazardYellow
                        ),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = if (detectionFrame.potholeDetected) {
                                "ALERTE NID-DE-POULE • ${detectionFrame.confidencePercent}%"
                            } else {
                                "RADAR OPTIQUE ACTIF"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (detectionFrame.potholeDetected) CriticalRed else HazardYellow,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }

                    Surface(
                        color = AsphaltBlack.copy(alpha = 0.84f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, BrushedBorder)
                    ) {
                        IconButton(
                            onClick = { onToggleAudioAlerts(!audioAlertsEnabled) },
                            modifier = Modifier.testTag("toggle_audio_button")
                        ) {
                            Icon(
                                imageVector = if (audioAlertsEnabled) {
                                    Icons.AutoMirrored.Filled.VolumeUp
                                } else {
                                    Icons.AutoMirrored.Filled.VolumeOff
                                },
                                contentDescription = stringResource(id = R.string.cd_audio_toggle),
                                tint = if (audioAlertsEnabled) HazardYellow else TextSecondary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                // Bottom HUD Telemetry Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(AsphaltBlack.copy(alpha = 0.80f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "RUGOSITÉ : ${detectionFrame.roadRoughnessIndex}/100",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (detectionFrame.roadRoughnessIndex > 55) SafetyOrange else SafeEmerald
                    )
                    Text(
                        text = String.format(
                            Locale.US,
                            "%.4f, %.4f",
                            gpsTelemetry.latitude,
                            gpsTelemetry.longitude
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = BlueprintCyan
                    )
                }
            }
        }

        // Live Telemetry Metrics Grid
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TelemetryBadge(
                label = "Vitesse GPS",
                value = "${gpsTelemetry.speedKmh.toInt()} km/h",
                accentColor = BlueprintCyan,
                icon = Icons.Filled.Speed,
                modifier = Modifier.weight(1f)
            )
            TelemetryBadge(
                label = "Choc G-Force",
                value = String.format(Locale.US, "%.1f m/s²", shockReading.peakAccelerationMs2),
                accentColor = if (shockReading.impactDetected) CriticalRed else HazardYellow,
                icon = Icons.Filled.Sensors,
                modifier = Modifier.weight(1f)
            )
            TelemetryBadge(
                label = "Fix GPS",
                value = if (gpsTelemetry.hasLiveFix) "±${gpsTelemetry.accuracyMeters.toInt()}m" else "En attente",
                accentColor = if (gpsTelemetry.hasLiveFix) SafeEmerald else TextSecondary,
                icon = Icons.Filled.GpsFixed,
                modifier = Modifier.weight(1f)
            )
        }

        // Detection Controls & Sensitivity
        IndustrialCard {
            SectionHeader(
                title = "Paramètres Détection Temps Réel",
                subtitle = "Enregistrement auto sur la carte collaborative & alertes sonores"
            )
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Capture & partage automatique GPS",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary
                    )
                    Text(
                        text = "Publie tout nid-de-poule confirmé sur la carte commune",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                Switch(
                    checked = autoCaptureEnabled,
                    onCheckedChange = onToggleAutoCapture,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = OnHazardYellow,
                        checkedTrackColor = HazardYellow
                    ),
                    modifier = Modifier.testTag("auto_capture_switch")
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "SENSIBILITÉ OPTIQUE",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(1 to "Faible", 2 to "Standard", 3 to "Haute").forEach { (level, label) ->
                    val selected = sensitivityLevel == level
                    FilterChip(
                        selected = selected,
                        onClick = { onSensitivityChange(level) },
                        label = {
                            Text(
                                text = label.uppercase(),
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = HazardYellow,
                            selectedLabelColor = OnHazardYellow,
                            containerColor = CarbonSurface,
                            labelColor = TextSecondary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("sensitivity_chip_$level")
                    )
                }
            }
        }

        // Quick Field Actions (Manual Report + Workzone SOS)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = { showReportDialog = true },
                colors = ButtonDefaults.buttonColors(
                    containerColor = HazardYellow,
                    contentColor = OnHazardYellow
                ),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(vertical = 14.dp, horizontal = 12.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("manual_report_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.AddAlert,
                    contentDescription = stringResource(id = R.string.cd_manual_report),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("SIGNALER DANGER", style = MaterialTheme.typography.labelLarge)
            }

            OutlinedButton(
                onClick = { onTriggerWorkzoneSos(imminentAlerts.firstOrNull()) },
                border = BorderStroke(1.5.dp, SafetyOrange),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = SafetyOrange.copy(alpha = 0.14f),
                    contentColor = SafetyOrange
                ),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(vertical = 14.dp, horizontal = 12.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("sos_workzone_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Construction,
                    contentDescription = stringResource(id = R.string.cd_sos_workzone),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("ALERTER CHANTIER", style = MaterialTheme.typography.labelLarge)
            }
        }

        HazardStripeBar(height = 6.dp)
    }

    if (showReportDialog) {
        QuickHazardReportDialog(
            onDismiss = { showReportDialog = false },
            onSubmit = { type, severity, road, desc ->
                onManualReport(type, severity, road, desc, DetectionSource.MANUAL_REPORT)
                showReportDialog = false
            }
        )
    }
}

@Composable
private fun CameraXRoadPreview(
    sensitivityProvider: () -> Int,
    onFrameResult: (DetectionFrameResult) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }

    DisposableEffect(lifecycleOwner) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        val listener = Runnable {
            try {
                val cameraProvider = cameraProviderFuture.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val imageAnalysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also { analysis ->
                        analysis.setAnalyzer(
                            analysisExecutor,
                            PotholeFrameAnalyzer(
                                getSensitivityLevel = sensitivityProvider,
                                onResult = onFrameResult
                            )
                        )
                    }
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    imageAnalysis
                )
            } catch (_: Exception) {
            }
        }
        cameraProviderFuture.addListener(listener, ContextCompat.getMainExecutor(context))
        onDispose {
            try {
                cameraProviderFuture.get().unbindAll()
            } catch (_: Exception) {
            }
            analysisExecutor.shutdown()
        }
    }

    AndroidView(
        factory = { previewView },
        modifier = modifier
    )
}

@Composable
fun QuickHazardReportDialog(
    onDismiss: () -> Unit,
    onSubmit: (HazardType, HazardSeverity, String, String) -> Unit
) {
    var selectedType by remember { mutableStateOf(HazardType.POTHOLE) }
    var selectedSeverity by remember { mutableStateOf(HazardSeverity.SEVERE) }
    var roadName by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SteelPlate,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.Warning, contentDescription = null, tint = HazardYellow)
                Text("NOUVEAU SIGNALEMENT", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("TYPE DE DANGER", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(HazardType.POTHOLE, HazardType.WORKZONE).forEach { type ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = { selectedType = type },
                            label = { Text(type.labelFr, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(HazardType.SUBSIDENCE, HazardType.DEBRIS).forEach { type ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = { selectedType = type },
                            label = { Text(type.labelFr, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Text("GRAVITÉ", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HazardSeverity.entries.forEach { sev ->
                        FilterChip(
                            selected = selectedSeverity == sev,
                            onClick = { selectedSeverity = sev },
                            label = { Text(sev.labelFr, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                OutlinedTextField(
                    value = roadName,
                    onValueChange = { roadName = it },
                    label = { Text("Nom de la voie / Secteur") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("report_road_input")
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Observations (profondeur, emprise chantier)") },
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("report_desc_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSubmit(
                        selectedType,
                        selectedSeverity,
                        roadName.ifBlank { "Axe routier principal" },
                        description.ifBlank { "Signalement terrain VigieRoute" }
                    )
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = HazardYellow,
                    contentColor = OnHazardYellow
                ),
                modifier = Modifier.testTag("confirm_report_button")
            ) {
                Text("PUBLIER", style = MaterialTheme.typography.labelLarge)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("ANNULER", color = TextSecondary)
            }
        }
    )
}
