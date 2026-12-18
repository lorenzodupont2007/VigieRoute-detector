package com.example.detection

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.R
import com.example.data.model.HazardSeverity
import java.util.Locale

class HazardAudioAlertManager(context: Context) {
    private val appContext = context.applicationContext
    private val notificationManager =
        appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager

    private var ttsReady = false
    private var tts: TextToSpeech? = null
    private var toneGenerator: ToneGenerator? = null
    private var lastAlertSpokenMs = 0L

    init {
        createNotificationChannel()
        try {
            toneGenerator = ToneGenerator(AudioManager.STREAM_ALARM, 85)
        } catch (e: Exception) {
            Log.w(TAG, "ToneGenerator unavailable: ${e.message}")
        }
        try {
            tts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val result = tts?.setLanguage(Locale.FRENCH)
                    ttsReady = result != TextToSpeech.LANG_MISSING_DATA &&
                        result != TextToSpeech.LANG_NOT_SUPPORTED
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "TextToSpeech unavailable: ${e.message}")
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_IMMINENT,
                "Alertes Danger Imminent & Chantiers",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifications sonores et visuelles pour nids-de-poule sévères et chantiers routiers."
                enableVibration(true)
            }
            notificationManager?.createNotificationChannel(channel)
        }
    }

    fun triggerPotholeAlert(severity: HazardSeverity, audioEnabled: Boolean) {
        val now = System.currentTimeMillis()
        if (now - lastAlertSpokenMs < 3500L) return
        lastAlertSpokenMs = now

        vibrateAlert(180L)
        if (!audioEnabled) return

        try {
            val tone = if (severity == HazardSeverity.CRITICAL || severity == HazardSeverity.SEVERE) {
                ToneGenerator.TONE_SUP_ERROR
            } else {
                ToneGenerator.TONE_PROP_BEEP2
            }
            toneGenerator?.startTone(tone, 280)
        } catch (e: Exception) {
            Log.w(TAG, "Tone playback failed: ${e.message}")
        }

        if (ttsReady) {
            val speech = "Attention, nid de poule ${severity.labelFr.lowercase()} détecté"
            tts?.speak(speech, TextToSpeech.QUEUE_FLUSH, null, "pothole_${now}")
        }
    }

    fun triggerWorkzoneImminentAlert(
        roadName: String,
        distanceMeters: Int,
        audioEnabled: Boolean,
        postSystemNotification: Boolean
    ) {
        val now = System.currentTimeMillis()
        if (now - lastAlertSpokenMs < 6000L) return
        lastAlertSpokenMs = now

        vibrateAlert(350L)

        if (audioEnabled) {
            try {
                toneGenerator?.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 420)
            } catch (e: Exception) {
                Log.w(TAG, "Workzone tone failed: ${e.message}")
            }
            if (ttsReady) {
                tts?.speak(
                    "Danger imminent, chantier à $distanceMeters mètres sur $roadName",
                    TextToSpeech.QUEUE_FLUSH,
                    null,
                    "workzone_${now}"
                )
            }
        }

        if (postSystemNotification) {
            postHazardNotification(
                title = "CHANTIER ROUTIER IMMINENT (${distanceMeters} m)",
                body = "Zone de travaux signalée sur $roadName. Ralentissez et vérifiez la déviation."
            )
        }
    }

    fun triggerRerouteVoice(hazardsAvoided: Int, audioEnabled: Boolean) {
        if (!audioEnabled || !ttsReady) return
        tts?.speak(
            "Trajet recalculé. $hazardsAvoided zones dégradées évitées.",
            TextToSpeech.QUEUE_ADD,
            null,
            "reroute_${System.currentTimeMillis()}"
        )
    }

    fun postHazardNotification(title: String, body: String) {
        try {
            val notification = NotificationCompat.Builder(appContext, CHANNEL_IMMINENT)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .build()
            notificationManager?.notify((System.currentTimeMillis() % 10000).toInt(), notification)
        } catch (e: SecurityException) {
            Log.w(TAG, "POST_NOTIFICATIONS not granted: ${e.message}")
        } catch (e: Exception) {
            Log.w(TAG, "Notification error: ${e.message}")
        }
    }

    private fun vibrateAlert(durationMs: Long) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator?.vibrate(
                    VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE)
                )
            } else {
                @Suppress("DEPRECATION")
                val vibrator = appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator?.vibrate(
                        VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE)
                    )
                } else {
                    @Suppress("DEPRECATION")
                    vibrator?.vibrate(durationMs)
                }
            }
        } catch (_: Exception) {
        }
    }

    fun release() {
        try {
            toneGenerator?.release()
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
        }
    }

    private companion object {
        const val TAG = "HazardAudio"
        const val CHANNEL_IMMINENT = "vigieroute_imminent_alerts"
    }
}
