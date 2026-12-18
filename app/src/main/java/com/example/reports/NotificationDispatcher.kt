package com.example.reports

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.example.data.model.RoadHazard
import java.util.Locale

object NotificationDispatcher {

    fun buildUrgentSmsBody(
        hazard: RoadHazard?,
        latitude: Double,
        longitude: Double,
        isWorkzoneSos: Boolean
    ): String {
        val coords = String.format(Locale.US, "%.5f, %.5f", latitude, longitude)
        val mapsLink = "https://maps.google.com/?q=$coords"
        return if (isWorkzoneSos) {
            "[VIGIEROUTE URGENCE CHANTIER] Danger imminent signalé sur chantier/voirie. " +
                "Type: ${hazard?.hazardType?.labelFr ?: "Danger routier"} " +
                "(${hazard?.hazardSeverity?.labelFr ?: "Critique"}). " +
                "Axe: ${hazard?.roadName ?: "Position GPS"}. " +
                "GPS: $coords ($mapsLink)"
        } else {
            "[VIGIEROUTE ALERTE VOIRIE] Dégradation détectée : " +
                "${hazard?.hazardType?.labelFr ?: "Nid-de-poule"} " +
                "(${hazard?.hazardSeverity?.labelFr ?: "Sévère"}). " +
                "Axe: ${hazard?.roadName ?: "Route inspectée"}. " +
                "Position: $coords — $mapsLink"
        }
    }

    fun launchSmsIntent(context: Context, phoneNumber: String, messageBody: String): Boolean {
        return try {
            val cleanPhone = phoneNumber.trim()
            val intent = Intent(Intent.ACTION_SENDTO).apply {
                data = Uri.parse("smsto:${Uri.encode(cleanPhone)}")
                putExtra("sms_body", messageBody)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            Toast.makeText(
                context,
                "Aucune application SMS disponible sur cet appareil.",
                Toast.LENGTH_SHORT
            ).show()
            false
        }
    }

    fun launchEmailIntent(
        context: Context,
        emailAddress: String,
        subject: String,
        body: String,
        pdfAttachmentUri: Uri? = null
    ): Boolean {
        return try {
            if (pdfAttachmentUri != null) {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/pdf"
                    if (emailAddress.isNotBlank()) {
                        putExtra(Intent.EXTRA_EMAIL, arrayOf(emailAddress.trim()))
                    }
                    putExtra(Intent.EXTRA_SUBJECT, subject)
                    putExtra(Intent.EXTRA_TEXT, body)
                    putExtra(Intent.EXTRA_STREAM, pdfAttachmentUri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(intent, "Envoyer le rapport aux autorités"))
            } else {
                val intent = Intent(Intent.ACTION_SENDTO).apply {
                    data = Uri.parse("mailto:${Uri.encode(emailAddress.trim())}")
                    putExtra(Intent.EXTRA_SUBJECT, subject)
                    putExtra(Intent.EXTRA_TEXT, body)
                }
                context.startActivity(intent)
            }
            true
        } catch (_: Exception) {
            Toast.makeText(
                context,
                "Aucune application e-mail disponible sur cet appareil.",
                Toast.LENGTH_SHORT
            ).show()
            false
        }
    }

    fun openExternalMaps(context: Context, latitude: Double, longitude: Double, label: String) {
        try {
            val uri = Uri.parse("geo:$latitude,$longitude?q=$latitude,$longitude(${Uri.encode(label)})")
            val intent = Intent(Intent.ACTION_VIEW, uri)
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(context, "Impossible d'ouvrir la carte externe.", Toast.LENGTH_SHORT).show()
        }
    }
}
