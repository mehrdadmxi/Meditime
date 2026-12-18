package com.example.data.remote

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class CloudFamilyProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val role: String = "OWNER",
    val caregiverAlertsEnabled: Boolean = false,
    val consentGranted: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CloudMedicine(
    @DocumentId val id: String = "",
    val userId: String = "",
    val profileId: String = "",
    val name: String = "",
    val brand: String? = null,
    val activeIngredient: String? = null,
    val type: String = "TABLET",
    val strength: String? = null,
    val dosageAmount: Double = 1.0,
    val dosageUnit: String = "tablet",
    val frequencyType: String = "ONCE_DAILY",
    val scheduleSummary: String? = null,
    val stockQuantity: Double = 0.0,
    val stockUnit: String? = null,
    val refillThreshold: Double = 5.0,
    @get:PropertyName("isActive") @PropertyName("isActive") val isActive: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CloudDoseRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val medicineId: String = "",
    val profileId: String = "",
    val medicineName: String = "",
    val dosageLabel: String = "",
    val scheduledDate: String = "",
    val scheduledTime: String = "",
    val status: String = "UPCOMING",
    val takenAtMillis: Long = 0L,
    val reminderAttempts: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CloudCaregiverAlert(
    @DocumentId val id: String = "",
    val userId: String = "",
    val profileId: String = "",
    val profileName: String = "",
    val medicineName: String = "",
    val scheduledTime: String = "",
    val status: String = "OVERDUE",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)
