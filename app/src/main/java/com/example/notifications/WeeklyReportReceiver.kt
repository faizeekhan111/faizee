package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.firebase.ClinicPreferencesStore
import com.example.data.model.OperationAccountRecord
import com.example.data.model.PatientSourceType
import com.example.data.model.PeriodRangeHelper
import com.example.data.model.WeeklySurgeryComparison
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONArray

class WeeklyReportReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val store = ClinicPreferencesStore(appContext)
                if (!store.weeklyAlertsEnabled.first()) return@launch

                val rawJson = store.operationAccountsJson.first()
                val records = decodeRecords(rawJson)
                val comparison = WeeklySurgeryComparison.compute(records)
                if (WeeklySurgeryNotifier.showWeeklySummaryNotification(appContext, comparison)) {
                    store.setLastNotifiedWeekKey(PeriodRangeHelper.currentWeekKey())
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun decodeRecords(raw: String?): List<OperationAccountRecord> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                OperationAccountRecord(
                    id = obj.getString("id"),
                    patientMrn = obj.optString("patientMrn"),
                    patientName = obj.optString("patientName"),
                    procedureName = obj.optString("procedureName"),
                    dateMillis = obj.optLong("dateMillis", 0L),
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

class WeeklyBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val store = ClinicPreferencesStore(appContext)
                if (store.weeklyAlertsEnabled.first()) {
                    WeeklySurgeryNotifier.scheduleWeeklyAlarm(appContext)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
