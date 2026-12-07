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

    suspend fun upsertUserAccount(displayName: String, email: String?): Result<Unit> = runCatching {
        val uid = requireUserId()
        val docRef = db.collection("users").document(uid)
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
        try {
            if (existing.exists()) {
                docRef.update(payload.filterKeys { it != "userId" }).await()
            } else {
                docRef.set(payload).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            throw e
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

    suspend fun saveProfile(profileId: String, profile: CloudFamilyProfile): Result<String> = runCatching {
        val uid = requireUserId()
        require(profileId.isNotBlank()) { "Profile ID must not be blank" }
        val docRef = db.collection("users").document(uid).collection("profiles").document(profileId)
        try {
            val snap = docRef.get().await()
            if (snap.exists()) {
                val updates = mapOf(
                    "name" to profile.name.take(80),
                    "role" to profile.role,
                    "caregiverAlertsEnabled" to profile.caregiverAlertsEnabled,
                    "consentGranted" to profile.consentGranted,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                docRef.update(updates).await()
            } else {
                val payload = mapOf(
                    "userId" to uid,
                    "name" to profile.name.take(80),
                    "role" to profile.role,
                    "caregiverAlertsEnabled" to profile.caregiverAlertsEnabled,
                    "consentGranted" to profile.consentGranted,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(payload).await()
            }
            profileId
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            throw e
        }
    }

    suspend fun getProfile(profileId: String): Result<CloudFamilyProfile?> = runCatching {
        val uid = requireUserId()
        val docRef = db.collection("users").document(uid).collection("profiles").document(profileId)
        try {
            docRef.get().await().toObject(
                CloudFamilyProfile::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docRef.path)
            throw e
        }
    }

    suspend fun saveMedicine(medicineId: String, medicine: CloudMedicine): Result<String> = runCatching {
        val uid = requireUserId()
        require(medicineId.isNotBlank()) { "Medicine ID must not be blank" }
        val docRef = db.collection("users").document(uid).collection("medicines").document(medicineId)
        try {
            val snap = docRef.get().await()
            val common = buildMap<String, Any> {
                put("profileId", medicine.profileId)
                put("name", medicine.name.take(120))
                medicine.brand?.takeIf { it.isNotBlank() }?.let { put("brand", it.take(120)) }
                medicine.activeIngredient?.takeIf { it.isNotBlank() }?.let { put("activeIngredient", it.take(120)) }
                put("type", medicine.type)
                medicine.strength?.takeIf { it.isNotBlank() }?.let { put("strength", it.take(60)) }
                put("dosageAmount", medicine.dosageAmount.coerceAtLeast(0.01))
                put("dosageUnit", medicine.dosageUnit.ifBlank { "tablet" }.take(40))
                put("frequencyType", medicine.frequencyType.ifBlank { "ONCE_DAILY" }.take(40))
                medicine.scheduleSummary?.takeIf { it.isNotBlank() }?.let { put("scheduleSummary", it.take(300)) }
                put("stockQuantity", medicine.stockQuantity.coerceAtLeast(0.0))
                medicine.stockUnit?.takeIf { it.isNotBlank() }?.let { put("stockUnit", it.take(40)) }
                put("refillThreshold", medicine.refillThreshold.coerceAtLeast(0.0))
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
            medicineId
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            throw e
        }
    }

    suspend fun getMedicine(medicineId: String): Result<CloudMedicine?> = runCatching {
        val uid = requireUserId()
        val docRef = db.collection("users").document(uid).collection("medicines").document(medicineId)
        try {
            docRef.get().await().toObject(
                CloudMedicine::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docRef.path)
            throw e
        }
    }

    suspend fun saveDoseRecord(doseId: String, dose: CloudDoseRecord): Result<String> = runCatching {
        val uid = requireUserId()
        require(doseId.isNotBlank()) { "Dose ID must not be blank" }
        val docRef = db.collection("users").document(uid).collection("doses").document(doseId)
        try {
            val snap = docRef.get().await()
            val common = mapOf(
                "profileId" to dose.profileId,
                "medicineName" to dose.medicineName.take(120),
                "dosageLabel" to dose.dosageLabel.take(80),
                "scheduledDate" to dose.scheduledDate.take(20),
                "scheduledTime" to dose.scheduledTime.take(10),
                "status" to dose.status,
                "takenAtMillis" to dose.takenAtMillis.coerceAtLeast(0L),
                "reminderAttempts" to dose.reminderAttempts.coerceIn(0, 50),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (snap.exists()) {
                docRef.update(common).await()
            } else {
                val createPayload = common + mapOf(
                    "userId" to uid,
                    "medicineId" to dose.medicineId,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(createPayload).await()
            }
            doseId
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            throw e
        }
    }

    suspend fun createCaregiverAlert(alertId: String, alert: CloudCaregiverAlert): Result<String> = runCatching {
        val uid = requireUserId()
        val docRef = db.collection("users").document(uid).collection("caregiver_alerts").document(alertId)
        val payload = mapOf(
            "userId" to uid,
            "profileId" to alert.profileId,
            "profileName" to alert.profileName.take(80),
            "medicineName" to alert.medicineName.take(120),
            "scheduledTime" to alert.scheduledTime.take(10),
            "status" to "OVERDUE",
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        try {
            docRef.set(payload).await()
            alertId
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            throw e
        }
    }

    suspend fun acknowledgeCaregiverAlert(alertId: String): Result<Unit> = runCatching {
        val uid = requireUserId()
        val docRef = db.collection("users").document(uid).collection("caregiver_alerts").document(alertId)
        try {
            docRef.update(
                mapOf(
                    "status" to "ACKNOWLEDGED",
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            throw e
        }
    }

    suspend fun deleteMedicine(medicineId: String): Result<Unit> = runCatching {
        val uid = requireUserId()
        val docRef = db.collection("users").document(uid).collection("medicines").document(medicineId)
        try {
            docRef.delete().await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            throw e
        }
    }
}
