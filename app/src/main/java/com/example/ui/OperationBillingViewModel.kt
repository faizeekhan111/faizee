package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.ClinicPreferencesStore
import com.example.data.model.OperationAccountDraft
import com.example.data.model.OperationAccountRecord
import com.example.data.model.OperationAccountSummary
import com.example.data.model.PatientSourceType
import com.example.data.model.PeriodFilter
import com.example.data.model.PeriodRangeHelper
import com.example.data.model.WeeklySurgeryComparison
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class AccountsFilter(val label: String) {
    ALL("All Cases"),
    PACKAGE("Package"),
    DIRECT("Direct / Self"),
    AD_REFERRAL("From Ad"),
    DISCOUNTED("Discounted"),
    HIGH_VALUE("Rs 50k+"),
}

class OperationBillingViewModel(
    private val prefsStore: ClinicPreferencesStore,
) : ViewModel() {

    private val _records = MutableStateFlow<List<OperationAccountRecord>>(emptyList())
    val records: StateFlow<List<OperationAccountRecord>> = _records.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _activeFilter = MutableStateFlow(AccountsFilter.ALL)
    val activeFilter: StateFlow<AccountsFilter> = _activeFilter.asStateFlow()

    private val _periodFilter = MutableStateFlow(PeriodFilter.THIS_MONTH)
    val periodFilter: StateFlow<PeriodFilter> = _periodFilter.asStateFlow()

    private val initialMonthBounds = PeriodRangeHelper.monthBounds(0)
    private val _customStartMillis = MutableStateFlow(initialMonthBounds.first)
    val customStartMillis: StateFlow<Long> = _customStartMillis.asStateFlow()

    private val _customEndMillis = MutableStateFlow(System.currentTimeMillis())
    val customEndMillis: StateFlow<Long> = _customEndMillis.asStateFlow()

    private val _weeklyAlertsEnabled = MutableStateFlow(false)
    val weeklyAlertsEnabled: StateFlow<Boolean> = _weeklyAlertsEnabled.asStateFlow()

    private val periodFilteredRecords: StateFlow<List<OperationAccountRecord>> =
        combine(_records, _periodFilter, _customStartMillis, _customEndMillis) { list, period, cStart, cEnd ->
            val now = System.currentTimeMillis()
            val (start, end) = when (period) {
                PeriodFilter.THIS_MONTH -> PeriodRangeHelper.monthBounds(0, now)
                PeriodFilter.LAST_MONTH -> PeriodRangeHelper.monthBounds(-1, now)
                PeriodFilter.THIS_WEEK -> (now - 7L * 86_400_000L) to now
                PeriodFilter.CUSTOM -> minOf(cStart, cEnd) to maxOf(cStart, cEnd)
                PeriodFilter.ALL_TIME -> Long.MIN_VALUE to Long.MAX_VALUE
            }
            list.filter { it.dateMillis in start..end }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), _records.value)

    val filteredRecords: StateFlow<List<OperationAccountRecord>> =
        combine(periodFilteredRecords, _searchQuery, _activeFilter) { list, query, filter ->
            val q = query.trim()
            list.filter { rec ->
                val matchesFilter = when (filter) {
                    AccountsFilter.ALL -> true
                    AccountsFilter.PACKAGE -> rec.patientSource == PatientSourceType.PACKAGE
                    AccountsFilter.DIRECT -> rec.patientSource == PatientSourceType.DIRECT
                    AccountsFilter.AD_REFERRAL -> rec.patientSource == PatientSourceType.AD_REFERRAL
                    AccountsFilter.DISCOUNTED -> rec.discountAmount > 0L
                    AccountsFilter.HIGH_VALUE -> rec.totalOperationCharge >= 50_000L
                }
                val matchesQuery = q.isEmpty() ||
                    rec.patientName.contains(q, ignoreCase = true) ||
                    rec.patientMrn.contains(q, ignoreCase = true) ||
                    rec.procedureName.contains(q, ignoreCase = true)
                matchesFilter && matchesQuery
            }.sortedByDescending { it.dateMillis }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), _records.value)

    val summary: StateFlow<OperationAccountSummary> =
        periodFilteredRecords.map { OperationAccountSummary.fromRecords(it) }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5000L),
                OperationAccountSummary.fromRecords(_records.value),
            )

    val weeklyComparison: StateFlow<WeeklySurgeryComparison> =
        _records.map { WeeklySurgeryComparison.compute(it) }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5000L),
                WeeklySurgeryComparison.compute(_records.value),
            )

    init {
        viewModelScope.launch {
            _weeklyAlertsEnabled.value = prefsStore.weeklyAlertsEnabled.first()
            val savedJson = prefsStore.operationAccountsJson.first()
            if (savedJson == null) {
                persist(_records.value)
            } else {
                val decoded = withContext(Dispatchers.Default) { decode(savedJson) }
                _records.value = decoded
            }
        }
    }

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
    }

    fun onFilterChange(filter: AccountsFilter) {
        _activeFilter.value = filter
    }

    fun onPeriodFilterChange(period: PeriodFilter) {
        _periodFilter.value = period
    }

    fun setCustomStartMillis(millis: Long) {
        _customStartMillis.value = millis
        _periodFilter.value = PeriodFilter.CUSTOM
    }

    fun setCustomEndMillis(millis: Long) {
        _customEndMillis.value = millis
        _periodFilter.value = PeriodFilter.CUSTOM
    }

    fun setWeeklyAlertsEnabled(enabled: Boolean) {
        _weeklyAlertsEnabled.value = enabled
        viewModelScope.launch {
            prefsStore.setWeeklyAlertsEnabled(enabled)
        }
    }

    suspend fun shouldAutoNotifyThisWeek(): Boolean {
        if (!prefsStore.weeklyAlertsEnabled.first()) return false
        val currentWeek = PeriodRangeHelper.currentWeekKey()
        return prefsStore.getLastNotifiedWeekKey() != currentWeek
    }

    suspend fun markCurrentWeekNotified() {
        prefsStore.setLastNotifiedWeekKey(PeriodRangeHelper.currentWeekKey())
    }

    fun saveAccount(editingId: String?, draft: OperationAccountDraft): String? {
        val error = draft.validate()
        if (error != null) return error

        val updated = if (editingId == null) {
            val newRec = OperationAccountRecord(
                id = "op_" + UUID.randomUUID().toString().replace("-", "").take(10),
                patientMrn = draft.patientMrn.trim().ifBlank { "OP-${System.currentTimeMillis() % 10000}" },
                patientName = draft.patientName.trim(),
                procedureName = draft.procedureName.trim(),
                dateMillis = draft.dateMillis,
                totalOperationCharge = draft.totalOperationCharge,
                discountAmount = draft.discountAmount,
                medicineCost = draft.medicineCost,
                anesthesiaFee = draft.anesthesiaFee,
                machineMaintenanceReserve = draft.machineMaintenanceReserve,
                attendantFee = draft.attendantFee,
                assistantFee = draft.assistantFee,
                otStaffFee = draft.otStaffFee,
                patientSource = draft.patientSource,
                notes = draft.notes.trim(),
            )
            listOf(newRec) + _records.value
        } else {
            _records.value.map { r ->
                if (r.id == editingId) {
                    r.copy(
                        patientMrn = draft.patientMrn.trim(),
                        patientName = draft.patientName.trim(),
                        procedureName = draft.procedureName.trim(),
                        dateMillis = draft.dateMillis,
                        totalOperationCharge = draft.totalOperationCharge,
                        discountAmount = draft.discountAmount,
                        medicineCost = draft.medicineCost,
                        anesthesiaFee = draft.anesthesiaFee,
                        machineMaintenanceReserve = draft.machineMaintenanceReserve,
                        attendantFee = draft.attendantFee,
                        assistantFee = draft.assistantFee,
                        otStaffFee = draft.otStaffFee,
                        patientSource = draft.patientSource,
                        notes = draft.notes.trim(),
                    )
                } else {
                    r
                }
            }
        }

        _records.value = updated
        viewModelScope.launch { persist(updated) }
        return null
    }

    fun deleteAccount(id: String) {
        val updated = _records.value.filterNot { it.id == id }
        _records.value = updated
        viewModelScope.launch { persist(updated) }
    }

    fun restoreAccount(record: OperationAccountRecord) {
        if (_records.value.any { it.id == record.id }) return
        val updated = listOf(record) + _records.value
        _records.value = updated
        viewModelScope.launch { persist(updated) }
    }

    suspend fun mergeImportedAccounts(imported: List<OperationAccountRecord>): Int {
        if (imported.isEmpty()) return 0
        val existingIds = _records.value.map { it.id }.toHashSet()
        val toAdd = imported.filter { it.id.isNotBlank() && existingIds.add(it.id) }
        if (toAdd.isEmpty()) return 0
        val updated = toAdd + _records.value
        _records.value = updated
        persist(updated)
        return toAdd.size
    }

    private suspend fun persist(list: List<OperationAccountRecord>) {
        val json = withContext(Dispatchers.Default) {
            val arr = JSONArray()
            list.forEach { r ->
                arr.put(
                    JSONObject().apply {
                        put("id", r.id)
                        put("patientMrn", r.patientMrn)
                        put("patientName", r.patientName)
                        put("procedureName", r.procedureName)
                        put("dateMillis", r.dateMillis)
                        put("totalOperationCharge", r.totalOperationCharge)
                        put("discountAmount", r.discountAmount)
                        put("medicineCost", r.medicineCost)
                        put("anesthesiaFee", r.anesthesiaFee)
                        put("machineMaintenanceReserve", r.machineMaintenanceReserve)
                        put("attendantFee", r.attendantFee)
                        put("assistantFee", r.assistantFee)
                        put("otStaffFee", r.otStaffFee)
                        put("patientSource", r.patientSource.key)
                        put("notes", r.notes)
                    }
                )
            }
            arr.toString()
        }
        prefsStore.saveOperationAccountsJson(json)
    }

    private fun decode(raw: String): List<OperationAccountRecord> {
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                OperationAccountRecord(
                    id = obj.getString("id"),
                    patientMrn = obj.optString("patientMrn"),
                    patientName = obj.optString("patientName"),
                    procedureName = obj.optString("procedureName"),
                    dateMillis = obj.optLong("dateMillis", System.currentTimeMillis()),
                    totalOperationCharge = obj.optLong("totalOperationCharge", 0L),
                    discountAmount = obj.optLong("discountAmount", 0L),
                    medicineCost = obj.optLong("medicineCost", 0L),
                    anesthesiaFee = obj.optLong("anesthesiaFee", 0L),
                    machineMaintenanceReserve = obj.optLong("machineMaintenanceReserve", 0L),
                    attendantFee = obj.optLong("attendantFee", 0L),
                    assistantFee = obj.optLong("assistantFee", 0L),
                    otStaffFee = obj.optLong("otStaffFee", 0L),
                    patientSource = PatientSourceType.fromKey(obj.optString("patientSource")),
                    notes = obj.optString("notes"),
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
