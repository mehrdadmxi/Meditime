package com.example.data.remote

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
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

class FirestoreSyncRepository(
    private val db: FirebaseFirestore,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    suspend fun upsertUserAccount(displayName: String, email: String?): Result<Unit> {
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            try {
                val existing = docRef.get().await()
                val payload = buildMap<String, Any> {
                    put("userId", uid)
                    put("displayName", displayName.ifBlank { "MediTime User" }.take(100))
                    if (!email.isNullOrBlank()) {
                        put("email", email.take(120))
                    }
                    if (existing.exists()) {
                        put("updatedAt", FieldValue.serverTimestamp())
                    } else {
                        put("createdAt", FieldValue.serverTimestamp())
                        put("updatedAt", FieldValue.serverTimestamp())
                    }
                }
                if (existing.exists()) {
                    docRef.update(payload.filterKeys { it != "userId" }).await()
                } else {
                    docRef.set(payload).await()
                }
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.WRITE, docRef.path)
                Result.failure(e)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun observeProfiles(): Flow<List<CloudFamilyProfile>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/profiles"
        emitAll(
            db.collection("users").document(uid).collection("profiles")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        CloudFamilyProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMedicines(): Flow<List<CloudMedicine>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/medicines"
        emitAll(
            db.collection("users").document(uid).collection("medicines")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        CloudMedicine::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeCaregiverAlerts(): Flow<List<CloudCaregiverAlert>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/caregiver_alerts"
        emitAll(
            db.collection("users").document(uid).collection("caregiver_alerts")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        CloudCaregiverAlert::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveProfile(profileId: String, profile: CloudFamilyProfile): Result<String> {
        return try {
            val uid = requireUserId()
            require(profileId.isNotBlank()) { "Profile ID must not be blank" }
            val safeName = profile.name.ifBlank { "Profile" }.take(80)
            val safeRole = profile.role.takeIf { it in VALID_ROLES } ?: "FAMILY_MEMBER"
            val docRef = db.collection("users").document(uid).collection("profiles").document(profileId)
            try {
                val snap = docRef.get().await()
                if (snap.exists()) {
                    val updates = mapOf(
                        "name" to safeName,
                        "role" to safeRole,
                        "caregiverAlertsEnabled" to profile.caregiverAlertsEnabled,
                        "consentGranted" to profile.consentGranted,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                    docRef.update(updates).await()
                } else {
                    val payload = mapOf(
                        "userId" to uid,
                        "name" to safeName,
                        "role" to safeRole,
                        "caregiverAlertsEnabled" to profile.caregiverAlertsEnabled,
                        "consentGranted" to profile.consentGranted,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                    docRef.set(payload).await()
                }
                Result.success(profileId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.WRITE, docRef.path)
                Result.failure(e)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getProfile(profileId: String): Result<CloudFamilyProfile?> {
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("profiles").document(profileId)
            try {
                val data = docRef.get().await().toObject(
                    CloudFamilyProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                Result.success(data)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.GET, docRef.path)
                Result.failure(e)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveMedicine(medicineId: String, medicine: CloudMedicine): Result<String> {
        return try {
            val uid = requireUserId()
            require(medicineId.isNotBlank()) { "Medicine ID must not be blank" }
            val docRef = db.collection("users").document(uid).collection("medicines").document(medicineId)
            try {
                val snap = docRef.get().await()
                val common = buildMap<String, Any> {
                    put("profileId", medicine.profileId.ifBlank { "default" }.take(128))
                    put("name", medicine.name.ifBlank { "Medicine" }.take(120))
                    medicine.brand?.takeIf { it.isNotBlank() }?.let { put("brand", it.take(120)) }
                    medicine.activeIngredient?.takeIf { it.isNotBlank() }?.let { put("activeIngredient", it.take(120)) }
                    put("type", medicine.type.takeIf { it in VALID_MED_TYPES } ?: "OTHER")
                    medicine.strength?.takeIf { it.isNotBlank() }?.let { put("strength", it.take(60)) }
                    put("dosageAmount", medicine.dosageAmount.coerceIn(0.01, 10000.0))
                    put("dosageUnit", medicine.dosageUnit.ifBlank { "tablet" }.take(40))
                    put("frequencyType", medicine.frequencyType.ifBlank { "ONCE_DAILY" }.take(40))
                    medicine.scheduleSummary?.takeIf { it.isNotBlank() }?.let { put("scheduleSummary", it.take(300)) }
                    put("stockQuantity", medicine.stockQuantity.coerceIn(0.0, 1000000.0))
                    medicine.stockUnit?.takeIf { it.isNotBlank() }?.let { put("stockUnit", it.take(40)) }
                    put("refillThreshold", medicine.refillThreshold.coerceIn(0.0, 100000.0))
                    put("isActive", medicine.isActive)
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                if (snap.exists()) {
                    docRef.update(common).await()
                } else {
                    val createPayload = common + mapOf(
                        "userId" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                    docRef.set(createPayload).await()
                }
                Result.success(medicineId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.WRITE, docRef.path)
                Result.failure(e)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getMedicine(medicineId: String): Result<CloudMedicine?> {
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("medicines").document(medicineId)
            try {
                val data = docRef.get().await().toObject(
                    CloudMedicine::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                Result.success(data)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.GET, docRef.path)
                Result.failure(e)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveDoseRecord(doseId: String, dose: CloudDoseRecord): Result<String> {
        return try {
            val uid = requireUserId()
            require(doseId.isNotBlank()) { "Dose ID must not be blank" }
            val docRef = db.collection("users").document(uid).collection("doses").document(doseId)
            try {
                val snap = docRef.get().await()
                val safeStatus = dose.status.takeIf { it in VALID_DOSE_STATUSES } ?: "UPCOMING"
                val common = mapOf(
                    "profileId" to dose.profileId.ifBlank { "default" }.take(128),
                    "medicineName" to dose.medicineName.ifBlank { "Medicine" }.take(120),
                    "dosageLabel" to dose.dosageLabel.ifBlank { "1 unit" }.take(80),
                    "scheduledDate" to dose.scheduledDate.ifBlank { "1970-01-01" }.take(20),
                    "scheduledTime" to dose.scheduledTime.ifBlank { "00:00" }.take(10),
                    "status" to safeStatus,
                    "takenAtMillis" to dose.takenAtMillis.coerceAtLeast(0L),
                    "reminderAttempts" to dose.reminderAttempts.coerceIn(0, 50),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (snap.exists()) {
                    docRef.update(common).await()
                } else {
                    val createPayload = common + mapOf(
                        "userId" to uid,
                        "medicineId" to dose.medicineId.ifBlank { "med" }.take(128),
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                    docRef.set(createPayload).await()
                }
                Result.success(doseId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.WRITE, docRef.path)
                Result.failure(e)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun createCaregiverAlert(alertId: String, alert: CloudCaregiverAlert): Result<String> {
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("caregiver_alerts").document(alertId)
            val payload = mapOf(
                "userId" to uid,
                "profileId" to alert.profileId.ifBlank { "default" }.take(128),
                "profileName" to alert.profileName.ifBlank { "Profile" }.take(80),
                "medicineName" to alert.medicineName.ifBlank { "Medicine" }.take(120),
                "scheduledTime" to alert.scheduledTime.ifBlank { "00:00" }.take(10),
                "status" to "OVERDUE",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            try {
                docRef.set(payload).await()
                Result.success(alertId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.CREATE, docRef.path)
                Result.failure(e)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun acknowledgeCaregiverAlert(alertId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("caregiver_alerts").document(alertId)
            try {
                docRef.update(
                    mapOf(
                        "status" to "ACKNOWLEDGED",
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.UPDATE, docRef.path)
                Result.failure(e)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteMedicine(medicineId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("medicines").document(medicineId)
            try {
                docRef.delete().await()
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.DELETE, docRef.path)
                Result.failure(e)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private companion object {
        val VALID_ROLES = setOf("OWNER", "FAMILY_MEMBER", "CAREGIVER")
        val VALID_MED_TYPES = setOf("TABLET", "CAPSULE", "SYRUP", "DROPS", "INJECTION", "CREAM", "POWDER", "OTHER")
        val VALID_DOSE_STATUSES = setOf("UPCOMING", "DUE_NOW", "TAKEN", "SNOOZED", "MISSED", "SKIPPED")
    }
}
