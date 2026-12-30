package com.example.ui.screens

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.TrendingDown
import androidx.compose.material.icons.automirrored.outlined.TrendingFlat
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.OperationAccountRecord
import com.example.data.model.OperationAccountSummary
import com.example.data.model.PatientSourceType
import com.example.data.model.PeriodFilter
import com.example.data.model.WeeklySurgeryComparison
import com.example.data.model.WeeklyTrend
import com.example.data.model.formatPkr
import com.example.notifications.WeeklySurgeryNotifier
import com.example.ui.AccountsFilter
import com.example.ui.theme.AppStrings
import com.example.ui.theme.ClinicNavyDark
import com.example.ui.theme.ClinicNavyLight
import com.example.ui.theme.ClinicNavyPrimary
import com.example.ui.theme.ExpenseAnesthesiaColor
import com.example.ui.theme.ExpenseAssistantColor
import com.example.ui.theme.ExpenseAttendantColor
import com.example.ui.theme.ExpenseMaintenanceColor
import com.example.ui.theme.ExpenseMedicineColor
import com.example.ui.theme.ExpenseOtStaffColor
import com.example.ui.theme.LocalAppStrings
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun OperationAccountsContent(
    records: List<OperationAccountRecord>,
    summary: OperationAccountSummary,
    weeklyComparison: WeeklySurgeryComparison,
    weeklyAlertsEnabled: Boolean,
    periodFilter: PeriodFilter,
    customStartMillis: Long,
    customEndMillis: Long,
    searchQuery: String,
    activeFilter: AccountsFilter,
    onPeriodFilterChange: (PeriodFilter) -> Unit,
    onCustomStartChange: (Long) -> Unit,
    onCustomEndChange: (Long) -> Unit,
    onToggleWeeklyAlerts: (Boolean) -> Unit,
    onNotifyFeedback: (String) -> Unit,
    onSearchChange: (String) -> Unit,
    onFilterChange: (AccountsFilter) -> Unit,
    onAddClick: () -> Unit,
    onEditClick: (OperationAccountRecord) -> Unit,
    onDeleteClick: (OperationAccountRecord) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val dateTimeFormat = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH) }
    val shortDateTimeFormat = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.ENGLISH) }

    val sendNotificationAction = {
        val posted = WeeklySurgeryNotifier.showWeeklySummaryNotification(context, weeklyComparison)
        if (posted) {
            onNotifyFeedback("Weekly surgery notification sent.")
        } else {
            onNotifyFeedback("Allow notifications permission to receive weekly reports.")
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            onToggleWeeklyAlerts(true)
            WeeklySurgeryNotifier.scheduleWeeklyAlarm(context)
            sendNotificationAction()
        } else {
            onToggleWeeklyAlerts(false)
            onNotifyFeedback("Notification permission denied.")
        }
    }

    LazyColumn(
        modifier = modifier
            .widthIn(max = 760.dp)
            .fillMaxWidth()
            .testTag("accounts_lazy_list"),
        contentPadding = PaddingValues(top = 8.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "doctor_only_banner") {
            DoctorOnlyNoticeStrip(strings.doctorOnlyBanner)
        }

        item(key = "weekly_insight") {
            WeeklyInsightCard(
                comparison = weeklyComparison,
                alertsEnabled = weeklyAlertsEnabled,
                strings = strings,
                onToggleAlerts = { enable ->
                    if (enable) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !WeeklySurgeryNotifier.hasNotificationPermission(context)
                        ) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            onToggleWeeklyAlerts(true)
                            WeeklySurgeryNotifier.scheduleWeeklyAlarm(context)
                            onNotifyFeedback("Weekly surgery alerts enabled.")
                        }
                    } else {
                        onToggleWeeklyAlerts(false)
                        WeeklySurgeryNotifier.cancelWeeklyAlarm(context)
                        onNotifyFeedback("Weekly surgery alerts paused.")
                    }
                },
                onSendNow = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        !WeeklySurgeryNotifier.hasNotificationPermission(context)
                    ) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        sendNotificationAction()
                    }
                },
            )
        }

        item(key = "period_selector") {
            PeriodFilterCard(
                selectedPeriod = periodFilter,
                customStartMillis = customStartMillis,
                customEndMillis = customEndMillis,
                formatter = shortDateTimeFormat,
                strings = strings,
                onSelectPeriod = onPeriodFilterChange,
                onPickStart = {
                    showDateTimePicker(context, customStartMillis, onCustomStartChange)
                },
                onPickEnd = {
                    showDateTimePicker(context, customEndMillis, onCustomEndChange)
                },
            )
        }

        item(key = "hero_summary") {
            FinancialHeroSummaryCard(
                summary = summary,
                periodLabel = localizedPeriodLabel(periodFilter, strings),
                strings = strings,
            )
        }

        item(key = "expense_allocation") {
            ExpenseBreakdownCard(summary = summary, strings = strings)
        }

        item(key = "search_filters") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = { Text(strings.searchAccountsHint) },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(Icons.Outlined.Clear, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("accounts_search_input"),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AccountsFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = activeFilter == filter,
                            onClick = { onFilterChange(filter) },
                            label = { Text(localizedAccountsFilterLabel(filter, strings)) },
                        )
                    }
                }
            }
        }

        if (records.isEmpty()) {
            item(key = "empty_accounts") {
                EmptyAccountsCard(
                    hasFilter = searchQuery.isNotBlank() || activeFilter != AccountsFilter.ALL || periodFilter != PeriodFilter.ALL_TIME,
                    onAddClick = onAddClick,
                )
            }
        } else {
            items(records, key = { it.id }) { rec ->
                OperationLedgerCard(
                    record = rec,
                    dateLabel = dateTimeFormat.format(Date(rec.dateMillis)),
                    onEdit = { onEditClick(rec) },
                    onDelete = { onDeleteClick(rec) },
                )
            }
        }
    }
}

private fun localizedPeriodLabel(period: PeriodFilter, strings: AppStrings): String = when (period) {
    PeriodFilter.THIS_MONTH -> strings.periodThisMonth
    PeriodFilter.LAST_MONTH -> strings.periodLastMonth
    PeriodFilter.THIS_WEEK -> strings.periodLast7Days
    PeriodFilter.CUSTOM -> strings.periodCustom
    PeriodFilter.ALL_TIME -> strings.periodAllTime
}

private fun localizedAccountsFilterLabel(filter: AccountsFilter, strings: AppStrings): String = when (filter) {
    AccountsFilter.ALL -> strings.filterAllCases
    AccountsFilter.PACKAGE -> strings.sourcePackage
    AccountsFilter.DIRECT -> strings.sourceDirect
    AccountsFilter.AD_REFERRAL -> strings.sourceAdReferral
    AccountsFilter.DISCOUNTED -> strings.filterDiscounted
    AccountsFilter.HIGH_VALUE -> strings.filterHighValue
}

@Composable
private fun DoctorOnlyNoticeStrip(text: String) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("doctor_only_notice"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun WeeklyInsightCard(
    comparison: WeeklySurgeryComparison,
    alertsEnabled: Boolean,
    strings: AppStrings,
    onToggleAlerts: (Boolean) -> Unit,
    onSendNow: () -> Unit,
) {
    val (trendIcon, trendBg, trendTint) = when (comparison.trend) {
        WeeklyTrend.UP -> Triple(
            Icons.AutoMirrored.Outlined.TrendingUp,
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.secondary,
        )
        WeeklyTrend.DOWN -> Triple(
            Icons.AutoMirrored.Outlined.TrendingDown,
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.error,
        )
        WeeklyTrend.SAME -> Triple(
            Icons.AutoMirrored.Outlined.TrendingFlat,
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.primary,
        )
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("weekly_insight_card"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = trendBg,
                    modifier = Modifier.size(44.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = trendIcon,
                            contentDescription = null,
                            tint = trendTint,
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = comparison.shortHeadline(),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "${strings.thisWeekLabel}: ${comparison.thisWeekCount}  •  ${strings.lastWeekLabel}: ${comparison.lastWeekCount}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.NotificationsActive,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = strings.weeklyAlertsLabel,
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Switch(
                        checked = alertsEnabled,
                        onCheckedChange = onToggleAlerts,
                        modifier = Modifier.testTag("weekly_alert_switch"),
                    )
                }
                TextButton(
                    onClick = onSendNow,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("send_weekly_report_button"),
                ) {
                    Text(strings.notifyNowBtn)
                }
            }
        }
    }
}

@Composable
private fun PeriodFilterCard(
    selectedPeriod: PeriodFilter,
    customStartMillis: Long,
    customEndMillis: Long,
    formatter: SimpleDateFormat,
    strings: AppStrings,
    onSelectPeriod: (PeriodFilter) -> Unit,
    onPickStart: () -> Unit,
    onPickEnd: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PeriodFilter.entries.forEach { period ->
                FilterChip(
                    selected = selectedPeriod == period,
                    onClick = { onSelectPeriod(period) },
                    label = { Text(localizedPeriodLabel(period, strings)) },
                    modifier = Modifier.testTag("period_chip_${period.name.lowercase()}"),
                )
            }
        }

        AnimatedVisibility(visible = selectedPeriod == PeriodFilter.CUSTOM) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onPickStart,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("pick_start_datetime_button"),
                ) {
                    Icon(Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Column(horizontalAlignment = Alignment.Start) {
                        Text(strings.fromLabel, style = MaterialTheme.typography.labelSmall)
                        Text(
                            text = formatter.format(Date(customStartMillis)),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                OutlinedButton(
                    onClick = onPickEnd,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("pick_end_datetime_button"),
                ) {
                    Icon(Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Column(horizontalAlignment = Alignment.Start) {
                        Text(strings.toLabel, style = MaterialTheme.typography.labelSmall)
                        Text(
                            text = formatter.format(Date(customEndMillis)),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FinancialHeroSummaryCard(
    summary: OperationAccountSummary,
    periodLabel: String,
    strings: AppStrings,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = ClinicNavyPrimary,
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("accounts_summary_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(ClinicNavyDark, ClinicNavyPrimary, ClinicNavyLight),
                    )
                )
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "${strings.netSurgeonBalanceHeader} • ${periodLabel.uppercase(Locale.ENGLISH)}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            letterSpacing = 0.8.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = Color.White.copy(alpha = 0.72f),
                    )
                    Text(
                        text = formatPkr(summary.netSurgeonBalance),
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = Color.White,
                    )
                }

                Surface(
                    color = Color.White.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(999.dp),
                ) {
                    Text(
                        text = "${summary.caseCount} ${strings.surgeriesCountSuffix}",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    )
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.14f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                HeroMetricCell(
                    label = strings.totalOpsLabel,
                    value = formatPkr(summary.grossCharges),
                    valueColor = Color.White,
                    modifier = Modifier.weight(1f),
                )
                HeroMetricCell(
                    label = strings.discountsLabel,
                    value = formatPkr(summary.totalDiscounts),
                    valueColor = Color(0xFFFCD34D),
                    modifier = Modifier.weight(1f),
                )
                HeroMetricCell(
                    label = strings.expensesLabel,
                    value = formatPkr(summary.totalExpenses),
                    valueColor = Color(0xFFFCA5A5),
                    modifier = Modifier.weight(1f),
                )
            }

            // Patient Sources Summary Strip (Package / Direct / Ad)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HeroSourcePill(
                    label = strings.sourcePackage,
                    count = summary.packageCount,
                    modifier = Modifier.weight(1f),
                )
                HeroSourcePill(
                    label = strings.sourceDirect,
                    count = summary.directCount,
                    modifier = Modifier.weight(1f),
                )
                HeroSourcePill(
                    label = strings.sourceAdReferral,
                    count = summary.adReferralCount,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun HeroSourcePill(
    label: String,
    count: Int,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = Color.White.copy(alpha = 0.12f),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
            )
        }
    }
}

@Composable
private fun HeroMetricCell(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.65f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ExpenseBreakdownCard(
    summary: OperationAccountSummary,
    strings: AppStrings,
) {
    val total = summary.totalExpenses.coerceAtLeast(1L).toFloat()
    val medWeight = (summary.totalMedicine / total).coerceAtLeast(0f)
    val anesWeight = (summary.totalAnesthesia / total).coerceAtLeast(0f)
    val maintWeight = (summary.totalMaintenance / total).coerceAtLeast(0f)
    val attWeight = (summary.totalAttendant / total).coerceAtLeast(0f)
    val asstWeight = (summary.totalAssistant / total).coerceAtLeast(0f)
    val otStaffWeight = (summary.totalOtStaff / total).coerceAtLeast(0f)

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = strings.expenseAllocationTitle,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = formatPkr(summary.totalExpenses),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                if (summary.totalExpenses > 0L) {
                    if (medWeight > 0f) Box(Modifier.weight(medWeight).height(10.dp).background(ExpenseMedicineColor))
                    if (anesWeight > 0f) Box(Modifier.weight(anesWeight).height(10.dp).background(ExpenseAnesthesiaColor))
                    if (maintWeight > 0f) Box(Modifier.weight(maintWeight).height(10.dp).background(ExpenseMaintenanceColor))
                    if (attWeight > 0f) Box(Modifier.weight(attWeight).height(10.dp).background(ExpenseAttendantColor))
                    if (asstWeight > 0f) Box(Modifier.weight(asstWeight).height(10.dp).background(ExpenseAssistantColor))
                    if (otStaffWeight > 0f) Box(Modifier.weight(otStaffWeight).height(10.dp).background(ExpenseOtStaffColor))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ExpenseLegendPill(strings.medicineLabel, formatPkr(summary.totalMedicine), ExpenseMedicineColor, Modifier.weight(1f))
                ExpenseLegendPill(strings.anesthesiaLabel, formatPkr(summary.totalAnesthesia), ExpenseAnesthesiaColor, Modifier.weight(1f))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ExpenseLegendPill(strings.maintenanceLabel, formatPkr(summary.totalMaintenance), ExpenseMaintenanceColor, Modifier.weight(1f))
                ExpenseLegendPill(strings.attendantLabel, formatPkr(summary.totalAttendant), ExpenseAttendantColor, Modifier.weight(1f))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ExpenseLegendPill(strings.assistantLabel, formatPkr(summary.totalAssistant), ExpenseAssistantColor, Modifier.weight(1f))
                ExpenseLegendPill(strings.otStaffLabel, formatPkr(summary.totalOtStaff), ExpenseOtStaffColor, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ExpenseLegendPill(
    label: String,
    amount: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(color),
            )
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = amount,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun OperationLedgerCard(
    record: OperationAccountRecord,
    dateLabel: String,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val profitPositive = record.netProfit >= 0L
    val (srcIcon, srcBg, srcFg) = when (record.patientSource) {
        PatientSourceType.PACKAGE -> Triple(
            Icons.Outlined.Inventory2,
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
        )
        PatientSourceType.DIRECT -> Triple(
            Icons.Outlined.Person,
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
        )
        PatientSourceType.AD_REFERRAL -> Triple(
            Icons.Outlined.Campaign,
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
        )
    }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("operation_card_${record.id}"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(6.dp),
                        ) {
                            Text(
                                text = record.patientMrn,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                        Surface(
                            color = srcBg,
                            shape = RoundedCornerShape(999.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = srcIcon,
                                    contentDescription = null,
                                    tint = srcFg,
                                    modifier = Modifier.size(12.dp),
                                )
                                Text(
                                    text = strings.sourceLabel(record.patientSource),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = srcFg,
                                )
                            }
                        }
                    }
                    Text(
                        text = record.patientName,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "${record.procedureName}  •  $dateLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (profitPositive) MaterialTheme.colorScheme.secondaryContainer
                    else MaterialTheme.colorScheme.errorContainer,
                ) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = strings.netBalanceLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = if (profitPositive) MaterialTheme.colorScheme.onSecondaryContainer
                            else MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Text(
                            text = formatPkr(record.netProfit),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = if (profitPositive) MaterialTheme.colorScheme.secondary
                            else MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LedgerMiniItem(strings.totalOpsLabel, formatPkr(record.totalOperationCharge), Modifier.weight(1f))
                LedgerMiniItem(strings.discountsLabel, formatPkr(record.discountAmount), Modifier.weight(1f), highlightColor = MaterialTheme.colorScheme.tertiary)
                LedgerMiniItem(strings.medicineLabel, formatPkr(record.medicineCost), Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LedgerMiniItem(strings.anesthesiaLabel, formatPkr(record.anesthesiaFee), Modifier.weight(1f))
                LedgerMiniItem(strings.maintenanceLabel, formatPkr(record.machineMaintenanceReserve), Modifier.weight(1f))
                LedgerMiniItem(strings.attendantLabel, formatPkr(record.attendantFee), Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LedgerMiniItem(strings.assistantLabel, formatPkr(record.assistantFee), Modifier.weight(1f))
                LedgerMiniItem(strings.otStaffLabel, formatPkr(record.otStaffFee), Modifier.weight(1f))
                LedgerMiniItem(strings.expensesLabel, formatPkr(record.totalExpenses), Modifier.weight(1f), highlightColor = MaterialTheme.colorScheme.error)
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (record.notes.isNotBlank()) record.notes
                    else "Net Billable: ${formatPkr(record.netBillable)} • Exp: ${formatPkr(record.totalExpenses)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Row {
                    IconButton(onClick = onEdit) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "Edit bill for ${record.patientName}",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = "Delete bill for ${record.patientName}",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LedgerMiniItem(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    highlightColor: Color? = null,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = highlightColor ?: MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun EmptyAccountsCard(
    hasFilter: Boolean,
    onAddClick: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.size(56.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ReceiptLong,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Text(
                text = if (hasFilter) "No surgeries in this period" else "No operation bills recorded yet",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = if (hasFilter) "Try selecting another month, date range, or clearing filters."
                else "Track operation charges, discounts, medicine, anesthesia, maintenance reserve, and attendant fees.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!hasFilter) {
                Spacer(modifier = Modifier.height(4.dp))
                Button(onClick = onAddClick) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add First Bill")
                }
            }
        }
    }
}

fun showDateTimePicker(
    context: Context,
    initialMillis: Long,
    onSelected: (Long) -> Unit,
) {
    val cal = Calendar.getInstance().apply { timeInMillis = initialMillis }
    DatePickerDialog(
        context,
        { _, year, month, dayOfMonth ->
            TimePickerDialog(
                context,
                { _, hourOfDay, minute ->
                    val picked = Calendar.getInstance().apply {
                        set(year, month, dayOfMonth, hourOfDay, minute, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                    onSelected(picked.timeInMillis)
                },
                cal.get(Calendar.HOUR_OF_DAY),
                cal.get(Calendar.MINUTE),
                false,
            ).show()
        },
        cal.get(Calendar.YEAR),
        cal.get(Calendar.MONTH),
        cal.get(Calendar.DAY_OF_MONTH),
    ).show()
}
