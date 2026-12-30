package com.example.data.model

import java.text.NumberFormat
import java.util.Calendar
import java.util.Locale

enum class PatientSourceType(val key: String, val label: String) {
    PACKAGE("PACKAGE", "Package"),
    DIRECT("DIRECT", "Direct / Self"),
    AD_REFERRAL("AD_REFERRAL", "Ad / Social");

    companion object {
        fun fromKey(raw: String?): PatientSourceType {
            return entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: DIRECT
        }
    }
}

enum class ThemeMode(val key: String) {
    SYSTEM("SYSTEM"),
    LIGHT("LIGHT"),
    DARK("DARK");

    companion object {
        fun fromKey(raw: String?): ThemeMode {
            return entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: LIGHT
        }
    }
}

enum class AppLanguage(val key: String) {
    EN("EN"),
    UR("UR"),
    ROMAN_UR("ROMAN_UR");

    companion object {
        fun fromKey(raw: String?): AppLanguage {
            return entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: EN
        }
    }
}

data class OperationAccountRecord(
    val id: String,
    val patientMrn: String,
    val patientName: String,
    val procedureName: String,
    val dateMillis: Long,
    val totalOperationCharge: Long,
    val discountAmount: Long,
    val medicineCost: Long,
    val anesthesiaFee: Long,
    val machineMaintenanceReserve: Long,
    val attendantFee: Long,
    val assistantFee: Long = 0L,
    val otStaffFee: Long = 0L,
    val patientSource: PatientSourceType = PatientSourceType.DIRECT,
    val notes: String = "",
) {
    val netBillable: Long
        get() = (totalOperationCharge - discountAmount).coerceAtLeast(0L)

    val totalExpenses: Long
        get() = medicineCost + anesthesiaFee + machineMaintenanceReserve +
            attendantFee + assistantFee + otStaffFee

    val netProfit: Long
        get() = netBillable - totalExpenses
}

data class OperationAccountDraft(
    val patientMrn: String = "",
    val patientName: String = "",
    val procedureName: String = "",
    val dateMillis: Long = System.currentTimeMillis(),
    val totalOperationCharge: Long = 0L,
    val discountAmount: Long = 0L,
    val medicineCost: Long = 0L,
    val anesthesiaFee: Long = 0L,
    val machineMaintenanceReserve: Long = 0L,
    val attendantFee: Long = 0L,
    val assistantFee: Long = 0L,
    val otStaffFee: Long = 0L,
    val patientSource: PatientSourceType = PatientSourceType.DIRECT,
    val notes: String = "",
) {
    val netBillable: Long
        get() = (totalOperationCharge - discountAmount).coerceAtLeast(0L)

    val totalExpenses: Long
        get() = medicineCost + anesthesiaFee + machineMaintenanceReserve +
            attendantFee + assistantFee + otStaffFee

    val netProfit: Long
        get() = netBillable - totalExpenses

    fun validate(): String? {
        return when {
            patientName.trim().isEmpty() -> "Enter the patient name."
            procedureName.trim().isEmpty() -> "Enter the operation / procedure name."
            totalOperationCharge <= 0L -> "Total operation charge must be greater than 0."
            discountAmount < 0L -> "Discount cannot be negative."
            discountAmount > totalOperationCharge -> "Discount cannot exceed total operation charge."
            medicineCost < 0L || anesthesiaFee < 0L || machineMaintenanceReserve < 0L ||
                attendantFee < 0L || assistantFee < 0L || otStaffFee < 0L ->
                "Expense amounts cannot be negative."
            else -> null
        }
    }
}

data class OperationAccountSummary(
    val caseCount: Int = 0,
    val grossCharges: Long = 0L,
    val totalDiscounts: Long = 0L,
    val netCollected: Long = 0L,
    val totalMedicine: Long = 0L,
    val totalAnesthesia: Long = 0L,
    val totalMaintenance: Long = 0L,
    val totalAttendant: Long = 0L,
    val totalAssistant: Long = 0L,
    val totalOtStaff: Long = 0L,
    val totalExpenses: Long = 0L,
    val netSurgeonBalance: Long = 0L,
    val packageCount: Int = 0,
    val directCount: Int = 0,
    val adReferralCount: Int = 0,
) {
    companion object {
        fun fromRecords(records: List<OperationAccountRecord>): OperationAccountSummary {
            var gross = 0L
            var discounts = 0L
            var med = 0L
            var anes = 0L
            var maint = 0L
            var att = 0L
            var asst = 0L
            var otStaff = 0L
            var pkgCnt = 0
            var dirCnt = 0
            var adCnt = 0
            records.forEach { r ->
                gross += r.totalOperationCharge
                discounts += r.discountAmount
                med += r.medicineCost
                anes += r.anesthesiaFee
                maint += r.machineMaintenanceReserve
                att += r.attendantFee
                asst += r.assistantFee
                otStaff += r.otStaffFee
                when (r.patientSource) {
                    PatientSourceType.PACKAGE -> pkgCnt++
                    PatientSourceType.DIRECT -> dirCnt++
                    PatientSourceType.AD_REFERRAL -> adCnt++
                }
            }
            val netCol = (gross - discounts).coerceAtLeast(0L)
            val totExp = med + anes + maint + att + asst + otStaff
            return OperationAccountSummary(
                caseCount = records.size,
                grossCharges = gross,
                totalDiscounts = discounts,
                netCollected = netCol,
                totalMedicine = med,
                totalAnesthesia = anes,
                totalMaintenance = maint,
                totalAttendant = att,
                totalAssistant = asst,
                totalOtStaff = otStaff,
                totalExpenses = totExp,
                netSurgeonBalance = netCol - totExp,
                packageCount = pkgCnt,
                directCount = dirCnt,
                adReferralCount = adCnt,
            )
        }
    }
}

enum class WeeklyTrend {
    UP,
    DOWN,
    SAME,
}

data class WeeklySurgeryComparison(
    val thisWeekCount: Int,
    val lastWeekCount: Int,
    val thisWeekNetBalance: Long,
    val lastWeekNetBalance: Long,
) {
    val delta: Int
        get() = thisWeekCount - lastWeekCount

    val trend: WeeklyTrend
        get() = when {
            delta > 0 -> WeeklyTrend.UP
            delta < 0 -> WeeklyTrend.DOWN
            else -> WeeklyTrend.SAME
        }

    fun shortHeadline(): String {
        return when (trend) {
            WeeklyTrend.UP -> "Surgeries Up (+$delta vs last week)"
            WeeklyTrend.DOWN -> "Surgeries Down ($delta vs last week)"
            WeeklyTrend.SAME -> "Same as Last Week ($thisWeekCount surgeries)"
        }
    }

    fun notificationBody(): String {
        val trendText = when (trend) {
            WeeklyTrend.UP -> "increased by $delta"
            WeeklyTrend.DOWN -> "decreased by ${-delta}"
            WeeklyTrend.SAME -> "remained unchanged"
        }
        return "This week: $thisWeekCount surgery(s) (last week: $lastWeekCount) — $trendText. Net balance: ${formatPkr(thisWeekNetBalance)}."
    }

    companion object {
        private const val SEVEN_DAYS_MS = 7L * 86_400_000L

        fun compute(
            records: List<OperationAccountRecord>,
            nowMillis: Long = System.currentTimeMillis(),
        ): WeeklySurgeryComparison {
            val thisWeekStart = nowMillis - SEVEN_DAYS_MS
            val lastWeekStart = nowMillis - (2L * SEVEN_DAYS_MS)

            val thisWeek = records.filter { it.dateMillis in thisWeekStart..nowMillis }
            val lastWeek = records.filter { it.dateMillis in lastWeekStart until thisWeekStart }

            return WeeklySurgeryComparison(
                thisWeekCount = thisWeek.size,
                lastWeekCount = lastWeek.size,
                thisWeekNetBalance = thisWeek.sumOf { it.netProfit },
                lastWeekNetBalance = lastWeek.sumOf { it.netProfit },
            )
        }
    }
}

enum class PeriodFilter(val label: String) {
    THIS_MONTH("This Month"),
    LAST_MONTH("Last Month"),
    THIS_WEEK("Last 7 Days"),
    CUSTOM("Custom Date/Time"),
    ALL_TIME("All Time"),
}

object PeriodRangeHelper {
    fun monthBounds(monthOffset: Int, nowMillis: Long = System.currentTimeMillis()): Pair<Long, Long> {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            add(Calendar.MONTH, monthOffset)
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val start = cal.timeInMillis
        cal.add(Calendar.MONTH, 1)
        val end = cal.timeInMillis - 1L
        return start to end
    }

    fun currentWeekKey(nowMillis: Long = System.currentTimeMillis()): String {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        return "${cal.get(Calendar.YEAR)}-W${cal.get(Calendar.WEEK_OF_YEAR)}"
    }
}

fun formatPkr(amount: Long): String {
    val nf = NumberFormat.getNumberInstance(Locale.US)
    return if (amount < 0L) "-Rs ${nf.format(-amount)}" else "Rs ${nf.format(amount)}"
}
