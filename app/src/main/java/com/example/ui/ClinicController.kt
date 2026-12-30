package com.example.ui

import com.example.data.model.ApprovedEmailEntry
import com.example.data.model.ClinicPatientItem
import com.example.data.model.ConflictResolution
import com.example.data.model.PatientDraft
import com.example.data.model.RecordConflict
import com.example.data.model.SavePatientOutcome
import com.example.data.model.SyncStatus
import com.example.data.model.UiState
import kotlinx.coroutines.flow.StateFlow

interface ClinicController {
    val currentUserEmail: String
    val isLocalTestMode: Boolean
    val filteredPatientsState: StateFlow<UiState<List<ClinicPatientItem>>>
    val searchQuery: StateFlow<String>
    val syncStatus: StateFlow<SyncStatus>
    val unsyncedCount: StateFlow<Int>
    val conflicts: StateFlow<List<RecordConflict>>
    val approvedEmails: StateFlow<List<ApprovedEmailEntry>>
    val bannerMessage: StateFlow<String?>
    val isSaving: StateFlow<Boolean>

    fun onSearchQueryChange(query: String)
    fun dismissBanner()
    fun syncNow()
    fun createPatient(draft: PatientDraft, onDone: (Boolean) -> Unit)
    fun savePatientEdit(
        patientId: String,
        baseVersion: Long,
        draft: PatientDraft,
        onDone: (SavePatientOutcome?) -> Unit,
    )
    fun resolveConflict(patientId: String, resolution: ConflictResolution)
    fun deletePatient(patientId: String)
    fun approveStaffEmail(email: String, displayName: String, role: String, onResult: (Boolean) -> Unit)
    fun toggleStaffEmail(entry: ApprovedEmailEntry)
    fun removeStaffEmail(email: String)
    suspend fun clearLocalUnsyncedBeforeForcedLogout()

    // Test-mode helpers (no-op in authenticated Firestore mode)
    fun toggleSimulatedOffline() {}
    fun simulateConflictOnFirstRecord() {}
}
