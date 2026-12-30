package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class ApprovedEmailEntry(
    @DocumentId val id: String = "",
    val email: String = "",
    val displayName: String = "",
    val role: String = "staff",
    val active: Boolean = true,
    val addedByUid: String = "",
    val addedByEmail: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class PatientRecord(
    @DocumentId val id: String = "",
    val clinicId: String = CLINIC_ID,
    val mrn: String = "",
    val nameEn: String = "",
    val nameUr: String = "",
    val ageYears: Long = 0L,
    val gender: String = "Male",
    val phone: String = "",
    val diagnosisEn: String = "",
    val diagnosisUr: String = "",
    val prescriptionEn: String = "",
    val prescriptionUr: String = "",
    val notes: String = "",
    val version: Long = 1L,
    val createdByUid: String = "",
    val lastEditedByUid: String = "",
    val lastEditedByEmail: String = "",
    val lastEditedDeviceId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    companion object {
        const val CLINIC_ID = "main_clinic"
        val VALID_GENDERS = listOf("Male", "Female", "Other")
    }
}

object MrnGenerator {
    private val ALS_MRN_REGEX = Regex("^ALS-(\\d+)$", RegexOption.IGNORE_CASE)

    fun extractSequence(mrn: String): Long? {
        val match = ALS_MRN_REGEX.matchEntire(mrn.trim()) ?: return null
        return match.groupValues.getOrNull(1)?.toLongOrNull()?.takeIf { it >= 0L }
    }

    fun format(sequence: Long): String {
        val safe = sequence.coerceAtLeast(1L)
        return "ALS-${safe.toString().padStart(4, '0')}"
    }

    fun nextSequence(existingRecords: List<PatientRecord>, lastSavedSequence: Long = 0L): Long {
        val maxExisting = existingRecords.mapNotNull { extractSequence(it.mrn) }.maxOrNull() ?: 0L
        return maxOf(maxExisting, lastSavedSequence.coerceAtLeast(0L)) + 1L
    }

    fun nextMrn(existingRecords: List<PatientRecord>, lastSavedSequence: Long = 0L): String {
        return format(nextSequence(existingRecords, lastSavedSequence))
    }
}

data class PatientDraft(
    val mrn: String = "",
    val nameEn: String = "",
    val nameUr: String = "",
    val ageYears: Int = 0,
    val gender: String = "Male",
    val phone: String = "",
    val diagnosisEn: String = "",
    val diagnosisUr: String = "",
    val prescriptionEn: String = "",
    val prescriptionUr: String = "",
    val notes: String = "",
) {
    fun validate(): String? {
        val trimmedMrn = mrn.trim()
        val trimmedName = nameEn.trim()
        return when {
            trimmedMrn.isEmpty() || trimmedMrn.length > 32 -> "MRN must be 1 to 32 characters."
            trimmedName.isEmpty() || trimmedName.length > 100 -> "Patient English name must be 1 to 100 characters."
            nameUr.trim().length > 120 -> "Patient Urdu name must be under 120 characters."
            ageYears < 0 || ageYears > 150 -> "Age must be between 0 and 150."
            gender !in PatientRecord.VALID_GENDERS -> "Please select a valid gender."
            phone.trim().length > 30 -> "Phone number must be under 30 characters."
            diagnosisEn.trim().length > 300 -> "English diagnosis must be under 300 characters."
            diagnosisUr.trim().length > 300 -> "Urdu diagnosis must be under 300 characters."
            prescriptionEn.trim().length > 1000 -> "English prescription must be under 1000 characters."
            prescriptionUr.trim().length > 1000 -> "Urdu prescription must be under 1000 characters."
            notes.trim().length > 1000 -> "Notes must be under 1000 characters."
            else -> null
        }
    }
}

data class PendingOfflineEdit(
    val patientId: String,
    val baseVersion: Long,
    val mrn: String,
    val nameEn: String,
    val nameUr: String,
    val ageYears: Long,
    val gender: String,
    val phone: String,
    val diagnosisEn: String,
    val diagnosisUr: String,
    val prescriptionEn: String,
    val prescriptionUr: String,
    val notes: String,
    val editedAtMillis: Long,
    val editedByUid: String,
    val editedByEmail: String,
    val deviceId: String,
) {
    fun toDraft(): PatientDraft = PatientDraft(
        mrn = mrn,
        nameEn = nameEn,
        nameUr = nameUr,
        ageYears = ageYears.toInt(),
        gender = gender,
        phone = phone,
        diagnosisEn = diagnosisEn,
        diagnosisUr = diagnosisUr,
        prescriptionEn = prescriptionEn,
        prescriptionUr = prescriptionUr,
        notes = notes,
    )
}

data class RecordConflict(
    val patientId: String,
    val localEdit: PendingOfflineEdit,
    val serverRecord: PatientRecord,
)

data class ClinicPatientItem(
    val record: PatientRecord,
    val hasPendingSync: Boolean,
    val hasConflict: Boolean,
)

enum class SyncStatus {
    OFFLINE,
    SYNCING,
    SYNCED,
}

enum class SavePatientOutcome {
    SYNCED_ONLINE,
    QUEUED_OFFLINE,
    CONFLICT_DETECTED,
}

enum class ConflictResolution {
    KEEP_LOCAL,
    KEEP_CLOUD,
    KEEP_BOTH,
}

sealed interface AccessCheckState {
    data object Checking : AccessCheckState
    data class Approved(val role: String, val isDoctorAdmin: Boolean) : AccessCheckState
    data class Denied(val email: String) : AccessCheckState
    data class Error(val message: String) : AccessCheckState
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
