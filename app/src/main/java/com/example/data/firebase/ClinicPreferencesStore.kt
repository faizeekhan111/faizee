package com.example.data.firebase

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.PendingOfflineEdit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private val Context.clinicDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "clinic_offline_store"
)

class ClinicPreferencesStore(private val context: Context) {

    private val dataStore = context.applicationContext.clinicDataStore

    val pendingOfflineEdits: Flow<Map<String, PendingOfflineEdit>> =
        dataStore.data.map { prefs ->
            decodePendingEdits(prefs[KEY_PENDING_EDITS])
        }

    val cachedApprovedEmails: Flow<Set<String>> =
        dataStore.data.map { prefs ->
            prefs[KEY_APPROVED_EMAILS] ?: emptySet()
        }

    suspend fun getOrCreateDeviceId(): String {
        val existing = dataStore.data.first()[KEY_DEVICE_ID]
        if (!existing.isNullOrBlank()) return existing
        val generated = "dev_" + UUID.randomUUID().toString().replace("-", "").take(16)
        dataStore.edit { prefs ->
            if (prefs[KEY_DEVICE_ID].isNullOrBlank()) {
                prefs[KEY_DEVICE_ID] = generated
            }
        }
        return dataStore.data.first()[KEY_DEVICE_ID] ?: generated
    }

    suspend fun upsertPendingEdit(edit: PendingOfflineEdit) {
        dataStore.edit { prefs ->
            val current = decodePendingEdits(prefs[KEY_PENDING_EDITS]).toMutableMap()
            current[edit.patientId] = edit
            prefs[KEY_PENDING_EDITS] = encodePendingEdits(current)
        }
    }

    suspend fun removePendingEdit(patientId: String) {
        dataStore.edit { prefs ->
            val current = decodePendingEdits(prefs[KEY_PENDING_EDITS]).toMutableMap()
            current.remove(patientId)
            prefs[KEY_PENDING_EDITS] = encodePendingEdits(current)
        }
    }

    suspend fun clearAllPendingEdits() {
        dataStore.edit { prefs ->
            prefs.remove(KEY_PENDING_EDITS)
        }
    }

    suspend fun markEmailApproved(email: String) {
        val normalized = email.trim().lowercase()
        if (normalized.isEmpty()) return
        dataStore.edit { prefs ->
            val set = (prefs[KEY_APPROVED_EMAILS] ?: emptySet()).toMutableSet()
            set.add(normalized)
            prefs[KEY_APPROVED_EMAILS] = set
        }
    }

    suspend fun removeCachedApprovedEmail(email: String) {
        val normalized = email.trim().lowercase()
        if (normalized.isEmpty()) return
        dataStore.edit { prefs ->
            val set = (prefs[KEY_APPROVED_EMAILS] ?: emptySet()).toMutableSet()
            set.remove(normalized)
            prefs[KEY_APPROVED_EMAILS] = set
        }
    }

    suspend fun isEmailCachedApproved(email: String): Boolean {
        val normalized = email.trim().lowercase()
        return dataStore.data.first()[KEY_APPROVED_EMAILS]?.contains(normalized) == true
    }

    val localTestPatientsJson: Flow<String?> =
        dataStore.data.map { prefs -> prefs[KEY_LOCAL_TEST_PATIENTS] }

    suspend fun saveLocalTestPatientsJson(json: String) {
        dataStore.edit { prefs ->
            prefs[KEY_LOCAL_TEST_PATIENTS] = json
        }
    }

    val lastMrnSequence: Flow<Long> =
        dataStore.data.map { prefs -> prefs[KEY_LAST_MRN_SEQUENCE] ?: 0L }

    suspend fun advanceLastMrnSequenceIfHigher(candidate: Long) {
        if (candidate <= 0L) return
        dataStore.edit { prefs ->
            val current = prefs[KEY_LAST_MRN_SEQUENCE] ?: 0L
            if (candidate > current) {
                prefs[KEY_LAST_MRN_SEQUENCE] = candidate
            }
        }
    }

    val operationAccountsJson: Flow<String?> =
        dataStore.data.map { prefs -> prefs[KEY_OPERATION_ACCOUNTS] }

    suspend fun saveOperationAccountsJson(json: String) {
        dataStore.edit { prefs ->
            prefs[KEY_OPERATION_ACCOUNTS] = json
        }
    }

    val weeklyAlertsEnabled: Flow<Boolean> =
        dataStore.data.map { prefs -> prefs[KEY_WEEKLY_ALERTS_ENABLED] ?: false }

    suspend fun setWeeklyAlertsEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_WEEKLY_ALERTS_ENABLED] = enabled
        }
    }

    suspend fun getLastNotifiedWeekKey(): String? {
        return dataStore.data.first()[KEY_LAST_NOTIFIED_WEEK]
    }

    suspend fun setLastNotifiedWeekKey(weekKey: String) {
        dataStore.edit { prefs ->
            prefs[KEY_LAST_NOTIFIED_WEEK] = weekKey
        }
    }

    val themeMode: Flow<com.example.data.model.ThemeMode> =
        dataStore.data.map { prefs ->
            com.example.data.model.ThemeMode.fromKey(prefs[KEY_THEME_MODE])
        }

    suspend fun setThemeMode(mode: com.example.data.model.ThemeMode) {
        dataStore.edit { prefs ->
            prefs[KEY_THEME_MODE] = mode.key
        }
    }

    val appLanguage: Flow<com.example.data.model.AppLanguage> =
        dataStore.data.map { prefs ->
            com.example.data.model.AppLanguage.fromKey(prefs[KEY_APP_LANGUAGE])
        }

    suspend fun setAppLanguage(language: com.example.data.model.AppLanguage) {
        dataStore.edit { prefs ->
            prefs[KEY_APP_LANGUAGE] = language.key
        }
    }

    val securitySettings: Flow<com.example.data.model.SecuritySettings> =
        dataStore.data.map { prefs ->
            com.example.data.model.SecuritySettings(
                pinEnabled = prefs[KEY_PIN_ENABLED] ?: false,
                pinHash = prefs[KEY_PIN_HASH].orEmpty(),
                pinSalt = prefs[KEY_PIN_SALT].orEmpty(),
                biometricEnabled = prefs[KEY_BIOMETRIC_ENABLED] ?: true,
                lockAccountsOnly = prefs[KEY_LOCK_ACCOUNTS_ONLY] ?: false,
                blockScreenshots = prefs[KEY_BLOCK_SCREENSHOTS] ?: false,
                autoLockTimeout = com.example.data.model.AutoLockTimeout.fromKey(prefs[KEY_AUTO_LOCK_TIMEOUT]),
            )
        }

    suspend fun savePin(pin: String) {
        require(com.example.data.model.PinSecurityUtil.isValidPin(pin)) { "PIN must be 4 digits." }
        val salt = com.example.data.model.PinSecurityUtil.generateSalt()
        val hash = com.example.data.model.PinSecurityUtil.hashPin(pin, salt)
        dataStore.edit { prefs ->
            prefs[KEY_PIN_SALT] = salt
            prefs[KEY_PIN_HASH] = hash
            prefs[KEY_PIN_ENABLED] = true
        }
    }

    suspend fun disablePin() {
        dataStore.edit { prefs ->
            prefs[KEY_PIN_ENABLED] = false
            prefs.remove(KEY_PIN_HASH)
            prefs.remove(KEY_PIN_SALT)
        }
    }

    suspend fun updateSecurityOptions(
        biometricEnabled: Boolean? = null,
        lockAccountsOnly: Boolean? = null,
        blockScreenshots: Boolean? = null,
        autoLockTimeout: com.example.data.model.AutoLockTimeout? = null,
    ) {
        dataStore.edit { prefs ->
            if (biometricEnabled != null) prefs[KEY_BIOMETRIC_ENABLED] = biometricEnabled
            if (lockAccountsOnly != null) prefs[KEY_LOCK_ACCOUNTS_ONLY] = lockAccountsOnly
            if (blockScreenshots != null) prefs[KEY_BLOCK_SCREENSHOTS] = blockScreenshots
            if (autoLockTimeout != null) prefs[KEY_AUTO_LOCK_TIMEOUT] = autoLockTimeout.key
        }
    }

    private fun encodePendingEdits(edits: Map<String, PendingOfflineEdit>): String {
        val arr = JSONArray()
        edits.values.forEach { edit ->
            arr.put(
                JSONObject().apply {
                    put("patientId", edit.patientId)
                    put("baseVersion", edit.baseVersion)
                    put("mrn", edit.mrn)
                    put("nameEn", edit.nameEn)
                    put("nameUr", edit.nameUr)
                    put("ageYears", edit.ageYears)
                    put("gender", edit.gender)
                    put("phone", edit.phone)
                    put("diagnosisEn", edit.diagnosisEn)
                    put("diagnosisUr", edit.diagnosisUr)
                    put("prescriptionEn", edit.prescriptionEn)
                    put("prescriptionUr", edit.prescriptionUr)
                    put("notes", edit.notes)
                    put("editedAtMillis", edit.editedAtMillis)
                    put("editedByUid", edit.editedByUid)
                    put("editedByEmail", edit.editedByEmail)
                    put("deviceId", edit.deviceId)
                }
            )
        }
        return arr.toString()
    }

    private fun decodePendingEdits(raw: String?): Map<String, PendingOfflineEdit> {
        if (raw.isNullOrBlank()) return emptyMap()
        return try {
            val arr = JSONArray(raw)
            val result = LinkedHashMap<String, PendingOfflineEdit>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val edit = PendingOfflineEdit(
                    patientId = obj.getString("patientId"),
                    baseVersion = obj.getLong("baseVersion"),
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
                    editedAtMillis = obj.optLong("editedAtMillis", 0L),
                    editedByUid = obj.optString("editedByUid"),
                    editedByEmail = obj.optString("editedByEmail"),
                    deviceId = obj.optString("deviceId"),
                )
                result[edit.patientId] = edit
            }
            result
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private companion object {
        val KEY_PENDING_EDITS = stringPreferencesKey("pending_offline_edits_json")
        val KEY_APPROVED_EMAILS = stringSetPreferencesKey("cached_approved_emails")
        val KEY_DEVICE_ID = stringPreferencesKey("clinic_device_id")
        val KEY_LOCAL_TEST_PATIENTS = stringPreferencesKey("local_test_patients_json")
        val KEY_LAST_MRN_SEQUENCE = longPreferencesKey("last_mrn_sequence")
        val KEY_OPERATION_ACCOUNTS = stringPreferencesKey("operation_accounts_json")
        val KEY_WEEKLY_ALERTS_ENABLED = booleanPreferencesKey("weekly_alerts_enabled")
        val KEY_LAST_NOTIFIED_WEEK = stringPreferencesKey("last_notified_week_key")
        val KEY_THEME_MODE = stringPreferencesKey("app_theme_mode")
        val KEY_APP_LANGUAGE = stringPreferencesKey("app_language_mode")
        val KEY_PIN_ENABLED = booleanPreferencesKey("security_pin_enabled")
        val KEY_PIN_HASH = stringPreferencesKey("security_pin_hash")
        val KEY_PIN_SALT = stringPreferencesKey("security_pin_salt")
        val KEY_BIOMETRIC_ENABLED = booleanPreferencesKey("security_biometric_enabled")
        val KEY_LOCK_ACCOUNTS_ONLY = booleanPreferencesKey("security_lock_accounts_only")
        val KEY_BLOCK_SCREENSHOTS = booleanPreferencesKey("security_block_screenshots")
        val KEY_AUTO_LOCK_TIMEOUT = stringPreferencesKey("security_auto_lock_timeout")
    }
}
