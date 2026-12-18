package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.HazardSeverity
import com.example.data.model.HazardType
import com.example.data.model.ImminentAlert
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

@Composable
fun HazardStripeBar(
    modifier: Modifier = Modifier,
    height: Dp = 8.dp,
    stripeColor: Color = HazardYellow,
    darkColor: Color = AsphaltBlack
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(darkColor)
    ) {
        val stripeWidth = size.height * 1.4f
        val step = stripeWidth * 2f
        var x = -size.height
        while (x < size.width + size.height) {
            val path = Path().apply {
                moveTo(x, size.height)
                lineTo(x + stripeWidth, size.height)
                lineTo(x + stripeWidth + size.height, 0f)
                lineTo(x + size.height, 0f)
                close()
            }
            drawPath(path = path, color = stripeColor)
            x += step
        }
    }
}

@Composable
fun IndustrialCard(
    modifier: Modifier = Modifier,
    borderColor: Color = BrushedBorder,
    containerColor: Color = SteelPlate,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = containerColor,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            content = content
        )
    }
}

@Composable
fun TelemetryBadge(
    label: String,
    value: String,
    accentColor: Color = HazardYellow,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = CarbonSurface,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, BrushedBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(16.dp)
                )
            }
            Column {
                Text(
                    text = label.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.labelLarge,
                    color = accentColor,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

fun severityColor(severity: HazardSeverity): Color = when (severity) {
    HazardSeverity.LOW -> SafeEmerald
    HazardSeverity.MODERATE -> HazardYellow
    HazardSeverity.SEVERE -> SafetyOrange
    HazardSeverity.CRITICAL -> CriticalRed
}

fun hazardTypeColor(type: HazardType): Color = when (type) {
    HazardType.POTHOLE -> SafetyOrange
    HazardType.WORKZONE -> HazardYellow
    HazardType.SUBSIDENCE -> CriticalRed
    HazardType.DEBRIS -> BlueprintCyan
}

@Composable
fun SeverityPill(
    severity: HazardSeverity,
    modifier: Modifier = Modifier
) {
    val color = severityColor(severity)
    Surface(
        modifier = modifier,
        color = color.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, color),
        shape = RoundedCornerShape(4.dp)
    ) {
        Text(
            text = severity.labelFr.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
fun ImminentDangerBanner(
    alert: ImminentAlert,
    onWarnWorkzoneClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = CriticalRed.copy(alpha = 0.22f),
        border = BorderStroke(1.5.dp, SafetyOrange),
        shape = RoundedCornerShape(10.dp)
    ) {
        Column {
            HazardStripeBar(height = 5.dp, stripeColor = SafetyOrange, darkColor = AsphaltBlack)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = null,
                        tint = HazardYellow,
                        modifier = Modifier.size(24.dp)
                    )
                    Column {
                        Text(
                            text = "DANGER IMMINENT • ${alert.distanceMeters} m",
                            style = MaterialTheme.typography.labelLarge,
                            color = HazardYellow
                        )
                        Text(
                            text = "${alert.hazard.hazardType.labelFr} — ${alert.hazard.roadName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = onWarnWorkzoneClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SafetyOrange,
                        contentColor = TextPrimary
                    ),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.testTag("banner_warn_workzone_button")
                ) {
                    Text(
                        text = "AVERTIR",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    badge: String? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }
        if (!badge.isNullOrBlank()) {
            Surface(
                color = HazardYellow.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, HazardYellow),
                shape = RoundedCornerShape(4.dp)
            ) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = HazardYellow,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

fun DrawHudCornerBrackets(
    scope: androidx.compose.ui.graphics.drawscope.DrawScope,
    color: Color,
    strokeWidthPx: Float,
    cornerLengthPx: Float
) {
    val w = scope.size.width
    val h = scope.size.height
    with(scope) {
        // Top-left
        drawLine(color, Offset(0f, 0f), Offset(cornerLengthPx, 0f), strokeWidthPx)
        drawLine(color, Offset(0f, 0f), Offset(0f, cornerLengthPx), strokeWidthPx)
        // Top-right
        drawLine(color, Offset(w, 0f), Offset(w - cornerLengthPx, 0f), strokeWidthPx)
        drawLine(color, Offset(w, 0f), Offset(w, cornerLengthPx), strokeWidthPx)
        // Bottom-left
        drawLine(color, Offset(0f, h), Offset(cornerLengthPx, h), strokeWidthPx)
        drawLine(color, Offset(0f, h), Offset(0f, h - cornerLengthPx), strokeWidthPx)
        // Bottom-right
        drawLine(color, Offset(w, h), Offset(w - cornerLengthPx, h), strokeWidthPx)
        drawLine(color, Offset(w, h), Offset(w, h - cornerLengthPx), strokeWidthPx)
    }
}
