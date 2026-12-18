package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Construction
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.auth.AuthScreen
import com.example.auth.authStateFlow
import com.example.auth.signOutUser
import com.example.data.firebase.VigieRouteRepository
import com.example.data.model.DispatchChannel
import com.example.data.model.HazardType
import com.example.data.model.ImminentAlert
import com.example.detection.HazardAudioAlertManager
import com.example.detection.RoadShockSensorMonitor
import com.example.location.LocationTracker
import com.example.reports.NotificationDispatcher
import com.example.ui.components.HazardStripeBar
import com.example.ui.screens.AlertsPdfScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.MapRouteScreen
import com.example.ui.screens.ScannerScreen
import com.example.ui.theme.AsphaltBlack
import com.example.ui.theme.BrushedBorder
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.HazardYellow
import com.example.ui.theme.OnHazardYellow
import com.example.ui.theme.SteelPlate
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.collectLatest

private data class NavDestination(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector,
    val testTag: String
)

private val VigieDestinations = listOf(
    NavDestination("scanner", R.string.nav_scanner, Icons.Filled.CameraAlt, "nav_scanner"),
    NavDestination("map", R.string.nav_map, Icons.Filled.Map, "nav_map"),
    NavDestination("dashboard", R.string.nav_dashboard, Icons.Filled.Analytics, "nav_dashboard"),
    NavDestination("alerts", R.string.nav_alerts, Icons.Filled.NotificationsActive, "nav_alerts")
)

@Composable
fun VigieRouteRoot(auth: FirebaseAuth = Firebase.auth) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            AuthenticatedVigieRouteShell(
                currentUserId = user.uid,
                operatorEmail = user.email.orEmpty()
            )
        }
    }
}

@Composable
private fun AuthenticatedVigieRouteShell(
    currentUserId: String,
    operatorEmail: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: VigieRouteViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                VigieRouteViewModel(
                    repository = VigieRouteRepository(db),
                    currentUserId = currentUserId,
                    operatorEmail = operatorEmail
                )
            }
        }
    )

    val audioManager = remember(context) { HazardAudioAlertManager(context) }
    DisposableEffect(audioManager) {
        onDispose { audioManager.release() }
    }

    // Request Location + Notification permissions cleanly on entry
    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        hasLocationPermission =
            grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
    }

    LaunchedEffect(Unit) {
        val toRequest = buildList {
            if (!hasLocationPermission) {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
                add(Manifest.permission.ACCESS_COARSE_LOCATION)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (toRequest.isNotEmpty()) {
            permissionsLauncher.launch(toRequest.toTypedArray())
        }
    }

    // Real-time GPS tracking flow
    val locationTracker = remember(context) { LocationTracker(context) }
    LaunchedEffect(hasLocationPermission) {
        if (hasLocationPermission) {
            locationTracker.observeLocationUpdates().collectLatest { telemetry ->
                viewModel.updateGpsTelemetry(telemetry)
            }
        }
    }

    // Real-time Accelerometer bump monitor
    val shockMonitor = remember(context) { RoadShockSensorMonitor(context) }
    LaunchedEffect(Unit) {
        shockMonitor.observeShockReadings().collectLatest { reading ->
            viewModel.updateShockReading(reading)
        }
    }

    val gpsTelemetry by viewModel.gpsTelemetry.collectAsStateWithLifecycle()
    val detectionFrame by viewModel.detectionFrame.collectAsStateWithLifecycle()
    val shockReading by viewModel.shockReading.collectAsStateWithLifecycle()
    val autoCaptureEnabled by viewModel.autoCaptureEnabled.collectAsStateWithLifecycle()
    val audioAlertsEnabled by viewModel.audioAlertsEnabled.collectAsStateWithLifecycle()
    val sensitivityLevel by viewModel.sensitivityLevel.collectAsStateWithLifecycle()
    val hazardsState by viewModel.hazardsState.collectAsStateWithLifecycle()
    val alertConfig by viewModel.alertConfigState.collectAsStateWithLifecycle()
    val dispatchLogsState by viewModel.dispatchLogsState.collectAsStateWithLifecycle()
    val activeRoutePlan by viewModel.activeRoutePlan.collectAsStateWithLifecycle()
    val imminentAlerts by viewModel.imminentAlerts.collectAsStateWithLifecycle()
    val safetyStats by viewModel.safetyStats.collectAsStateWithLifecycle()
    val actionFeedback by viewModel.actionFeedback.collectAsStateWithLifecycle()

    // Trigger imminent workzone / severe danger alert when approaching within alert radius
    var lastAlertHazardId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(imminentAlerts, alertConfig.autoWorkzoneWarning, audioAlertsEnabled) {
        val topAlert = imminentAlerts.firstOrNull()
        if (topAlert != null && alertConfig.autoWorkzoneWarning && topAlert.hazard.id != lastAlertHazardId) {
            lastAlertHazardId = topAlert.hazard.id
            if (topAlert.hazard.hazardType == HazardType.WORKZONE ||
                topAlert.distanceMeters <= 120
            ) {
                audioManager.triggerWorkzoneImminentAlert(
                    roadName = topAlert.hazard.roadName,
                    distanceMeters = topAlert.distanceMeters,
                    audioEnabled = audioAlertsEnabled,
                    postSystemNotification = true
                )
            }
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(actionFeedback) {
        val msg = actionFeedback
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearFeedback()
        }
    }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: "scanner"

    val triggerWorkzoneSos: (ImminentAlert?) -> Unit = { alert ->
        val phone = alertConfig.workzonePhone.ifBlank { alertConfig.smsPhone }
        val body = NotificationDispatcher.buildUrgentSmsBody(
            hazard = alert?.hazard,
            latitude = gpsTelemetry.latitude,
            longitude = gpsTelemetry.longitude,
            isWorkzoneSos = true
        )
        audioManager.postHazardNotification(
            title = "ALERTE CHANTIER ENVOYÉE",
            body = body
        )
        NotificationDispatcher.launchSmsIntent(context, phone, body)
        viewModel.logDispatchEvent(
            channel = DispatchChannel.WORKZONE_SOS,
            recipient = phone.ifBlank { "Chef de Chantier" },
            subject = "Alerte Danger Imminent Chantier",
            summary = body
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(AsphaltBlack)
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = AsphaltBlack,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SteelPlate)
                        .windowInsetsPadding(WindowInsets.statusBars)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                color = HazardYellow,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Construction,
                                    contentDescription = null,
                                    tint = OnHazardYellow,
                                    modifier = Modifier
                                        .padding(6.dp)
                                        .size(20.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = stringResource(id = R.string.app_name).uppercase(),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "IQR ${safetyStats.roadQualityIndex}/100 • ${safetyStats.totalActiveHazards} DANGERS",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = HazardYellow
                                )
                            }
                        }

                        IconButton(
                            onClick = {
                                signOutUser(
                                    credentialManager = credentialManager,
                                    scope = scope
                                )
                            },
                            modifier = Modifier.testTag("sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = stringResource(id = R.string.cd_sign_out),
                                tint = TextSecondary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    HazardStripeBar(height = 4.dp)
                }
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = SteelPlate,
                        contentColor = TextPrimary,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        VigieDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(dest.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = dest.icon,
                                        contentDescription = stringResource(id = dest.labelRes),
                                        modifier = Modifier.size(22.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(id = dest.labelRes),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = OnHazardYellow,
                                    selectedTextColor = HazardYellow,
                                    indicatorColor = HazardYellow,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                ),
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = SteelPlate,
                        contentColor = TextPrimary,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(modifier = Modifier.height(12.dp))
                        VigieDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(dest.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = dest.icon,
                                        contentDescription = stringResource(id = dest.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(id = dest.labelRes),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = OnHazardYellow,
                                    selectedTextColor = HazardYellow,
                                    indicatorColor = HazardYellow,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                ),
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = "scanner",
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    composable("scanner") {
                        ScannerScreen(
                            gpsTelemetry = gpsTelemetry,
                            detectionFrame = detectionFrame,
                            shockReading = shockReading,
                            autoCaptureEnabled = autoCaptureEnabled,
                            audioAlertsEnabled = audioAlertsEnabled,
                            sensitivityLevel = sensitivityLevel,
                            imminentAlerts = imminentAlerts,
                            onToggleAutoCapture = viewModel::toggleAutoCapture,
                            onToggleAudioAlerts = viewModel::toggleAudioAlerts,
                            onSensitivityChange = viewModel::setSensitivityLevel,
                            onCameraFrameAnalyzed = { result ->
                                viewModel.updateCameraDetection(result) { sev ->
                                    audioManager.triggerPotholeAlert(sev, audioAlertsEnabled)
                                }
                                if (result.potholeDetected && !autoCaptureEnabled) {
                                    val sev = result.boxes.maxByOrNull { it.confidencePercent }?.severity
                                        ?: com.example.data.model.HazardSeverity.MODERATE
                                    audioManager.triggerPotholeAlert(sev, audioAlertsEnabled)
                                }
                            },
                            onManualReport = { type, sev, road, desc, src ->
                                viewModel.reportManualHazard(
                                    type = type,
                                    severity = sev,
                                    roadName = road,
                                    description = desc,
                                    source = src
                                )
                            },
                            onTriggerWorkzoneSos = triggerWorkzoneSos
                        )
                    }

                    composable("map") {
                        MapRouteScreen(
                            currentUserId = currentUserId,
                            gpsTelemetry = gpsTelemetry,
                            hazardsState = hazardsState,
                            activeRoutePlan = activeRoutePlan,
                            imminentAlerts = imminentAlerts,
                            onConfirmHazard = viewModel::confirmHazard,
                            onResolveHazard = viewModel::resolveHazard,
                            onAddHazardAtLocation = { type, sev, lat, lng, road, desc ->
                                viewModel.reportManualHazard(
                                    type = type,
                                    severity = sev,
                                    roadName = road,
                                    description = desc,
                                    latitude = lat,
                                    longitude = lng
                                )
                            },
                            onComputeRoute = { dest, label ->
                                viewModel.computeDetourRoute(dest, label) { plan ->
                                    audioManager.triggerRerouteVoice(plan.hazardsAvoided, audioAlertsEnabled)
                                }
                            },
                            onClearRoute = viewModel::clearRoutePlan,
                            onWarnWorkzone = triggerWorkzoneSos
                        )
                    }

                    composable("dashboard") {
                        DashboardScreen(stats = safetyStats)
                    }

                    composable("alerts") {
                        val hazards = (hazardsState as? UiState.Success)?.data ?: emptyList()
                        AlertsPdfScreen(
                            operatorEmail = operatorEmail,
                            gpsTelemetry = gpsTelemetry,
                            alertConfig = alertConfig,
                            hazards = hazards,
                            stats = safetyStats,
                            dispatchLogsState = dispatchLogsState,
                            onSaveConfig = viewModel::saveAlertConfig,
                            onLogDispatch = viewModel::logDispatchEvent,
                            onShowMessage = viewModel::showFeedback
                        )
                    }
                }
            }
        }
    }
}
