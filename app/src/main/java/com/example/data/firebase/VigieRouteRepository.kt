package com.example.data.firebase

import com.example.data.model.AlertConfig
import com.example.data.model.DetectionSource
import com.example.data.model.DispatchChannel
import com.example.data.model.DispatchLog
import com.example.data.model.HazardSeverity
import com.example.data.model.HazardStatus
import com.example.data.model.HazardType
import com.example.data.model.RoadHazard
import com.example.data.model.SafeTripRecord
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.Firebase
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class VigieRouteRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Connexion Google requise avant d'accéder aux données.")
    }

    fun observePublicHazards(): Flow<List<RoadHazard>> = flow {
        val uid = requireUserId()
        val path = "hazards"
        emitAll(
            db.collection(path)
                .whereEqualTo("visibility", "PUBLIC")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        RoadHazard::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeAlertConfig(userId: String): Flow<AlertConfig?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Session utilisateur modifiée." }
        val path = "users/$userId/alert_configs/default"
        emitAll(
            db.collection("users").document(userId)
                .collection("alert_configs").document("default")
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            AlertConfig::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeDispatchLogs(userId: String): Flow<List<DispatchLog>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Session utilisateur modifiée." }
        val path = "users/$userId/dispatch_logs"
        emitAll(
            db.collection("users").document(userId)
                .collection("dispatch_logs")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        DispatchLog::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeTrips(userId: String): Flow<List<SafeTripRecord>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Session utilisateur modifiée." }
        val path = "users/$userId/trips"
        emitAll(
            db.collection("users").document(userId)
                .collection("trips")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SafeTripRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun reportHazard(
        type: HazardType,
        severity: HazardSeverity,
        latitude: Double,
        longitude: Double,
        roadName: String,
        description: String,
        confidence: Int,
        source: DetectionSource
    ): Result<String> {
        var docPath = "hazards"
        return try {
            val uid = requireUserId()
            val cleanRoad = roadName.trim().ifEmpty { "Axe routier détecté" }.take(120)
            val cleanDesc = description.trim().take(300)
            val safeLat = latitude.coerceIn(-90.0, 90.0)
            val safeLng = longitude.coerceIn(-180.0, 180.0)
            val safeConf = confidence.coerceIn(0, 100).toLong()

            val docRef = db.collection("hazards").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "type" to type.name,
                "severity" to severity.name,
                "status" to HazardStatus.ACTIVE.name,
                "visibility" to "PUBLIC",
                "latitude" to safeLat,
                "longitude" to safeLng,
                "roadName" to cleanRoad,
                "description" to cleanDesc,
                "confidence" to safeConf,
                "confirmations" to 1L,
                "source" to source.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun confirmHazard(hazardId: String): Result<Unit> {
        val docPath = "hazards/$hazardId"
        return try {
            requireUserId()
            require(hazardId.isNotBlank()) { "Identifiant du danger invalide." }
            db.collection("hazards").document(hazardId)
                .update(
                    mapOf(
                        "confirmations" to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun resolveHazard(hazardId: String): Result<Unit> {
        val docPath = "hazards/$hazardId"
        return try {
            requireUserId()
            require(hazardId.isNotBlank()) { "Identifiant du danger invalide." }
            db.collection("hazards").document(hazardId)
                .update(
                    mapOf(
                        "status" to HazardStatus.RESOLVED.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteHazard(hazardId: String): Result<Unit> {
        val docPath = "hazards/$hazardId"
        return try {
            requireUserId()
            require(hazardId.isNotBlank()) { "Identifiant du danger invalide." }
            db.collection("hazards").document(hazardId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveAlertConfig(
        smsPhone: String,
        emailAddress: String,
        workzonePhone: String,
        workzoneEmail: String,
        autoAudioAlerts: Boolean,
        autoWorkzoneWarning: Boolean,
        alertRadiusMeters: Int,
        sensitivityLevel: Int
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/alert_configs/default"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
                .collection("alert_configs").document("default")
            docPath = docRef.path

            val safeRadius = alertRadiusMeters.coerceIn(50, 2000).toLong()
            val safeSens = sensitivityLevel.coerceIn(1, 3).toLong()
            val existing = docRef.get().await()

            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "smsPhone" to smsPhone.trim().take(32),
                        "emailAddress" to emailAddress.trim().take(120),
                        "workzonePhone" to workzonePhone.trim().take(32),
                        "workzoneEmail" to workzoneEmail.trim().take(120),
                        "autoAudioAlerts" to autoAudioAlerts,
                        "autoWorkzoneWarning" to autoWorkzoneWarning,
                        "alertRadiusMeters" to safeRadius,
                        "sensitivityLevel" to safeSens,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "smsPhone" to smsPhone.trim().take(32),
                        "emailAddress" to emailAddress.trim().take(120),
                        "workzonePhone" to workzonePhone.trim().take(32),
                        "workzoneEmail" to workzoneEmail.trim().take(120),
                        "autoAudioAlerts" to autoAudioAlerts,
                        "autoWorkzoneWarning" to autoWorkzoneWarning,
                        "alertRadiusMeters" to safeRadius,
                        "sensitivityLevel" to safeSens,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun logDispatch(
        channel: DispatchChannel,
        recipient: String,
        subject: String,
        messageSummary: String,
        latitude: Double,
        longitude: Double
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/dispatch_logs"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
                .collection("dispatch_logs").document()
            docPath = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "channel" to channel.name,
                    "recipient" to recipient.trim().ifEmpty { "Destinataire" }.take(120),
                    "subject" to subject.trim().ifEmpty { "Alerte VigieRoute" }.take(160),
                    "messageSummary" to messageSummary.trim().ifEmpty { "Signalement envoyé" }.take(500),
                    "latitude" to latitude.coerceIn(-90.0, 90.0),
                    "longitude" to longitude.coerceIn(-180.0, 180.0),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveTripRecord(
        originLabel: String,
        destinationLabel: String,
        directDistanceMeters: Int,
        reroutedDistanceMeters: Int,
        hazardsAvoided: Int,
        safetyScore: Int
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/trips"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
                .collection("trips").document()
            docPath = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "originLabel" to originLabel.trim().ifEmpty { "Position GPS" }.take(120),
                    "destinationLabel" to destinationLabel.trim().ifEmpty { "Destination" }.take(120),
                    "directDistanceMeters" to directDistanceMeters.coerceAtLeast(0).toLong(),
                    "reroutedDistanceMeters" to reroutedDistanceMeters.coerceAtLeast(0).toLong(),
                    "hazardsAvoided" to hazardsAvoided.coerceAtLeast(0).toLong(),
                    "safetyScore" to safetyScore.coerceIn(0, 100).toLong(),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }
}
