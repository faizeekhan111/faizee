package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.ClinicPreferencesStore
import com.example.data.model.ApprovedEmailEntry
import com.example.data.model.ClinicPatientItem
import com.example.data.model.ConflictResolution
import com.example.data.model.PatientDraft
import com.example.data.model.PatientRecord
import com.example.data.model.PendingOfflineEdit
import com.example.data.model.RecordConflict
import com.example.data.model.SavePatientOutcome
import com.example.data.model.SyncStatus
import com.example.data.model.UiState
import com.google.firebase.Timestamp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Date
import java.util.UUID

class LocalTestClinicViewModel(
    private val prefsStore: ClinicPreferencesStore,
) : ViewModel(), ClinicController {

    override val currentUserEmail: String = ""
    override val isLocalTestMode: Boolean = true

    private val _searchQuery = MutableStateFlow("")
    override val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    override val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    override val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _records = MutableStateFlow<List<PatientRecord>>(emptyList())
    private val _pendingIds = MutableStateFlow<Set<String>>(emptySet())
    private val _simulatedOffline = MutableStateFlow(false)
    private val _isSyncingNow = MutableStateFlow(false)
    private val _conflicts = MutableStateFlow<Map<String, RecordConflict>>(emptyMap())

    override val conflicts: StateFlow<List<RecordConflict>> =
        _conflicts.map { it.values.toList() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    override val approvedEmails: StateFlow<List<ApprovedEmailEntry>> =
        MutableStateFlow<List<ApprovedEmailEntry>>(emptyList()).asStateFlow()

    override val unsyncedCount: StateFlow<Int> =
        combine(_pendingIds, _conflicts) { pending, conflictMap ->
            pending.size + conflictMap.size
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0)

    override val syncStatus: StateFlow<SyncStatus> =
        combine(_simulatedOffline, _isSyncingNow, unsyncedCount) { offline, syncing, unsynced ->
            when {
                offline -> SyncStatus.OFFLINE
                syncing || unsynced > 0 -> SyncStatus.SYNCING
                else -> SyncStatus.SYNCED
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), SyncStatus.SYNCED)

    override val filteredPatientsState: StateFlow<UiState<List<ClinicPatientItem>>> =
        combine(_records, _pendingIds, _conflicts, _searchQuery) { list, pending, conflictMap, query ->
            val trimmed = query.trim()
            val mapped = list
                .filter { r ->
                    trimmed.isEmpty() ||
                        r.nameEn.contains(trimmed, ignoreCase = true) ||
                        r.nameUr.contains(trimmed, ignoreCase = true) ||
                        r.mrn.contains(trimmed, ignoreCase = true) ||
                        r.phone.contains(trimmed, ignoreCase = true) ||
                        r.diagnosisEn.contains(trimmed, ignoreCase = true) ||
                        r.diagnosisUr.contains(trimmed, ignoreCase = true) ||
                        r.prescriptionEn.contains(trimmed, ignoreCase = true) ||
                        r.prescriptionUr.contains(trimmed, ignoreCase = true)
                }
                .map { record ->
                    ClinicPatientItem(
                        record = record,
                        hasPendingSync = record.id in pending,
                        hasConflict = record.id in conflictMap,
                    )
                }
            UiState.Success(mapped)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    init {
        viewModelScope.launch {
            val savedJson = prefsStore.localTestPatientsJson.first()
            if (savedJson == null) {
                persistRecords(_records.value)
            } else {
                val decoded = withContext(Dispatchers.Default) { decodeRecords(savedJson) }
                _records.value = decoded
            }
        }
    }

    override fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
    }

    override fun dismissBanner() {
        _bannerMessage.value = null
    }

    override fun toggleSimulatedOffline() {
        val nextOffline = !_simulatedOffline.value
        _simulatedOffline.value = nextOffline
        if (nextOffline) {
            _bannerMessage.value = "Offline mode enabled. Create, edit, search, and print locally."
        } else {
            _bannerMessage.value = "Back online. Syncing pending local records…"
            syncNow()
        }
    }

    override fun syncNow() {
        if (_simulatedOffline.value) {
            _bannerMessage.value = "Currently offline. Turn network back on to sync."
            return
        }
        if (_pendingIds.value.isEmpty()) return
        viewModelScope.launch {
            _isSyncingNow.value = true
            delay(650L)
            _pendingIds.value = emptySet()
            _isSyncingNow.value = false
            _bannerMessage.value = "All local changes synced."
        }
    }

    override fun simulateConflictOnFirstRecord() {
        val target = _records.value.firstOrNull()
        if (target == null) {
            _bannerMessage.value = "Add a patient record first to simulate a 2-device conflict."
            return
        }
        val localEdit = PendingOfflineEdit(
            patientId = target.id,
            baseVersion = target.version,
            mrn = target.mrn,
            nameEn = target.nameEn,
            nameUr = target.nameUr,
            ageYears = target.ageYears,
            gender = target.gender,
            phone = target.phone,
            diagnosisEn = "${target.diagnosisEn} (Edited on Tablet Offline)".trim(),
            diagnosisUr = target.diagnosisUr,
            prescriptionEn = "${target.prescriptionEn}\n+ Vitamin D3 1000 IU daily".trim(),
            prescriptionUr = target.prescriptionUr,
            notes = target.notes,
            editedAtMillis = System.currentTimeMillis(),
            editedByUid = "clinic_device",
            editedByEmail = "",
            deviceId = "clinic_device",
        )
        val cloudRecord = target.copy(
            version = target.version + 1L,
            diagnosisEn = "${target.diagnosisEn} (Updated on Clinic PC)".trim(),
            prescriptionEn = "${target.prescriptionEn}\n+ ORS Sachet after meals".trim(),
            lastEditedByEmail = "",
            updatedAt = Timestamp(Date()),
        )
        _conflicts.value = _conflicts.value + (
            target.id to RecordConflict(
                patientId = target.id,
                localEdit = localEdit,
                serverRecord = cloudRecord,
            )
        )
        _bannerMessage.value = "Conflict simulated! Tap Resolve to choose which version to keep."
    }

    override fun createPatient(draft: PatientDraft, onDone: (Boolean) -> Unit) {
        val err = draft.validate()
        if (err != null) {
            _bannerMessage.value = err
            onDone(false)
            return
        }
        viewModelScope.launch {
            _isSaving.value = true
            val now = Timestamp(Date())
            val record = PatientRecord(
                id = "loc_" + UUID.randomUUID().toString().replace("-", "").take(12),
                clinicId = PatientRecord.CLINIC_ID,
                mrn = draft.mrn.trim(),
                nameEn = draft.nameEn.trim(),
                nameUr = draft.nameUr.trim(),
                ageYears = draft.ageYears.toLong(),
                gender = draft.gender,
                phone = draft.phone.trim(),
                diagnosisEn = draft.diagnosisEn.trim(),
                diagnosisUr = draft.diagnosisUr.trim(),
                prescriptionEn = draft.prescriptionEn.trim(),
                prescriptionUr = draft.prescriptionUr.trim(),
                notes = draft.notes.trim(),
                version = 1L,
                createdByUid = "clinic_device",
                lastEditedByUid = "clinic_device",
                lastEditedByEmail = "",
                lastEditedDeviceId = "clinic_device",
                createdAt = now,
                updatedAt = now,
            )
            val updated = listOf(record) + _records.value
            _records.value = updated
            if (_simulatedOffline.value) {
                _pendingIds.value = _pendingIds.value + record.id
                _bannerMessage.value = "Saved offline. Will sync when online."
            } else {
                _bannerMessage.value = "Patient record saved."
            }
            persistRecords(updated)
            com.example.data.model.MrnGenerator.extractSequence(record.mrn)?.let { seq ->
                prefsStore.advanceLastMrnSequenceIfHigher(seq)
            }
            _isSaving.value = false
            onDone(true)
        }
    }

    override fun savePatientEdit(
        patientId: String,
        baseVersion: Long,
        draft: PatientDraft,
        onDone: (SavePatientOutcome?) -> Unit,
    ) {
        val err = draft.validate()
        if (err != null) {
            _bannerMessage.value = err
            onDone(null)
            return
        }
        viewModelScope.launch {
            _isSaving.value = true
            val now = Timestamp(Date())
            val updated = _records.value.map { r ->
                if (r.id == patientId) {
                    r.copy(
                        mrn = draft.mrn.trim(),
                        nameEn = draft.nameEn.trim(),
                        nameUr = draft.nameUr.trim(),
                        ageYears = draft.ageYears.toLong(),
                        gender = draft.gender,
                        phone = draft.phone.trim(),
                        diagnosisEn = draft.diagnosisEn.trim(),
                        diagnosisUr = draft.diagnosisUr.trim(),
                        prescriptionEn = draft.prescriptionEn.trim(),
                        prescriptionUr = draft.prescriptionUr.trim(),
                        notes = draft.notes.trim(),
                        version = baseVersion + 1L,
                        updatedAt = now,
                    )
                } else {
                    r
                }
            }
            _records.value = updated
            persistRecords(updated)
            _isSaving.value = false
            if (_simulatedOffline.value) {
                _pendingIds.value = _pendingIds.value + patientId
                _bannerMessage.value = "Edited offline. Queued for sync."
                onDone(SavePatientOutcome.QUEUED_OFFLINE)
            } else {
                _bannerMessage.value = "Patient record updated."
                onDone(SavePatientOutcome.SYNCED_ONLINE)
            }
        }
    }

    override fun resolveConflict(patientId: String, resolution: ConflictResolution) {
        val conflict = _conflicts.value[patientId] ?: return
        viewModelScope.launch {
            val now = Timestamp(Date())
            val updated = when (resolution) {
                ConflictResolution.KEEP_LOCAL -> {
                    _records.value.map { r ->
                        if (r.id == patientId) {
                            r.copy(
                                diagnosisEn = conflict.localEdit.diagnosisEn,
                                diagnosisUr = conflict.localEdit.diagnosisUr,
                                prescriptionEn = conflict.localEdit.prescriptionEn,
                                prescriptionUr = conflict.localEdit.prescriptionUr,
                                version = conflict.serverRecord.version + 1L,
                                updatedAt = now,
                            )
                        } else r
                    }
                }
                ConflictResolution.KEEP_CLOUD -> {
                    _records.value.map { r ->
                        if (r.id == patientId) conflict.serverRecord else r
                    }
                }
                ConflictResolution.KEEP_BOTH -> {
                    val copyRecord = conflict.serverRecord.copy(
                        id = "loc_" + UUID.randomUUID().toString().replace("-", "").take(12),
                        mrn = "${conflict.localEdit.mrn}-COPY".take(32),
                        diagnosisEn = conflict.localEdit.diagnosisEn,
                        diagnosisUr = conflict.localEdit.diagnosisUr,
                        prescriptionEn = conflict.localEdit.prescriptionEn,
                        prescriptionUr = conflict.localEdit.prescriptionUr,
                        version = 1L,
                        createdAt = now,
                        updatedAt = now,
                    )
                    listOf(copyRecord) + _records.value.map { r ->
                        if (r.id == patientId) conflict.serverRecord else r
                    }
                }
            }
            _records.value = updated
            _conflicts.value = _conflicts.value - patientId
            _pendingIds.value = _pendingIds.value - patientId
            persistRecords(updated)
            _bannerMessage.value = "Conflict resolved."
        }
    }

    override fun deletePatient(patientId: String) {
        viewModelScope.launch {
            val updated = _records.value.filterNot { it.id == patientId }
            _records.value = updated
            _pendingIds.value = _pendingIds.value - patientId
            _conflicts.value = _conflicts.value - patientId
            persistRecords(updated)
            _bannerMessage.value = "Patient record removed."
        }
    }

    fun restorePatient(record: PatientRecord) {
        viewModelScope.launch {
            if (_records.value.any { it.id == record.id }) return@launch
            val updated = listOf(record) + _records.value
            _records.value = updated
            persistRecords(updated)
        }
    }

    fun getAllPatientsSnapshot(): List<PatientRecord> = _records.value

    suspend fun mergeImportedPatients(imported: List<PatientRecord>): Int {
        if (imported.isEmpty()) return 0
        val existingIds = _records.value.map { it.id }.toHashSet()
        val toAdd = imported.filter { it.id.isNotBlank() && existingIds.add(it.id) }
        if (toAdd.isEmpty()) return 0
        val updated = toAdd + _records.value
        _records.value = updated
        persistRecords(updated)
        val maxImportedSeq = updated
            .mapNotNull { com.example.data.model.MrnGenerator.extractSequence(it.mrn) }
            .maxOrNull() ?: 0L
        prefsStore.advanceLastMrnSequenceIfHigher(maxImportedSeq)
        return toAdd.size
    }

    override fun approveStaffEmail(
        email: String,
        displayName: String,
        role: String,
        onResult: (Boolean) -> Unit,
    ) {
        onResult(false)
    }

    override fun toggleStaffEmail(entry: ApprovedEmailEntry) {}

    override fun removeStaffEmail(email: String) {}

    override suspend fun clearLocalUnsyncedBeforeForcedLogout() {
        _pendingIds.value = emptySet()
        _conflicts.value = emptyMap()
    }

    private suspend fun persistRecords(list: List<PatientRecord>) {
        val json = withContext(Dispatchers.Default) {
            val arr = JSONArray()
            list.forEach { r ->
                arr.put(
                    JSONObject().apply {
                        put("id", r.id)
                        put("mrn", r.mrn)
                        put("nameEn", r.nameEn)
                        put("nameUr", r.nameUr)
                        put("ageYears", r.ageYears)
                        put("gender", r.gender)
                        put("phone", r.phone)
                        put("diagnosisEn", r.diagnosisEn)
                        put("diagnosisUr", r.diagnosisUr)
                        put("prescriptionEn", r.prescriptionEn)
                        put("prescriptionUr", r.prescriptionUr)
                        put("notes", r.notes)
                        put("version", r.version)
                        put("lastEditedByEmail", "")
                        put("createdAtMillis", r.createdAt?.toDate()?.time ?: System.currentTimeMillis())
                        put("updatedAtMillis", r.updatedAt?.toDate()?.time ?: System.currentTimeMillis())
                    }
                )
            }
            arr.toString()
        }
        prefsStore.saveLocalTestPatientsJson(json)
    }

    private fun decodeRecords(raw: String): List<PatientRecord> {
        return try {
            val arr = JSONArray(raw)
            val fallbackNow = System.currentTimeMillis()
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                val createdMs = obj.optLong("createdAtMillis", fallbackNow)
                val updatedMs = obj.optLong("updatedAtMillis", createdMs)
                PatientRecord(
                    id = obj.getString("id"),
                    clinicId = PatientRecord.CLINIC_ID,
                    mrn = obj.optString("mrn"),
                    nameEn = obj.optString("nameEn"),
                    nameUr = obj.optString("nameUr"),
                    ageYears = obj.optLong("ageYears", 0L),
                    gender = obj.optString("gender", "Male"),
                    phone = obj.optString("phone"),
                    diagnosisEn = obj.optString("diagnosisEn"),
                    diagnosisUr = obj.optString("diagnosisUr"),
                    prescriptionEn = obj.optString("prescriptionEn"),
                    prescriptionUr = obj.optString("prescriptionUr"),
                    notes = obj.optString("notes"),
                    version = obj.optLong("version", 1L),
                    lastEditedByEmail = "",
                    createdAt = Timestamp(Date(createdMs)),
                    updatedAt = Timestamp(Date(updatedMs)),
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
