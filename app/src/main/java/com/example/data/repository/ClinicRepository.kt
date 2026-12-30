package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.connectivity.AndroidNetworkMonitor
import com.example.data.connectivity.NetworkMonitor
import com.example.data.firebase.ClinicPreferencesStore
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.AccessCheckState
import com.example.data.model.ApprovedEmailEntry
import com.example.data.model.ClinicPatientItem
import com.example.data.model.ConflictResolution
import com.example.data.model.PatientDraft
import com.example.data.model.PatientRecord
import com.example.data.model.PendingOfflineEdit
import com.example.data.model.RecordConflict
import com.example.data.model.SavePatientOutcome
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.Firebase
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

data class ObservedPatientsPayload(
    val items: List<ClinicPatientItem>,
    val hasFirestorePendingWrites: Boolean,
    val isFromCache: Boolean,
)

private class SyncConflictException(
    val serverRecord: PatientRecord,
) : Exception("Version conflict with cloud record")

object ClinicDatabaseProvider {
    @Volatile
    private var configuredInstance: FirebaseFirestore? = null

    fun getFirestore(context: Context): FirebaseFirestore {
        configuredInstance?.let { return it }
        synchronized(this) {
            configuredInstance?.let { return it }
            val databaseId = context.applicationContext.getString(R.string.firestore_database_id)
            val instance = FirebaseFirestore.getInstance(databaseId)
            try {
                val settings = FirebaseFirestoreSettings.Builder()
                    .setLocalCacheSettings(
                        PersistentCacheSettings.newBuilder()
                            .setSizeBytes(FirebaseFirestoreSettings.CACHE_SIZE_UNLIMITED)
                            .build()
                    )
                    .build()
                instance.firestoreSettings = settings
            } catch (e: IllegalStateException) {
                Log.w(TAG, "Firestore settings already initialized: ${e.message}")
            }
            configuredInstance = instance
            return instance
        }
    }

    private const val TAG = "ClinicDbProvider"
}

class ClinicRepository(
    private val db: FirebaseFirestore,
    private val prefsStore: ClinicPreferencesStore,
    private val networkMonitor: NetworkMonitor,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        db = ClinicDatabaseProvider.getFirestore(context.applicationContext),
        prefsStore = ClinicPreferencesStore(context.applicationContext),
        networkMonitor = AndroidNetworkMonitor(context.applicationContext),
    )

    private val _conflicts = MutableStateFlow<Map<String, RecordConflict>>(emptyMap())
    val conflicts: StateFlow<Map<String, RecordConflict>> = _conflicts.asStateFlow()

    private val _isSyncingNow = MutableStateFlow(false)
    val isSyncingNow: StateFlow<Boolean> = _isSyncingNow.asStateFlow()

    val isOnline: Flow<Boolean> = networkMonitor.isOnline

    val pendingOfflineEdits: Flow<Map<String, PendingOfflineEdit>> = prefsStore.pendingOfflineEdits

    private fun requireUser(): Pair<String, String> {
        val user = auth.currentUser
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        val email = user.email?.trim()?.lowercase()
            ?: throw IllegalStateException("Signed-in Google account has no email address.")
        return user.uid to email
    }

    fun observeAccessStatus(email: String): Flow<AccessCheckState> = flow {
        val normalizedEmail = email.trim().lowercase()
        if (normalizedEmail.isEmpty()) {
            emit(AccessCheckState.Denied(""))
            return@flow
        }

        val docPath = "approved_emails/$normalizedEmail"
        val cachedApproved = prefsStore.isEmailCachedApproved(normalizedEmail)
        if (cachedApproved && !networkMonitor.isCurrentlyOnline()) {
            emit(AccessCheckState.Approved(role = "staff", isDoctorAdmin = false))
        }

        emitAll(
            db.collection("approved_emails")
                .document(normalizedEmail)
                .snapshots(MetadataChanges.INCLUDE)
                .map { snapshot ->
                    if (snapshot.exists()) {
                        val active = snapshot.getBoolean("active") == true
                        val role = snapshot.getString("role") ?: "staff"
                        if (active) {
                            prefsStore.markEmailApproved(normalizedEmail)
                            AccessCheckState.Approved(role = role, isDoctorAdmin = role == "doctor")
                        } else {
                            prefsStore.removeCachedApprovedEmail(normalizedEmail)
                            AccessCheckState.Denied(normalizedEmail)
                        }
                    } else {
                        if (snapshot.metadata.isFromCache && prefsStore.isEmailCachedApproved(normalizedEmail)) {
                            AccessCheckState.Approved(role = "staff", isDoctorAdmin = false)
                        } else {
                            if (!snapshot.metadata.isFromCache) {
                                prefsStore.removeCachedApprovedEmail(normalizedEmail)
                            }
                            AccessCheckState.Denied(normalizedEmail)
                        }
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser != null) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, docPath)
                    }
                    if (prefsStore.isEmailCachedApproved(normalizedEmail)) {
                        emit(AccessCheckState.Approved(role = "staff", isDoctorAdmin = false))
                    } else {
                        emit(AccessCheckState.Error(firestoreError?.message ?: error.message ?: "Access check failed"))
                    }
                }
        )
    }

    fun observeApprovedEmails(): Flow<List<ApprovedEmailEntry>> = flow {
        val (_, email) = requireUser()
        val isDoctor = try {
            val myDoc = db.collection("approved_emails").document(email).get().await()
            myDoc.exists() &&
                myDoc.getBoolean("active") == true &&
                myDoc.getString("role") == "doctor"
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
        if (!isDoctor) {
            emit(emptyList())
            return@flow
        }
        val path = "approved_emails"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ApprovedEmailEntry::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.email }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser != null) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun approveEmail(
        targetEmail: String,
        displayName: String,
        role: String,
        active: Boolean = true,
    ): Result<Unit> {
        val normalized = targetEmail.trim().lowercase()
        val trimmedName = displayName.trim()
        val docPath = "approved_emails/$normalized"
        return try {
            val (uid, adminEmail) = requireUser()
            require(EMAIL_REGEX.matches(normalized)) { "Enter a valid email address." }
            require(trimmedName.isNotEmpty() && trimmedName.length <= 80) {
                "Display name must be 1 to 80 characters."
            }
            require(role == "doctor" || role == "staff") { "Role must be doctor or staff." }

            val docRef = db.collection("approved_emails").document(normalized)
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "displayName" to trimmedName,
                        "role" to role,
                        "active" to active,
                        "addedByEmail" to adminEmail,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "email" to normalized,
                        "displayName" to trimmedName,
                        "role" to role,
                        "active" to active,
                        "addedByUid" to uid,
                        "addedByEmail" to adminEmail,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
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

    suspend fun toggleApprovedEmail(entry: ApprovedEmailEntry): Result<Unit> {
        return approveEmail(
            targetEmail = entry.email,
            displayName = entry.displayName,
            role = entry.role,
            active = !entry.active,
        )
    }

    suspend fun removeApprovedEmail(email: String): Result<Unit> {
        val normalized = email.trim().lowercase()
        val docPath = "approved_emails/$normalized"
        return try {
            requireUser()
            db.collection("approved_emails").document(normalized).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    fun observePatients(): Flow<ObservedPatientsPayload> = flow {
        val (uid, _) = requireUser()
        val path = "patients"

        val firestoreFlow = db.collection(path)
            .whereEqualTo("clinicId", PatientRecord.CLINIC_ID)
            .snapshots(MetadataChanges.INCLUDE)
            .map { snapshot ->
                val records = snapshot.toObjects(
                    PatientRecord::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                val pendingIds = snapshot.documents
                    .filter { it.metadata.hasPendingWrites() }
                    .map { it.id }
                    .toSet()
                Triple(records, pendingIds, snapshot.metadata.isFromCache)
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

        emitAll(
            combine(
                firestoreFlow,
                prefsStore.pendingOfflineEdits,
                _conflicts,
            ) { (serverRecords, firestorePendingIds, isFromCache), pendingEdits, conflictMap ->
                val merged = serverRecords.map { record ->
                    val pending = pendingEdits[record.id]
                    val hasConflict = conflictMap.containsKey(record.id)
                    val displayRecord = if (pending != null) {
                        record.copy(
                            mrn = pending.mrn,
                            nameEn = pending.nameEn,
                            nameUr = pending.nameUr,
                            ageYears = pending.ageYears,
                            gender = pending.gender,
                            phone = pending.phone,
                            diagnosisEn = pending.diagnosisEn,
                            diagnosisUr = pending.diagnosisUr,
                            prescriptionEn = pending.prescriptionEn,
                            prescriptionUr = pending.prescriptionUr,
                            notes = pending.notes,
                            lastEditedByEmail = pending.editedByEmail,
                            lastEditedByUid = pending.editedByUid,
                            lastEditedDeviceId = pending.deviceId,
                            updatedAt = Timestamp(java.util.Date(pending.editedAtMillis)),
                        )
                    } else {
                        record
                    }
                    ClinicPatientItem(
                        record = displayRecord,
                        hasPendingSync = pending != null || record.id in firestorePendingIds,
                        hasConflict = hasConflict,
                    )
                }.sortedByDescending {
                    it.record.updatedAt ?: it.record.createdAt ?: Timestamp(0, 0)
                }

                ObservedPatientsPayload(
                    items = merged,
                    hasFirestorePendingWrites = firestorePendingIds.isNotEmpty(),
                    isFromCache = isFromCache,
                )
            }
        )
    }

    suspend fun createPatient(draft: PatientDraft): Result<SavePatientOutcome> {
        var docPath = "patients"
        return try {
            val validationError = draft.validate()
            require(validationError == null) { validationError ?: "Invalid patient input" }
            val (uid, email) = requireUser()
            val deviceId = prefsStore.getOrCreateDeviceId()

            val docRef = db.collection("patients").document()
            docPath = docRef.path
            val payload = mapOf(
                "clinicId" to PatientRecord.CLINIC_ID,
                "mrn" to draft.mrn.trim(),
                "nameEn" to draft.nameEn.trim(),
                "nameUr" to draft.nameUr.trim(),
                "ageYears" to draft.ageYears.toLong(),
                "gender" to draft.gender,
                "phone" to draft.phone.trim(),
                "diagnosisEn" to draft.diagnosisEn.trim(),
                "diagnosisUr" to draft.diagnosisUr.trim(),
                "prescriptionEn" to draft.prescriptionEn.trim(),
                "prescriptionUr" to draft.prescriptionUr.trim(),
                "notes" to draft.notes.trim(),
                "version" to 1L,
                "createdByUid" to uid,
                "lastEditedByUid" to uid,
                "lastEditedByEmail" to email,
                "lastEditedDeviceId" to deviceId,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )

            val task = docRef.set(payload)
            task.addOnFailureListener { e ->
                handleFirestoreError(e, OperationType.CREATE, docPath)
            }

            if (networkMonitor.isCurrentlyOnline()) {
                val completed = withTimeoutOrNull(2500L) {
                    task.await()
                    true
                }
                if (completed == true) {
                    Result.success(SavePatientOutcome.SYNCED_ONLINE)
                } else {
                    Result.success(SavePatientOutcome.QUEUED_OFFLINE)
                }
            } else {
                // Immediately cached in local Firestore persistence; will sync when online
                Result.success(SavePatientOutcome.QUEUED_OFFLINE)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun savePatientEdit(
        patientId: String,
        baseVersion: Long,
        draft: PatientDraft,
    ): Result<SavePatientOutcome> {
        val docPath = "patients/$patientId"
        return try {
            require(patientId.isNotBlank()) { "Patient ID must not be blank" }
            val validationError = draft.validate()
            require(validationError == null) { validationError ?: "Invalid patient input" }
            val (uid, email) = requireUser()
            val deviceId = prefsStore.getOrCreateDeviceId()

            val edit = PendingOfflineEdit(
                patientId = patientId,
                baseVersion = baseVersion,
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
                editedAtMillis = System.currentTimeMillis(),
                editedByUid = uid,
                editedByEmail = email,
                deviceId = deviceId,
            )

            if (!networkMonitor.isCurrentlyOnline()) {
                prefsStore.upsertPendingEdit(edit)
                return Result.success(SavePatientOutcome.QUEUED_OFFLINE)
            }

            try {
                applyVersionedTransaction(edit)
                prefsStore.removePendingEdit(patientId)
                Result.success(SavePatientOutcome.SYNCED_ONLINE)
            } catch (conflict: SyncConflictException) {
                prefsStore.removePendingEdit(patientId)
                _conflicts.value = _conflicts.value + (
                    patientId to RecordConflict(
                        patientId = patientId,
                        localEdit = edit,
                        serverRecord = conflict.serverRecord,
                    )
                )
                Result.success(SavePatientOutcome.CONFLICT_DETECTED)
            } catch (e: FirebaseFirestoreException) {
                if (e.code == FirebaseFirestoreException.Code.UNAVAILABLE ||
                    e.code == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED
                ) {
                    prefsStore.upsertPendingEdit(edit)
                    Result.success(SavePatientOutcome.QUEUED_OFFLINE)
                } else {
                    throw e
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun syncPendingOfflineEdits() {
        if (!networkMonitor.isCurrentlyOnline()) return
        if (auth.currentUser == null) return
        val pending = prefsStore.pendingOfflineEdits.first()
        if (pending.isEmpty()) return

        _isSyncingNow.value = true
        try {
            for ((patientId, edit) in pending) {
                if (!networkMonitor.isCurrentlyOnline()) break
                try {
                    applyVersionedTransaction(edit)
                    prefsStore.removePendingEdit(patientId)
                } catch (conflict: SyncConflictException) {
                    prefsStore.removePendingEdit(patientId)
                    _conflicts.value = _conflicts.value + (
                        patientId to RecordConflict(
                            patientId = patientId,
                            localEdit = edit,
                            serverRecord = conflict.serverRecord,
                        )
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    handleFirestoreError(e, OperationType.UPDATE, "patients/$patientId")
                }
            }
        } finally {
            _isSyncingNow.value = false
        }
    }

    suspend fun resolveConflict(
        patientId: String,
        resolution: ConflictResolution,
    ): Result<Unit> {
        val docPath = "patients/$patientId"
        return try {
            val conflict = _conflicts.value[patientId]
                ?: return Result.success(Unit)
            val (uid, email) = requireUser()
            val deviceId = prefsStore.getOrCreateDeviceId()

            when (resolution) {
                ConflictResolution.KEEP_CLOUD -> {
                    _conflicts.value = _conflicts.value - patientId
                    prefsStore.removePendingEdit(patientId)
                }
                ConflictResolution.KEEP_LOCAL -> {
                    val docRef = db.collection("patients").document(patientId)
                    db.runTransaction { tx ->
                        val latestSnap = tx.get(docRef)
                        val latestVersion = latestSnap.getLong("version") ?: conflict.serverRecord.version
                        tx.update(
                            docRef,
                            mapOf(
                                "mrn" to conflict.localEdit.mrn,
                                "nameEn" to conflict.localEdit.nameEn,
                                "nameUr" to conflict.localEdit.nameUr,
                                "ageYears" to conflict.localEdit.ageYears,
                                "gender" to conflict.localEdit.gender,
                                "phone" to conflict.localEdit.phone,
                                "diagnosisEn" to conflict.localEdit.diagnosisEn,
                                "diagnosisUr" to conflict.localEdit.diagnosisUr,
                                "prescriptionEn" to conflict.localEdit.prescriptionEn,
                                "prescriptionUr" to conflict.localEdit.prescriptionUr,
                                "notes" to conflict.localEdit.notes,
                                "version" to (latestVersion + 1L),
                                "lastEditedByUid" to uid,
                                "lastEditedByEmail" to email,
                                "lastEditedDeviceId" to deviceId,
                                "updatedAt" to FieldValue.serverTimestamp(),
                            )
                        )
                    }.await()
                    _conflicts.value = _conflicts.value - patientId
                }
                ConflictResolution.KEEP_BOTH -> {
                    val draftCopy = conflict.localEdit.toDraft().copy(
                        mrn = "${conflict.localEdit.mrn}-COPY".take(32)
                    )
                    createPatient(draftCopy).getOrThrow()
                    _conflicts.value = _conflicts.value - patientId
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deletePatient(patientId: String): Result<Unit> {
        val docPath = "patients/$patientId"
        return try {
            requireUser()
            require(patientId.isNotBlank()) { "Patient ID must not be blank" }
            prefsStore.removePendingEdit(patientId)
            _conflicts.value = _conflicts.value - patientId
            val task = db.collection("patients").document(patientId).delete()
            task.addOnFailureListener { e ->
                handleFirestoreError(e, OperationType.DELETE, docPath)
            }
            if (networkMonitor.isCurrentlyOnline()) {
                withTimeoutOrNull(2500L) { task.await() }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun clearLocalUnsyncedBeforeForcedLogout() {
        prefsStore.clearAllPendingEdits()
        _conflicts.value = emptyMap()
    }

    private suspend fun applyVersionedTransaction(edit: PendingOfflineEdit) {
        val docRef = db.collection("patients").document(edit.patientId)
        db.runTransaction { tx ->
            val snapshot = tx.get(docRef)
            if (!snapshot.exists()) {
                throw IllegalStateException("Record was deleted on another device.")
            }
            val serverRecord = snapshot.toObject(
                PatientRecord::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: throw IllegalStateException("Unable to read cloud patient record.")

            if (serverRecord.version != edit.baseVersion) {
                throw SyncConflictException(serverRecord)
            }

            tx.update(
                docRef,
                mapOf(
                    "mrn" to edit.mrn,
                    "nameEn" to edit.nameEn,
                    "nameUr" to edit.nameUr,
                    "ageYears" to edit.ageYears,
                    "gender" to edit.gender,
                    "phone" to edit.phone,
                    "diagnosisEn" to edit.diagnosisEn,
                    "diagnosisUr" to edit.diagnosisUr,
                    "prescriptionEn" to edit.prescriptionEn,
                    "prescriptionUr" to edit.prescriptionUr,
                    "notes" to edit.notes,
                    "version" to (edit.baseVersion + 1L),
                    "lastEditedByUid" to edit.editedByUid,
                    "lastEditedByEmail" to edit.editedByEmail,
                    "lastEditedDeviceId" to edit.deviceId,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
        }.await()
    }

    companion object {
        private val EMAIL_REGEX = Regex("^[a-z0-9._%+\\-]+@[a-z0-9.\\-]+\\.[a-z]{2,}$")
    }
}
