package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.OperationAccountDraft
import com.example.data.model.OperationAccountRecord
import com.example.data.model.PatientRecord
import com.example.data.model.PatientSourceType
import com.example.data.model.formatPkr
import com.example.ui.theme.LocalAppStrings
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun OperationAccountDialog(
    existing: OperationAccountRecord?,
    availablePatients: List<PatientRecord>,
    onSave: (OperationAccountDraft) -> String?,
    onDismiss: () -> Unit,
) {
    val strings = LocalAppStrings.current
    var patientMrn by remember(existing) { mutableStateOf(existing?.patientMrn.orEmpty()) }
    var patientName by remember(existing) { mutableStateOf(existing?.patientName.orEmpty()) }
    var procedureName by remember(existing) { mutableStateOf(existing?.procedureName.orEmpty()) }
    var patientSource by remember(existing) {
        mutableStateOf(existing?.patientSource ?: PatientSourceType.DIRECT)
    }
    var totalChargeInput by remember(existing) {
        mutableStateOf(existing?.totalOperationCharge?.takeIf { it > 0L }?.toString().orEmpty())
    }
    var discountInput by remember(existing) {
        mutableStateOf(existing?.discountAmount?.takeIf { it > 0L }?.toString().orEmpty())
    }
    var medicineInput by remember(existing) {
        mutableStateOf(existing?.medicineCost?.takeIf { it > 0L }?.toString().orEmpty())
    }
    var anesthesiaInput by remember(existing) {
        mutableStateOf(existing?.anesthesiaFee?.takeIf { it > 0L }?.toString().orEmpty())
    }
    var maintenanceInput by remember(existing) {
        mutableStateOf(existing?.machineMaintenanceReserve?.takeIf { it > 0L }?.toString().orEmpty())
    }
    var attendantInput by remember(existing) {
        mutableStateOf(existing?.attendantFee?.takeIf { it > 0L }?.toString().orEmpty())
    }
    var assistantInput by remember(existing) {
        mutableStateOf(existing?.assistantFee?.takeIf { it > 0L }?.toString().orEmpty())
    }
    var otStaffInput by remember(existing) {
        mutableStateOf(existing?.otStaffFee?.takeIf { it > 0L }?.toString().orEmpty())
    }
    val context = LocalContext.current
    val dateTimeFmt = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH) }
    var selectedDateMillis by remember(existing) {
        mutableLongStateOf(existing?.dateMillis ?: System.currentTimeMillis())
    }
    var notes by remember(existing) { mutableStateOf(existing?.notes.orEmpty()) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val draftPreview = OperationAccountDraft(
        patientMrn = patientMrn,
        patientName = patientName,
        procedureName = procedureName,
        dateMillis = selectedDateMillis,
        totalOperationCharge = totalChargeInput.toLongOrNull() ?: 0L,
        discountAmount = discountInput.toLongOrNull() ?: 0L,
        medicineCost = medicineInput.toLongOrNull() ?: 0L,
        anesthesiaFee = anesthesiaInput.toLongOrNull() ?: 0L,
        machineMaintenanceReserve = maintenanceInput.toLongOrNull() ?: 0L,
        attendantFee = attendantInput.toLongOrNull() ?: 0L,
        assistantFee = assistantInput.toLongOrNull() ?: 0L,
        otStaffFee = otStaffInput.toLongOrNull() ?: 0L,
        patientSource = patientSource,
        notes = notes,
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .padding(16.dp)
                .testTag("operation_account_dialog"),
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (existing == null) strings.newBillTitle else strings.editBillTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = strings.billDialogSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (existing == null && availablePatients.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Quick fill from patient records",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            availablePatients.take(8).forEach { p ->
                                AssistChip(
                                    onClick = {
                                        patientMrn = p.mrn
                                        patientName = p.nameEn
                                        if (procedureName.isBlank()) {
                                            procedureName = p.diagnosisEn
                                        }
                                        errorText = null
                                    },
                                    label = { Text("${p.nameEn} (${p.mrn})") },
                                )
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = patientName,
                        onValueChange = { patientName = it; errorText = null },
                        label = { Text("Patient Name *") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1.4f)
                            .testTag("op_patient_name_input"),
                    )
                    OutlinedTextField(
                        value = patientMrn,
                        onValueChange = { patientMrn = it; errorText = null },
                        label = { Text("MRN") },
                        singleLine = true,
                        modifier = Modifier.weight(0.9f),
                    )
                }

                OutlinedTextField(
                    value = procedureName,
                    onValueChange = { procedureName = it; errorText = null },
                    label = { Text("Operation / Procedure *") },
                    placeholder = { Text("e.g. Laparoscopic Appendectomy") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("op_procedure_input"),
                )

                OutlinedButton(
                    onClick = {
                        showDateTimePicker(context, selectedDateMillis) { picked ->
                            selectedDateMillis = picked
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("op_datetime_button"),
                ) {
                    Icon(Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Operation Date & Time: ${dateTimeFmt.format(Date(selectedDateMillis))}")
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = strings.patientSourcePrompt,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .testTag("op_source_row"),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PatientSourceType.entries.forEach { src ->
                            val icon = when (src) {
                                PatientSourceType.PACKAGE -> Icons.Outlined.Inventory2
                                PatientSourceType.DIRECT -> Icons.Outlined.Person
                                PatientSourceType.AD_REFERRAL -> Icons.Outlined.Campaign
                            }
                            FilterChip(
                                selected = patientSource == src,
                                onClick = { patientSource = src; errorText = null },
                                leadingIcon = {
                                    Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text(strings.sourceLabel(src)) },
                                modifier = Modifier.testTag("op_source_${src.key.lowercase()}"),
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Text(
                    text = strings.chargesAndDiscountSection,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AmountInputField(
                        value = totalChargeInput,
                        onValueChange = { totalChargeInput = it; errorText = null },
                        label = "Total Operation *",
                        modifier = Modifier
                            .weight(1f)
                            .testTag("op_total_charge_input"),
                    )
                    AmountInputField(
                        value = discountInput,
                        onValueChange = { discountInput = it; errorText = null },
                        label = strings.discountsLabel,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("op_discount_input"),
                    )
                }

                Text(
                    text = strings.otExpensesSection,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AmountInputField(
                        value = medicineInput,
                        onValueChange = { medicineInput = it; errorText = null },
                        label = strings.medicineLabel,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("op_medicine_input"),
                    )
                    AmountInputField(
                        value = anesthesiaInput,
                        onValueChange = { anesthesiaInput = it; errorText = null },
                        label = strings.anesthesiaLabel,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("op_anesthesia_input"),
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AmountInputField(
                        value = maintenanceInput,
                        onValueChange = { maintenanceInput = it; errorText = null },
                        label = strings.maintenanceLabel,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("op_maintenance_input"),
                    )
                    AmountInputField(
                        value = attendantInput,
                        onValueChange = { attendantInput = it; errorText = null },
                        label = strings.attendantLabel,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("op_attendant_input"),
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AmountInputField(
                        value = assistantInput,
                        onValueChange = { assistantInput = it; errorText = null },
                        label = strings.assistantPaymentField,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("op_assistant_input"),
                    )
                    AmountInputField(
                        value = otStaffInput,
                        onValueChange = { otStaffInput = it; errorText = null },
                        label = strings.otStaffPaymentField,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("op_ot_staff_input"),
                    )
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes / Campaign (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                // Live Auto-Calculation Summary
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        SummaryCalcRow("Net Billable (After Discount)", formatPkr(draftPreview.netBillable))
                        SummaryCalcRow("Total OT Expenses", formatPkr(draftPreview.totalExpenses))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Net Balance / Surgeon Share",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Text(
                                text = formatPkr(draftPreview.netProfit),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (draftPreview.netProfit >= 0L) MaterialTheme.colorScheme.secondary
                                else MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }

                if (errorText != null) {
                    Text(
                        text = errorText.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(strings.cancel)
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Button(
                        onClick = {
                            val err = onSave(draftPreview)
                            if (err != null) {
                                errorText = err
                            } else {
                                onDismiss()
                            }
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("save_operation_bill_button"),
                    ) {
                        Text(if (existing == null) strings.saveBillBtn else strings.updateBillBtn)
                    }
                }
            }
        }
    }
}

@Composable
private fun AmountInputField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { raw -> onValueChange(raw.filter { it.isDigit() }.take(9)) },
        label = { Text(label) },
        prefix = { Text("Rs ", style = MaterialTheme.typography.bodySmall) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier,
    )
}

@Composable
private fun SummaryCalcRow(label: String, amount: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = amount,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
