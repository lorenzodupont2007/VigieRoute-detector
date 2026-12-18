package com.example.reports

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.model.HazardSeverity
import com.example.data.model.RoadHazard
import com.example.data.model.SafetyStats
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object PdfReportGenerator {

    private const val PAGE_WIDTH = 595 // A4 width in points (72 dpi)
    private const val PAGE_HEIGHT = 842 // A4 height in points

    fun createShareableReportFile(
        context: Context,
        operatorEmail: String,
        hazards: List<RoadHazard>,
        stats: SafetyStats
    ): Pair<File, Uri> {
        val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.FRANCE).format(Date())
        val outFile = File(reportsDir, "VigieRoute_Rapport_Voirie_$stamp.pdf")
        FileOutputStream(outFile).use { stream ->
            writePdfReport(stream, operatorEmail, hazards, stats)
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )
        return outFile to uri
    }

    fun writePdfReportToUri(
        context: Context,
        uri: Uri,
        operatorEmail: String,
        hazards: List<RoadHazard>,
        stats: SafetyStats
    ): Boolean {
        return context.contentResolver.openOutputStream(uri)?.use { stream ->
            writePdfReport(stream, operatorEmail, hazards, stats)
            true
        } ?: false
    }

    private fun writePdfReport(
        outputStream: OutputStream,
        operatorEmail: String,
        hazards: List<RoadHazard>,
        stats: SafetyStats
    ) {
        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
        val page = doc.startPage(pageInfo)
        val canvas = page.canvas

        val bgPaint = Paint().apply { color = Color.parseColor("#FFFFFF") }
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), PAGE_HEIGHT.toFloat(), bgPaint)

        // Industrial Header Banner
        val headerPaint = Paint().apply { color = Color.parseColor("#141920") }
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 108f, headerPaint)

        // Yellow safety accent bar
        val yellowPaint = Paint().apply { color = Color.parseColor("#FFB300") }
        canvas.drawRect(0f, 100f, PAGE_WIDTH.toFloat(), 108f, yellowPaint)

        val titlePaint = Paint().apply {
            color = Color.WHITE
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val subTitlePaint = Paint().apply {
            color = Color.parseColor("#FFD54F")
            textSize = 11f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            isAntiAlias = true
        }
        val bodyPaint = Paint().apply {
            color = Color.parseColor("#1E293B")
            textSize = 10.5f
            isAntiAlias = true
        }
        val boldBodyPaint = Paint().apply {
            color = Color.parseColor("#0F172A")
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val mutedPaint = Paint().apply {
            color = Color.parseColor("#64748B")
            textSize = 9.5f
            isAntiAlias = true
        }

        val dateStr = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.FRANCE).format(Date())
        canvas.drawText("VIGIEROUTE — RAPPORT OFFICIEL D'INSPECTION ROUTIÈRE", 36f, 44f, titlePaint)
        canvas.drawText("DESTINATAIRE : SERVICES TECHNIQUES / VOIRIE MUNICIPALE", 36f, 66f, subTitlePaint)
        canvas.drawText("GÉNÉRÉ LE $dateStr • OPÉRATEUR : ${operatorEmail.ifBlank { "Équipe Terrain" }}", 36f, 84f, mutedPaint)

        var y = 136f

        // KPI Summary Strip
        val cardPaint = Paint().apply {
            color = Color.parseColor("#F8FAFC")
            style = Paint.Style.FILL
        }
        val cardBorder = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        canvas.drawRect(36f, y, PAGE_WIDTH - 36f, y + 66f, cardPaint)
        canvas.drawRect(36f, y, PAGE_WIDTH - 36f, y + 66f, cardBorder)

        canvas.drawText("INDICE QUALITÉ (IQR)", 50f, y + 22f, mutedPaint)
        canvas.drawText("${stats.roadQualityIndex} / 100", 50f, y + 46f, boldBodyPaint.apply { textSize = 16f })

        canvas.drawText("DANGERS ACTIFS", 190f, y + 22f, mutedPaint)
        canvas.drawText("${stats.totalActiveHazards}", 190f, y + 46f, boldBodyPaint)

        canvas.drawText("NIDS-DE-POULE", 320f, y + 22f, mutedPaint)
        canvas.drawText("${stats.activePotholes}", 320f, y + 46f, boldBodyPaint)

        canvas.drawText("CHANTIERS / CRITIQUE", 435f, y + 22f, mutedPaint)
        canvas.drawText("${stats.activeWorkzones} / ${stats.criticalHazards}", 435f, y + 46f, boldBodyPaint)
        boldBodyPaint.textSize = 11f

        y += 88f

        // Severity Bar Chart directly drawn on PDF canvas
        canvas.drawText("RÉPARTITION DES ANOMALIES PAR GRAVITÉ", 36f, y, boldBodyPaint)
        y += 14f

        val severities = listOf(
            HazardSeverity.CRITICAL to Color.parseColor("#EF4444"),
            HazardSeverity.SEVERE to Color.parseColor("#FF5722"),
            HazardSeverity.MODERATE to Color.parseColor("#FFB300"),
            HazardSeverity.LOW to Color.parseColor("#22C55E")
        )
        val maxCount = (severities.maxOfOrNull { stats.severityBreakdown[it.first] ?: 0 } ?: 1).coerceAtLeast(1)
        val barAreaWidth = 340f

        severities.forEach { (sev, barColor) ->
            val count = stats.severityBreakdown[sev] ?: 0
            canvas.drawText(sev.labelFr.uppercase(), 36f, y + 13f, bodyPaint)
            val trackPaint = Paint().apply { color = Color.parseColor("#E2E8F0") }
            canvas.drawRect(130f, y + 3f, 130f + barAreaWidth, y + 16f, trackPaint)

            val fillWidth = (count.toFloat() / maxCount) * barAreaWidth
            val barPaint = Paint().apply { color = barColor }
            if (fillWidth > 0f) {
                canvas.drawRect(130f, y + 3f, 130f + fillWidth, y + 16f, barPaint)
            }
            canvas.drawText("$count signalement(s)", 482f, y + 13f, bodyPaint)
            y += 24f
        }

        y += 16f
        canvas.drawText("INVENTAIRE GÉOLOCALISÉ DES DÉGRADATIONS ET CHANTIERS", 36f, y, boldBodyPaint)
        y += 12f

        // Table Header
        val tableHeaderPaint = Paint().apply { color = Color.parseColor("#1E293B") }
        canvas.drawRect(36f, y, PAGE_WIDTH - 36f, y + 22f, tableHeaderPaint)
        val whiteSmall = Paint().apply {
            color = Color.WHITE
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        canvas.drawText("TYPE", 44f, y + 14f, whiteSmall)
        canvas.drawText("GRAVITÉ", 132f, y + 14f, whiteSmall)
        canvas.drawText("AXE / SECTEUR", 210f, y + 14f, whiteSmall)
        canvas.drawText("COORDONNÉES GPS", 375f, y + 14f, whiteSmall)
        canvas.drawText("STATUT", 505f, y + 14f, whiteSmall)
        y += 24f

        val rowAltPaint = Paint().apply { color = Color.parseColor("#F1F5F9") }
        val maxRows = 16
        val displayHazards = hazards.take(maxRows)

        if (displayHazards.isEmpty()) {
            canvas.drawText(
                "Aucun danger actif enregistré sur la période d'inspection.",
                44f,
                y + 18f,
                mutedPaint
            )
        } else {
            displayHazards.forEachIndexed { idx, h ->
                if (idx % 2 == 1) {
                    canvas.drawRect(36f, y, PAGE_WIDTH - 36f, y + 22f, rowAltPaint)
                }
                val road = h.roadName.take(26)
                val coords = String.format(Locale.US, "%.4f, %.4f", h.latitude, h.longitude)
                canvas.drawText(h.hazardType.labelFr.take(14), 44f, y + 14f, bodyPaint)
                canvas.drawText(h.hazardSeverity.labelFr, 132f, y + 14f, bodyPaint)
                canvas.drawText(road, 210f, y + 14f, bodyPaint)
                canvas.drawText(coords, 375f, y + 14f, bodyPaint)
                canvas.drawText(h.hazardStatus.labelFr, 505f, y + 14f, bodyPaint)
                y += 22f
            }
        }

        // Footer
        canvas.drawLine(36f, PAGE_HEIGHT - 48f, PAGE_WIDTH - 36f, PAGE_HEIGHT - 48f, cardBorder)
        canvas.drawText(
            "Document généré par VigieRoute • Données certifiées GPS & Détection Caméra Temps Réel",
            36f,
            PAGE_HEIGHT - 28f,
            mutedPaint
        )

        doc.finishPage(page)
        doc.writeTo(outputStream)
        doc.close()
    }
}
