package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import org.json.JSONArray
import org.json.JSONObject

enum class MedicineType(val key: String, val labelFa: String, val labelEn: String) {
    TABLET("TABLET", "قرص", "Tablet"),
    CAPSULE("CAPSULE", "کپسول", "Capsule"),
    SYRUP("SYRUP", "شربت", "Syrup"),
    DROPS("DROPS", "قطره", "Drops"),
    INJECTION("INJECTION", "آمپول", "Injection"),
    CREAM("CREAM", "پماد / کرم", "Cream"),
    POWDER("POWDER", "پودر", "Powder"),
    OTHER("OTHER", "سایر", "Other");

    companion object {
        fun fromKey(key: String): MedicineType =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: OTHER
    }
}

enum class FrequencyType(val key: String, val labelFa: String, val labelEn: String, val defaultTimes: List<String>) {
    ONCE_DAILY("ONCE_DAILY", "روزی یک بار", "Once daily", listOf("08:00")),
    TWICE_DAILY("TWICE_DAILY", "روزی دو بار", "Twice daily", listOf("08:00", "20:00")),
    THREE_TIMES_DAILY("THREE_TIMES_DAILY", "روزی سه بار", "Three times daily", listOf("08:00", "14:00", "21:00")),
    FOUR_TIMES_DAILY("FOUR_TIMES_DAILY", "روزی چهار بار", "Four times daily", listOf("06:00", "12:00", "18:00", "23:00")),
    EVERY_X_HOURS("EVERY_X_HOURS", "هر چند ساعت یک‌بار", "Every X hours", listOf("08:00", "16:00")),
    SPECIFIC_WEEKDAYS("SPECIFIC_WEEKDAYS", "روزهای مشخص هفته", "Specific weekdays", listOf("09:00")),
    CUSTOM("CUSTOM", "برنامه سفارشی", "Custom schedule", listOf("08:00")),
    TEMPORARY_COURSE("TEMPORARY_COURSE", "دوره موقت", "Temporary course", listOf("08:00", "20:00")),
    AS_NEEDED("AS_NEEDED", "در صورت نیاز (PRN)", "As needed", emptyList());

    companion object {
        fun fromKey(key: String): FrequencyType =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: ONCE_DAILY
    }
}

enum class DoseStatus(val key: String) {
    UPCOMING("UPCOMING"),
    DUE_NOW("DUE_NOW"),
    TAKEN("TAKEN"),
    SNOOZED("SNOOZED"),
    MISSED("MISSED"),
    SKIPPED("SKIPPED");

    companion object {
        fun fromKey(key: String): DoseStatus =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: UPCOMING
    }
}

enum class FamilyRole(val key: String, val labelFa: String, val labelEn: String) {
    OWNER("OWNER", "صاحب حساب", "Owner"),
    FAMILY_MEMBER("FAMILY_MEMBER", "عضو خانواده", "Family member"),
    CAREGIVER("CAREGIVER", "مراقب", "Caregiver");

    companion object {
        fun fromKey(key: String): FamilyRole =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: FAMILY_MEMBER
    }
}

data class ScheduleTimeDose(
    val time: String,
    val dosageAmount: Double,
    val dosageUnit: String,
)

data class SnoozeEntry(
    val snoozedAtMillis: Long,
    val snoozedUntilMillis: Long,
    val minutes: Int,
)

data class AuditEntry(
    val timestampMillis: Long,
    val previousStatus: String,
    val newStatus: String,
    val note: String,
)

@Entity(tableName = "family_profiles")
data class FamilyProfileEntity(
    @PrimaryKey val id: String,
    val name: String,
    val role: String = FamilyRole.OWNER.key,
    val avatarPath: String? = null,
    val caregiverAlertsEnabled: Boolean = false,
    val consentGranted: Boolean = false,
    val isSynced: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "medicines")
data class MedicineEntity(
    @PrimaryKey val id: String,
    val profileId: String,
    val name: String,
    val brand: String? = null,
    val activeIngredient: String? = null,
    val type: String = MedicineType.TABLET.key,
    val strength: String? = null,
    val imagePath: String? = null,
    val dosageAmount: Double = 1.0,
    val dosageUnit: String = "tablet",
    val frequencyType: String = FrequencyType.ONCE_DAILY.key,
    val intervalHours: Int = 8,
    val scheduleEntriesJson: String = "[]",
    val startDateEpochDay: Long,
    val endDateEpochDay: Long? = null,
    val selectedDaysCsv: String = "1,2,3,4,5,6,7",
    val instructions: String? = null,
    val stockQuantity: Double = 0.0,
    val stockUnit: String = "tablet",
    val refillThreshold: Double = 5.0,
    val expirationEpochDay: Long? = null,
    val isActive: Boolean = true,
    val isDemo: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "dose_records",
    indices = [
        Index(
            value = ["medicineId", "profileId", "scheduledDateEpochDay", "scheduledTime"],
            unique = true
        ),
        Index(value = ["profileId", "scheduledDateEpochDay"])
    ]
)
data class DoseRecordEntity(
    @PrimaryKey val id: String,
    val medicineId: String,
    val profileId: String,
    val medicineName: String,
    val medicineType: String,
    val medicineImagePath: String? = null,
    val dosageAmount: Double,
    val dosageUnit: String,
    val instructions: String? = null,
    val scheduledDateEpochDay: Long,
    val scheduledTime: String,
    val scheduledAtMillis: Long,
    val status: String = DoseStatus.UPCOMING.key,
    val takenAtMillis: Long? = null,
    val snoozedUntilMillis: Long? = null,
    val reminderAttempts: Int = 0,
    val snoozeHistoryJson: String = "[]",
    val auditHistoryJson: String = "[]",
    val isDemo: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "reminder_events")
data class ReminderEventEntity(
    @PrimaryKey val id: String,
    val doseId: String,
    val medicineId: String,
    val profileId: String,
    val medicineName: String,
    val scheduledAtMillis: Long,
    val triggeredAtMillis: Long,
    val status: String,
    val message: String,
    val createdAt: Long = System.currentTimeMillis(),
)

object LocalJsonCodec {
    fun encodeScheduleEntries(entries: List<ScheduleTimeDose>): String {
        val arr = JSONArray()
        entries.forEach { entry ->
            arr.put(
                JSONObject().apply {
                    put("time", entry.time)
                    put("dosageAmount", entry.dosageAmount)
                    put("dosageUnit", entry.dosageUnit)
                }
            )
        }
        return arr.toString()
    }

    fun decodeScheduleEntries(json: String): List<ScheduleTimeDose> {
        return runCatching {
            val arr = JSONArray(json)
            (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                val time = obj.optString("time").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val amount = obj.optDouble("dosageAmount", 1.0)
                val unit = obj.optString("dosageUnit", "tablet")
                ScheduleTimeDose(time, amount, unit)
            }
        }.getOrDefault(emptyList())
    }

    fun encodeSnoozeHistory(entries: List<SnoozeEntry>): String {
        val arr = JSONArray()
        entries.forEach {
            arr.put(
                JSONObject().apply {
                    put("snoozedAtMillis", it.snoozedAtMillis)
                    put("snoozedUntilMillis", it.snoozedUntilMillis)
                    put("minutes", it.minutes)
                }
            )
        }
        return arr.toString()
    }

    fun decodeSnoozeHistory(json: String): List<SnoozeEntry> {
        return runCatching {
            val arr = JSONArray(json)
            (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                SnoozeEntry(
                    snoozedAtMillis = obj.optLong("snoozedAtMillis"),
                    snoozedUntilMillis = obj.optLong("snoozedUntilMillis"),
                    minutes = obj.optInt("minutes", 10),
                )
            }
        }.getOrDefault(emptyList())
    }

    fun encodeAuditHistory(entries: List<AuditEntry>): String {
        val arr = JSONArray()
        entries.forEach {
            arr.put(
                JSONObject().apply {
                    put("timestampMillis", it.timestampMillis)
                    put("previousStatus", it.previousStatus)
                    put("newStatus", it.newStatus)
                    put("note", it.note)
                }
            )
        }
        return arr.toString()
    }

    fun decodeAuditHistory(json: String): List<AuditEntry> {
        return runCatching {
            val arr = JSONArray(json)
            (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                AuditEntry(
                    timestampMillis = obj.optLong("timestampMillis"),
                    previousStatus = obj.optString("previousStatus"),
                    newStatus = obj.optString("newStatus"),
                    note = obj.optString("note"),
                )
            }
        }.getOrDefault(emptyList())
    }
}
