package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AccessCheckState
import com.example.data.model.ApprovedEmailEntry
import com.example.data.model.ClinicPatientItem
import com.example.data.model.ConflictResolution
import com.example.data.model.PatientDraft
import com.example.data.model.RecordConflict
import com.example.data.model.SavePatientOutcome
import com.example.data.model.SyncStatus
import com.example.data.model.UiState
import com.example.data.repository.ClinicRepository
import com.example.data.repository.ObservedPatientsPayload
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class ClinicViewModel(
    private val repository: ClinicRepository,
    val currentUserId: String,
    override val currentUserEmail: String,
) : ViewModel(), ClinicController {

    override val isLocalTestMode: Boolean = false

    private val _searchQuery = MutableStateFlow("")
    override val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    override val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    override val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    val accessState: StateFlow<AccessCheckState> =
        repository.observeAccessStatus(currentUserEmail)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = AccessCheckState.Checking,
            )

    private val patientsPayloadState: StateFlow<UiState<ObservedPatientsPayload>> =
        accessState.flatMapLatest { access ->
            if (access is AccessCheckState.Approved) {
                repository.observePatients()
                    .map<ObservedPatientsPayload, UiState<ObservedPatientsPayload>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val rootError = firestoreError ?: error
                        Log.w(TAG, "Error observing patients", rootError)
                        emit(UiState.Error(rootError.message ?: "Unable to load patient records."))
                    }
            } else {
                flowOf(UiState.Loading)
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading,
        )

    override val filteredPatientsState: StateFlow<UiState<List<ClinicPatientItem>>> =
        combine(patientsPayloadState, _searchQuery) { state, query ->
            when (state) {
                is UiState.Loading -> UiState.Loading
                is UiState.Error -> state
                is UiState.Success -> {
                    val trimmed = query.trim()
                    val filtered = if (trimmed.isEmpty()) {
                        state.data.items
                    } else {
                        state.data.items.filter { item ->
                            val r = item.record
                            r.nameEn.contains(trimmed, ignoreCase = true) ||
                                r.nameUr.contains(trimmed, ignoreCase = true) ||
                                r.mrn.contains(trimmed, ignoreCase = true) ||
                                r.phone.contains(trimmed, ignoreCase = true) ||
                                r.diagnosisEn.contains(trimmed, ignoreCase = true) ||
                                r.diagnosisUr.contains(trimmed, ignoreCase = true) ||
                                r.prescriptionEn.contains(trimmed, ignoreCase = true) ||
                                r.prescriptionUr.contains(trimmed, ignoreCase = true)
                        }
                    }
                    UiState.Success(filtered)
                }
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading,
        )

    override val conflicts: StateFlow<List<RecordConflict>> =
        repository.conflicts
            .map { it.values.toList() }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList(),
            )

    val isOnline: StateFlow<Boolean> =
        repository.isOnline
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = true,
            )

    override val unsyncedCount: StateFlow<Int> =
        combine(
            repository.pendingOfflineEdits,
            patientsPayloadState,
            repository.conflicts,
        ) { pendingEdits, payloadState, conflictMap ->
            val firestorePending = (payloadState as? UiState.Success)?.data?.items
                ?.count { it.hasPendingSync } ?: 0
            maxOf(pendingEdits.size + conflictMap.size, firestorePending)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = 0,
        )

    override val syncStatus: StateFlow<SyncStatus> =
        combine(
            isOnline,
            repository.isSyncingNow,
            unsyncedCount,
            patientsPayloadState,
        ) { online, syncingNow, unsynced, payloadState ->
            val firestorePending = (payloadState as? UiState.Success)?.data?.hasFirestorePendingWrites == true
            when {
                !online -> SyncStatus.OFFLINE
                syncingNow || firestorePending || unsynced > 0 -> SyncStatus.SYNCING
                else -> SyncStatus.SYNCED
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = SyncStatus.SYNCED,
        )

    override val approvedEmails: StateFlow<List<ApprovedEmailEntry>> =
        accessState.flatMapLatest { access ->
            if (access is AccessCheckState.Approved && access.isDoctorAdmin) {
                repository.observeApprovedEmails()
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        Log.w(TAG, "Error observing approved emails", firestoreError ?: error)
                        emit(emptyList())
                    }
            } else {
                flowOf(emptyList())
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList(),
        )

    init {
        viewModelScope.launch {
            combine(repository.isOnline, accessState) { online, access ->
                online && access is AccessCheckState.Approved
            }.collect { canSync ->
                if (canSync) {
                    repository.syncPendingOfflineEdits()
                }
            }
        }
    }

    override fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
    }

    override fun dismissBanner() {
        _bannerMessage.value = null
    }

    override fun syncNow() {
        viewModelScope.launch {
            repository.syncPendingOfflineEdits()
        }
    }

    override fun createPatient(draft: PatientDraft, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.createPatient(draft)
            _isSaving.value = false
            result.fold(
                onSuccess = { outcome ->
                    _bannerMessage.value = when (outcome) {
                        SavePatientOutcome.SYNCED_ONLINE -> "Patient record saved and synced."
                        SavePatientOutcome.QUEUED_OFFLINE -> "Saved offline. Will sync automatically when online."
                        SavePatientOutcome.CONFLICT_DETECTED -> "Sync conflict detected. Please choose which version to keep."
                    }
                    onDone(true)
                },
                onFailure = { err ->
                    _bannerMessage.value = err.message ?: "Unable to save patient record."
                    onDone(false)
                },
            )
        }
    }

    override fun savePatientEdit(
        patientId: String,
        baseVersion: Long,
        draft: PatientDraft,
        onDone: (SavePatientOutcome?) -> Unit,
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.savePatientEdit(patientId, baseVersion, draft)
            _isSaving.value = false
            result.fold(
                onSuccess = { outcome ->
                    _bannerMessage.value = when (outcome) {
                        SavePatientOutcome.SYNCED_ONLINE -> "Changes synced to cloud."
                        SavePatientOutcome.QUEUED_OFFLINE -> "Edited offline. Queued for safe sync."
                        SavePatientOutcome.CONFLICT_DETECTED -> "Record was modified on another device. Choose which version to keep."
                    }
                    onDone(outcome)
                },
                onFailure = { err ->
                    _bannerMessage.value = err.message ?: "Unable to update patient record."
                    onDone(null)
                },
            )
        }
    }

    override fun resolveConflict(patientId: String, resolution: ConflictResolution) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.resolveConflict(patientId, resolution)
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    _bannerMessage.value = when (resolution) {
                        ConflictResolution.KEEP_LOCAL -> "Kept your version and synced to cloud."
                        ConflictResolution.KEEP_CLOUD -> "Kept cloud version."
                        ConflictResolution.KEEP_BOTH -> "Saved both versions safely."
                    }
                },
                onFailure = { err ->
                    _bannerMessage.value = err.message ?: "Failed to resolve conflict."
                },
            )
        }
    }

    override fun deletePatient(patientId: String) {
        viewModelScope.launch {
            val result = repository.deletePatient(patientId)
            result.fold(
                onSuccess = {
                    _bannerMessage.value = "Patient record removed."
                },
                onFailure = { err ->
                    _bannerMessage.value = err.message ?: "Unable to delete patient record."
                },
            )
        }
    }

    override fun approveStaffEmail(email: String, displayName: String, role: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val result = repository.approveEmail(email, displayName, role, active = true)
            result.fold(
                onSuccess = {
                    _bannerMessage.value = "Approved $email for clinic access."
                    onResult(true)
                },
                onFailure = { err ->
                    _bannerMessage.value = err.message ?: "Failed to approve email."
                    onResult(false)
                },
            )
        }
    }

    override fun toggleStaffEmail(entry: ApprovedEmailEntry) {
        viewModelScope.launch {
            repository.toggleApprovedEmail(entry).onFailure { err ->
                _bannerMessage.value = err.message ?: "Failed to update staff status."
            }
        }
    }

    override fun removeStaffEmail(email: String) {
        viewModelScope.launch {
            repository.removeApprovedEmail(email).onFailure { err ->
                _bannerMessage.value = err.message ?: "Failed to remove email."
            }
        }
    }

    override suspend fun clearLocalUnsyncedBeforeForcedLogout() {
        repository.clearLocalUnsyncedBeforeForcedLogout()
    }

    private companion object {
        const val TAG = "ClinicViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
