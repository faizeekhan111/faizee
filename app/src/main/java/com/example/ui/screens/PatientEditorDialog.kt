package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.ClinicalNotesCodec
import com.example.data.model.PatientDraft
import com.example.data.model.PatientRecord
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.UrduBodyStyle

@Composable
fun PatientEditorDialog(
    existingRecord: PatientRecord?,
    suggestedMrn: String? = null,
    isSaving: Boolean,
    onSave: (PatientDraft) -> Unit,
    onDismiss: () -> Unit,
) {
    val parsedExistingNotes = remember(existingRecord) {
        ClinicalNotesCodec.decode(existingRecord?.notes.orEmpty())
    }

    var mrn by remember(existingRecord, suggestedMrn) {
        mutableStateOf(
            existingRecord?.mrn ?: suggestedMrn?.takeIf { it.isNotBlank() } ?: "ALS-0001"
        )
    }
    var nameEn by remember(existingRecord) { mutableStateOf(existingRecord?.nameEn.orEmpty()) }
    var nameUr by remember(existingRecord) { mutableStateOf(existingRecord?.nameUr.orEmpty()) }
    var ageInput by remember(existingRecord) {
        mutableStateOf(existingRecord?.ageYears?.toString().orEmpty())
    }
    var gender by remember(existingRecord) { mutableStateOf(existingRecord?.gender ?: "Male") }
    var phone by remember(existingRecord) { mutableStateOf(existingRecord?.phone.orEmpty()) }
    var diagnosisEn by remember(existingRecord) { mutableStateOf(existingRecord?.diagnosisEn.orEmpty()) }
    var diagnosisUr by remember(existingRecord) { mutableStateOf(existingRecord?.diagnosisUr.orEmpty()) }
    var prescriptionEn by remember(existingRecord) { mutableStateOf(existingRecord?.prescriptionEn.orEmpty()) }
    var prescriptionUr by remember(existingRecord) { mutableStateOf(existingRecord?.prescriptionUr.orEmpty()) }
    var clinicalFeatures by remember(existingRecord) { mutableStateOf(parsedExistingNotes.clinicalFeatures) }
    var includeAdvice by remember(existingRecord) { mutableStateOf(parsedExistingNotes.includeAdvice) }
    var adviceReferrals by remember(existingRecord) {
        mutableStateOf(ClinicalNotesCodec.adviceOrDefault(parsedExistingNotes.adviceReferrals))
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .padding(16.dp)
                .testTag("patient_editor_dialog"),
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = if (existingRecord == null) "New Patient Slip" else "Edit Patient Slip",
                    style = MaterialTheme.typography.headlineSmall,
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = mrn,
                        onValueChange = { mrn = it; validationError = null },
                        label = { Text("MRN / Slip # *") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("patient_mrn_input"),
                    )
                    OutlinedTextField(
                        value = ageInput,
                        onValueChange = { ageInput = it.filter { ch -> ch.isDigit() }; validationError = null },
                        label = { Text("Age") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(0.7f)
                            .testTag("patient_age_input"),
                    )
                }

                OutlinedTextField(
                    value = nameEn,
                    onValueChange = { nameEn = it; validationError = null },
                    label = { Text("Patient Name (English) *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("patient_name_en_input"),
                )

                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    OutlinedTextField(
                        value = nameUr,
                        onValueChange = { nameUr = it; validationError = null },
                        label = { Text("مریض کا نام (اردو)") },
                        textStyle = UrduBodyStyle,
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("patient_name_ur_input"),
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PatientRecord.VALID_GENDERS.forEach { option ->
                        FilterChip(
                            selected = gender == option,
                            onClick = { gender = option },
                            label = { Text(option) },
                        )
                    }
                }

                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it; validationError = null },
                    label = { Text("Phone / Address (e.g. 0349-9533071 • Tank)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = diagnosisEn,
                    onValueChange = { diagnosisEn = it; validationError = null },
                    label = { Text("Diagnosis (English)") },
                    minLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("patient_diagnosis_en_input"),
                )

                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    OutlinedTextField(
                        value = diagnosisUr,
                        onValueChange = { diagnosisUr = it; validationError = null },
                        label = { Text("تشخیص (اردو)") },
                        textStyle = UrduBodyStyle,
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                HorizontalDivider()

                OutlinedTextField(
                    value = clinicalFeatures,
                    onValueChange = { clinicalFeatures = it; validationError = null },
                    label = { Text("Clinical Features / Operative Findings") },
                    placeholder = { Text("e.g. Operative findings: phlegmonous appendix, small bowel normal") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(
                    text = "Rx Medicines & Urdu Dosage (1 line per medicine aligns side-by-side on the patient slip)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                OutlinedTextField(
                    value = prescriptionEn,
                    onValueChange = { prescriptionEn = it; validationError = null },
                    label = { Text("Medicines (English — 1 per line)") },
                    placeholder = { Text("tab hixib 60mg\ncap Reflux 40 mg") },
                    minLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("patient_rx_en_input"),
                )

                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    OutlinedTextField(
                        value = prescriptionUr,
                        onValueChange = { prescriptionUr = it; validationError = null },
                        label = { Text("خوراک کی ہدایات (اردو — ہر دوا کی ایک لائن)") },
                        textStyle = UrduBodyStyle,
                        minLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("patient_rx_ur_input"),
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ClinicalNotesCodec.QUICK_URDU_DOSAGES.forEach { dosage ->
                        AssistChip(
                            onClick = {
                                prescriptionUr = if (prescriptionUr.isBlank()) dosage
                                else "${prescriptionUr.trimEnd()}\n$dosage"
                                validationError = null
                            },
                            label = {
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                    Text(dosage, style = MaterialTheme.typography.labelSmall)
                                }
                            },
                        )
                    }
                }

                HorizontalDivider()

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (includeAdvice) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (includeAdvice) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        },
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val strings = LocalAppStrings.current
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = strings.includeAdviceTitle,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = if (includeAdvice) strings.includeAdviceYes else strings.includeAdviceNo,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = includeAdvice,
                            onCheckedChange = { checked ->
                                includeAdvice = checked
                                if (checked && adviceReferrals.isBlank()) {
                                    adviceReferrals = ClinicalNotesCodec.DEFAULT_ADVICE_REFERRALS_UR
                                }
                                validationError = null
                            },
                            modifier = Modifier.testTag("include_advice_switch"),
                        )
                    }
                }

                AnimatedVisibility(visible = includeAdvice) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AssistChip(
                                onClick = {
                                    adviceReferrals = ClinicalNotesCodec.DEFAULT_ADVICE_REFERRALS_UR
                                    validationError = null
                                },
                                label = { Text("Reset Default Post-Op (اردو)") },
                            )
                            AssistChip(
                                onClick = {
                                    adviceReferrals = ClinicalNotesCodec.GENERAL_SURGERY_ADVICE_UR
                                    validationError = null
                                },
                                label = { Text("General Surgery Advice (اردو)") },
                            )
                        }

                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            OutlinedTextField(
                                value = adviceReferrals,
                                onValueChange = { adviceReferrals = it; validationError = null },
                                label = { Text("Advice / Referrals (مریض کے لیے ہدایات)") },
                                textStyle = UrduBodyStyle,
                                minLines = 3,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("patient_advice_input"),
                            )
                        }
                    }
                }

                if (validationError != null) {
                    Text(
                        text = validationError.orEmpty(),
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
                        enabled = !isSaving,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Cancel")
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Button(
                        onClick = {
                            val age = ageInput.toIntOrNull() ?: 0
                            val finalAdvice = if (includeAdvice) {
                                ClinicalNotesCodec.adviceOrDefault(adviceReferrals)
                            } else {
                                ""
                            }
                            val combinedNotes = ClinicalNotesCodec.encode(
                                clinicalFeatures = clinicalFeatures,
                                adviceReferrals = finalAdvice,
                                includeAdvice = includeAdvice,
                            )
                            val draft = PatientDraft(
                                mrn = mrn,
                                nameEn = nameEn,
                                nameUr = nameUr,
                                ageYears = age,
                                gender = gender,
                                phone = phone,
                                diagnosisEn = diagnosisEn,
                                diagnosisUr = diagnosisUr,
                                prescriptionEn = prescriptionEn,
                                prescriptionUr = prescriptionUr,
                                notes = combinedNotes,
                            )
                            val err = draft.validate()
                            if (err != null) {
                                validationError = err
                            } else {
                                onSave(draft)
                            }
                        },
                        enabled = !isSaving,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("save_patient_button"),
                    ) {
                        Text(if (isSaving) "Saving…" else "Save Record")
                    }
                }
            }
        }
    }
}
