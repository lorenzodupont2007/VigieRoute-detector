package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Construction
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.DailyTrendPoint
import com.example.data.model.HazardSeverity
import com.example.data.model.SafetyStats
import com.example.ui.components.HazardStripeBar
import com.example.ui.components.IndustrialCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.severityColor
import com.example.ui.theme.AsphaltBlack
import com.example.ui.theme.BlueprintCyan
import com.example.ui.theme.BrushedBorder
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CriticalRed
import com.example.ui.theme.HazardYellow
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.SafetyOrange
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun DashboardScreen(
    stats: SafetyStats,
    modifier: Modifier = Modifier
) {
    val iqrColor = when {
        stats.roadQualityIndex >= 80 -> SafeEmerald
        stats.roadQualityIndex >= 55 -> HazardYellow
        stats.roadQualityIndex >= 35 -> SafetyOrange
        else -> CriticalRed
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Road Quality Index Gauge Hero Card
        IndustrialCard(borderColor = iqrColor.copy(alpha = 0.65f)) {
            SectionHeader(
                title = "Tableau de Bord Sécurité",
                subtitle = "Indice de Qualité Routière (IQR) & État du Réseau",
                badge = "TEMPS RÉEL"
            )
            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Box(
                    modifier = Modifier.size(128.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokeW = 14.dp.toPx()
                        val arcSize = Size(size.width - strokeW, size.height - strokeW)
                        val topLeft = Offset(strokeW / 2f, strokeW / 2f)

                        drawArc(
                            color = CarbonSurface,
                            startAngle = 135f,
                            sweepAngle = 270f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokeW, cap = StrokeCap.Round)
                        )
                        val sweep = (stats.roadQualityIndex / 100f) * 270f
                        drawArc(
                            color = iqrColor,
                            startAngle = 135f,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokeW, cap = StrokeCap.Round)
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "${stats.roadQualityIndex}",
                            style = MaterialTheme.typography.displaySmall,
                            color = iqrColor
                        )
                        Text(
                            text = "IQR / 100",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MiniStatRow("Nids-de-poule actifs", "${stats.activePotholes}", SafetyOrange)
                    MiniStatRow("Chantiers actifs", "${stats.activeWorkzones}", HazardYellow)
                    MiniStatRow("Zones critiques", "${stats.criticalHazards}", CriticalRed)
                    MiniStatRow("Dangers résolus", "${stats.resolvedHazards}", SafeEmerald)
                }
            }
        }

        // 2x2 Industrial KPI Tiles
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            KpiTile(
                title = "Dangers Actifs",
                value = "${stats.totalActiveHazards}",
                icon = Icons.Filled.Warning,
                accent = SafetyOrange,
                modifier = Modifier.weight(1f)
            )
            KpiTile(
                title = "Dangers Évités",
                value = "${stats.totalHazardsAvoided}",
                icon = Icons.AutoMirrored.Filled.AltRoute,
                accent = BlueprintCyan,
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            KpiTile(
                title = "Trajets Sécurisés",
                value = "${stats.totalTripsRerouted}",
                icon = Icons.Filled.CheckCircle,
                accent = SafeEmerald,
                modifier = Modifier.weight(1f)
            )
            KpiTile(
                title = "Chantiers Veille",
                value = "${stats.activeWorkzones}",
                icon = Icons.Filled.Construction,
                accent = HazardYellow,
                modifier = Modifier.weight(1f)
            )
        }

        // Chart 1: 7-Day Detection Trend Bar Chart
        IndustrialCard {
            SectionHeader(
                title = "Détections sur 7 Jours",
                subtitle = "Nids-de-poule, Chantiers et Alertes Critiques"
            )
            Spacer(modifier = Modifier.height(12.dp))
            WeeklyTrendBarChart(trend = stats.dailyTrend)
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                LegendItem("Nids-de-poule", SafetyOrange)
                LegendItem("Chantiers", HazardYellow)
                LegendItem("Critiques", CriticalRed)
            }
        }

        // Chart 2: Severity Distribution (Donut + Horizontal Bars)
        IndustrialCard {
            SectionHeader(
                title = "Répartition par Gravité",
                subtitle = "Distribution des anomalies routières actives"
            )
            Spacer(modifier = Modifier.height(12.dp))

            val total = stats.severityBreakdown.values.sum().coerceAtLeast(1)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier.size(104.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val stroke = 16.dp.toPx()
                        val arcSize = Size(size.width - stroke, size.height - stroke)
                        val topLeft = Offset(stroke / 2f, stroke / 2f)

                        if (stats.totalActiveHazards == 0) {
                            drawArc(
                                color = BrushedBorder,
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = stroke)
                            )
                        } else {
                            var start = -90f
                            HazardSeverity.entries.forEach { sev ->
                                val count = stats.severityBreakdown[sev] ?: 0
                                val sweep = (count.toFloat() / total) * 360f
                                if (sweep > 0f) {
                                    drawArc(
                                        color = severityColor(sev),
                                        startAngle = start,
                                        sweepAngle = sweep,
                                        useCenter = false,
                                        topLeft = topLeft,
                                        size = arcSize,
                                        style = Stroke(width = stroke)
                                    )
                                    start += sweep
                                }
                            }
                        }
                    }
                    Icon(
                        imageVector = Icons.Filled.Analytics,
                        contentDescription = null,
                        tint = HazardYellow,
                        modifier = Modifier.size(26.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HazardSeverity.entries.reversed().forEach { sev ->
                        val count = stats.severityBreakdown[sev] ?: 0
                        val ratio = if (stats.totalActiveHazards == 0) 0f else count.toFloat() / total
                        val color = severityColor(sev)
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(sev.labelFr, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                                Text(
                                    "$count",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = color
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .background(CarbonSurface, RoundedCornerShape(4.dp))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(ratio.coerceIn(0f, 1f))
                                        .height(7.dp)
                                        .background(color, RoundedCornerShape(4.dp))
                                )
                            }
                        }
                    }
                }
            }
        }

        // Chart 3: Road Sector Safety Ranking
        IndustrialCard {
            SectionHeader(
                title = "État des Secteurs Routiers",
                subtitle = "Axes les plus exposés classés par Indice de Sécurité"
            )
            Spacer(modifier = Modifier.height(10.dp))

            if (stats.sectorHealth.isEmpty()) {
                Text(
                    text = "Aucune donnée de secteur enregistrée pour le moment. Scannez ou signalez un axe routier.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    stats.sectorHealth.forEach { sector ->
                        val barColor = when {
                            sector.safetyIndex >= 75 -> SafeEmerald
                            sector.safetyIndex >= 45 -> HazardYellow
                            else -> CriticalRed
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = sector.sectorName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${sector.safetyIndex}/100 (${sector.hazardCount})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = barColor
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .background(CarbonSurface, RoundedCornerShape(4.dp))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth((sector.safetyIndex / 100f).coerceIn(0.05f, 1f))
                                        .height(8.dp)
                                        .background(barColor, RoundedCornerShape(4.dp))
                                )
                            }
                        }
                    }
                }
            }
        }

        HazardStripeBar(height = 6.dp)
    }
}

@Composable
private fun WeeklyTrendBarChart(trend: List<DailyTrendPoint>) {
    val maxVal = (trend.maxOfOrNull { maxOf(it.potholesCount, it.workzonesCount, it.criticalCount) } ?: 1)
        .coerceAtLeast(1)

    Column {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(145.dp)
                .background(AsphaltBlack, RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 12.dp)
        ) {
            val w = size.width
            val h = size.height
            // Horizontal guide lines
            listOf(0.25f, 0.5f, 0.75f, 1f).forEach { frac ->
                val y = h * (1f - frac)
                drawLine(
                    color = BrushedBorder.copy(alpha = 0.4f),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1f
                )
            }

            if (trend.isNotEmpty()) {
                val groupW = w / trend.size
                val barW = (groupW * 0.22f).coerceAtMost(18f)
                trend.forEachIndexed { idx, pt ->
                    val centerX = groupW * idx + groupW / 2f
                    val items = listOf(
                        pt.potholesCount to SafetyOrange,
                        pt.workzonesCount to HazardYellow,
                        pt.criticalCount to CriticalRed
                    )
                    items.forEachIndexed { bIdx, (count, color) ->
                        val barH = if (count > 0) ((count.toFloat() / maxVal) * h).coerceAtLeast(6f) else 2f
                        val x = centerX + (bIdx - 1) * (barW + 3f) - barW / 2f
                        drawRect(
                            color = if (count > 0) color else BrushedBorder.copy(alpha = 0.35f),
                            topLeft = Offset(x, h - barH),
                            size = Size(barW, barH)
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            trend.forEach { pt ->
                Text(
                    text = pt.dayLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
        }
    }
}

@Composable
private fun LegendItem(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .background(color, CircleShape)
        )
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
    }
}

@Composable
private fun MiniStatRow(label: String, value: String, color: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            color = color,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun KpiTile(
    title: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = CarbonSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, BrushedBorder)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = accent, modifier = Modifier.size(24.dp))
            Column {
                Text(text = title.uppercase(), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                Text(text = value, style = MaterialTheme.typography.headlineSmall, color = accent)
            }
        }
    }
}
