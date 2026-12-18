package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.Construction
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AlertConfig
import com.example.data.model.DispatchChannel
import com.example.data.model.DispatchLog
import com.example.data.model.GpsTelemetry
import com.example.data.model.HazardStatus
import com.example.data.model.RoadHazard
import com.example.data.model.SafetyStats
import com.example.reports.NotificationDispatcher
import com.example.reports.PdfReportGenerator
import com.example.ui.UiState
import com.example.ui.components.HazardStripeBar
import com.example.ui.components.IndustrialCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.BlueprintCyan
import com.example.ui.theme.BrushedBorder
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CriticalRed
import com.example.ui.theme.HazardYellow
import com.example.ui.theme.OnHazardYellow
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.SafetyOrange
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun AlertsPdfScreen(
    operatorEmail: String,
    gpsTelemetry: GpsTelemetry,
    alertConfig: AlertConfig,
    hazards: List<RoadHazard>,
    stats: SafetyStats,
    dispatchLogsState: UiState<List<DispatchLog>>,
    onSaveConfig: (String, String, String, String, Boolean, Boolean, Int, Int) -> Unit,
    onLogDispatch: (DispatchChannel, String, String, String) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    var smsPhone by remember(alertConfig) { mutableStateOf(alertConfig.smsPhone) }
    var emailAddress by remember(alertConfig) { mutableStateOf(alertConfig.emailAddress) }
    var workzonePhone by remember(alertConfig) { mutableStateOf(alertConfig.workzonePhone) }
    var workzoneEmail by remember(alertConfig) { mutableStateOf(alertConfig.workzoneEmail) }
    var autoAudio by remember(alertConfig) { mutableStateOf(alertConfig.autoAudioAlerts) }
    var autoWorkzone by remember(alertConfig) { mutableStateOf(alertConfig.autoWorkzoneWarning) }
    var radiusMeters by remember(alertConfig) {
        mutableFloatStateOf(alertConfig.alertRadiusMeters.toFloat().coerceIn(50f, 1000f))
    }

    LaunchedEffect(alertConfig) {
        smsPhone = alertConfig.smsPhone
        emailAddress = alertConfig.emailAddress
        workzonePhone = alertConfig.workzonePhone
        workzoneEmail = alertConfig.workzoneEmail
        autoAudio = alertConfig.autoAudioAlerts
        autoWorkzone = alertConfig.autoWorkzoneWarning
        radiusMeters = alertConfig.alertRadiusMeters.toFloat().coerceIn(50f, 1000f)
    }

    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            val ok = PdfReportGenerator.writePdfReportToUri(
                context = context,
                uri = uri,
                operatorEmail = operatorEmail,
                hazards = hazards,
                stats = stats
            )
            if (ok) {
                onLogDispatch(
                    DispatchChannel.PDF_EXPORT,
                    "Autorités Locales (Fichier PDF)",
                    "Rapport Voirie VigieRoute",
                    "Export PDF (${hazards.size} signalements, IQR ${stats.roadQualityIndex}/100)"
                )
                onShowMessage("Rapport PDF enregistré avec succès pour les autorités locales.")
            } else {
                onShowMessage("Impossible d'écrire le fichier PDF.")
            }
        }
    }

    val activeHazards = remember(hazards) { hazards.filter { it.hazardStatus == HazardStatus.ACTIVE } }
    val worstHazard = remember(activeHazards) {
        activeHazards.maxByOrNull { it.hazardSeverity.weight }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Section 1: PDF Export for Local Authorities
        IndustrialCard(borderColor = HazardYellow) {
            SectionHeader(
                title = "Export PDF Autorités Locales",
                subtitle = "Rapport officiel A4 pour Services Techniques & Mairie",
                badge = "FORMAT A4"
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Inclut l'Indice de Qualité Routière (${stats.roadQualityIndex}/100), le graphique de gravité et l'inventaire GPS de ${hazards.size} signalement(s).",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.FRANCE).format(Date())
                        savePdfLauncher.launch("VigieRoute_Rapport_Voirie_$stamp.pdf")
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HazardYellow,
                        contentColor = OnHazardYellow
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("export_pdf_button")
                ) {
                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("EXPORTER PDF", style = MaterialTheme.typography.labelLarge)
                }

                OutlinedButton(
                    onClick = {
                        val (_, uri) = PdfReportGenerator.createShareableReportFile(
                            context = context,
                            operatorEmail = operatorEmail,
                            hazards = hazards,
                            stats = stats
                        )
                        val body = "Veuillez trouver ci-joint le rapport officiel VigieRoute " +
                            "(IQR ${stats.roadQualityIndex}/100, ${activeHazards.size} danger(s) actif(s))."
                        val targetEmail = emailAddress.ifBlank { workzoneEmail }
                        NotificationDispatcher.launchEmailIntent(
                            context = context,
                            emailAddress = targetEmail,
                            subject = "[VigieRoute] Rapport d'inspection routière — Autorités locales",
                            body = body,
                            pdfAttachmentUri = uri
                        )
                        onLogDispatch(
                            DispatchChannel.PDF_EXPORT,
                            targetEmail.ifBlank { "Partage PDF" },
                            "Envoi PDF Voirie",
                            body
                        )
                    },
                    border = BorderStroke(1.dp, BlueprintCyan),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("share_pdf_email_button")
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, tint = BlueprintCyan, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("ENVOYER PDF", style = MaterialTheme.typography.labelLarge, color = BlueprintCyan)
                }
            }
        }

        // Section 2: Instant SMS & Email Emergency Dispatch
        IndustrialCard(borderColor = SafetyOrange) {
            SectionHeader(
                title = "Notifications Instantanées SMS & E-mail",
                subtitle = "Alerte immédiate des autorités et responsables chantier",
                badge = "DIRECT"
            )
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        val targetPhone = smsPhone.ifBlank { workzonePhone }
                        val body = NotificationDispatcher.buildUrgentSmsBody(
                            hazard = worstHazard,
                            latitude = gpsTelemetry.latitude,
                            longitude = gpsTelemetry.longitude,
                            isWorkzoneSos = false
                        )
                        if (NotificationDispatcher.launchSmsIntent(context, targetPhone, body)) {
                            onLogDispatch(
                                DispatchChannel.SMS,
                                targetPhone.ifBlank { "Contact SMS" },
                                "Alerte SMS Voirie",
                                body
                            )
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SafetyOrange,
                        contentColor = TextPrimary
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("send_instant_sms_button")
                ) {
                    Icon(Icons.Filled.Sms, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("SMS URGENT", style = MaterialTheme.typography.labelMedium)
                }

                Button(
                    onClick = {
                        val targetEmail = emailAddress.ifBlank { workzoneEmail }
                        val body = NotificationDispatcher.buildUrgentSmsBody(
                            hazard = worstHazard,
                            latitude = gpsTelemetry.latitude,
                            longitude = gpsTelemetry.longitude,
                            isWorkzoneSos = false
                        )
                        val subject = "[VigieRoute] Signalement routier urgent — ${worstHazard?.roadName ?: "Secteur GPS"}"
                        if (NotificationDispatcher.launchEmailIntent(context, targetEmail, subject, body)) {
                            onLogDispatch(
                                DispatchChannel.EMAIL,
                                targetEmail.ifBlank { "Voirie Municipale" },
                                subject,
                                body
                            )
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BlueprintCyan,
                        contentColor = OnHazardYellow
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("send_instant_email_button")
                ) {
                    Icon(Icons.Filled.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("E-MAIL DIRECT", style = MaterialTheme.typography.labelMedium)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = {
                    val targetPhone = workzonePhone.ifBlank { smsPhone }
                    val body = NotificationDispatcher.buildUrgentSmsBody(
                        hazard = worstHazard,
                        latitude = gpsTelemetry.latitude,
                        longitude = gpsTelemetry.longitude,
                        isWorkzoneSos = true
                    )
                    if (NotificationDispatcher.launchSmsIntent(context, targetPhone, body)) {
                        onLogDispatch(
                            DispatchChannel.WORKZONE_SOS,
                            targetPhone.ifBlank { "Chef de Chantier" },
                            "SOS Danger Imminent Chantier",
                            body
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = CriticalRed,
                    contentColor = TextPrimary
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("send_workzone_sos_button")
            ) {
                Icon(Icons.Filled.Construction, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("ALERTER LE CHANTIER (DANGER IMMINENT)", style = MaterialTheme.typography.labelLarge)
            }
        }

        // Section 3: Recipient & Threshold Configuration
        IndustrialCard {
            SectionHeader(
                title = "Contacts & Seuils d'Alerte",
                subtitle = "Destinataires enregistrés pour SMS, E-mail et rayon chantier"
            )
            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = smsPhone,
                onValueChange = { smsPhone = it },
                label = { Text("Téléphone SMS Voirie / Urgence") },
                placeholder = { Text("+33 6 00 00 00 00") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("config_sms_phone")
            )
            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = emailAddress,
                onValueChange = { emailAddress = it },
                label = { Text("E-mail Autorités Locales / Mairie") },
                placeholder = { Text("voirie@commune.fr") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("config_email")
            )
            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = workzonePhone,
                onValueChange = { workzonePhone = it },
                label = { Text("Téléphone Chef de Chantier (SOS)") },
                placeholder = { Text("+33 6 00 00 00 00") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("config_workzone_phone")
            )
            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = workzoneEmail,
                onValueChange = { workzoneEmail = it },
                label = { Text("E-mail Responsable Chantier") },
                placeholder = { Text("chantier@entreprise.fr") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("config_workzone_email")
            )
            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "RAYON ALERTE CHANTIER IMMINENT : ${radiusMeters.roundToInt()} m",
                style = MaterialTheme.typography.labelMedium,
                color = HazardYellow
            )
            Slider(
                value = radiusMeters,
                onValueChange = { radiusMeters = it },
                valueRange = 50f..1000f,
                colors = SliderDefaults.colors(
                    thumbColor = HazardYellow,
                    activeTrackColor = HazardYellow
                )
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Alertes vocales & sonores", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                Switch(
                    checked = autoAudio,
                    onCheckedChange = { autoAudio = it },
                    colors = SwitchDefaults.colors(checkedThumbColor = OnHazardYellow, checkedTrackColor = HazardYellow)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Notification approche chantier", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                Switch(
                    checked = autoWorkzone,
                    onCheckedChange = { autoWorkzone = it },
                    colors = SwitchDefaults.colors(checkedThumbColor = OnHazardYellow, checkedTrackColor = HazardYellow)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = {
                    onSaveConfig(
                        smsPhone,
                        emailAddress,
                        workzonePhone,
                        workzoneEmail,
                        autoAudio,
                        autoWorkzone,
                        radiusMeters.roundToInt(),
                        alertConfig.sensitivityLevel.toInt()
                    )
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = SafeEmerald,
                    contentColor = OnHazardYellow
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("save_alert_config_button")
            ) {
                Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("ENREGISTRER LA CONFIGURATION", style = MaterialTheme.typography.labelLarge)
            }
        }

        // Section 4: Dispatch & Export Audit Log
        IndustrialCard {
            SectionHeader(
                title = "Journal des Envois & Exports",
                subtitle = "Traçabilité SMS, E-mail, SOS Chantier et PDF"
            )
            Spacer(modifier = Modifier.height(10.dp))

            when (dispatchLogsState) {
                is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = HazardYellow)
                    }
                }
                is UiState.Error -> {
                    Text(dispatchLogsState.message, style = MaterialTheme.typography.bodySmall, color = CriticalRed)
                }
                is UiState.Success -> {
                    if (dispatchLogsState.data.isEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, tint = TextSecondary)
                            Text(
                                text = "Aucun envoi ou export PDF enregistré pour le moment.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            dispatchLogsState.data.take(10).forEach { log ->
                                Surface(
                                    color = CarbonSurface,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, BrushedBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = log.channel,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = HazardYellow,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = log.recipient,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = BlueprintCyan
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = log.subject,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = TextPrimary
                                        )
                                        Text(
                                            text = log.messageSummary,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        HazardStripeBar(height = 6.dp)
    }
}
