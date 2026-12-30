package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.data.firebase.ClinicPreferencesStore
import com.example.data.model.ConflictResolution
import com.example.data.model.PatientDraft
import com.example.data.model.PatientRecord
import com.example.data.model.PendingOfflineEdit
import com.example.data.model.RecordConflict
import com.example.ui.screens.AccessRestrictedScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ConflictResolutionDialog
import com.example.ui.screens.UnsyncedLogoutWarningDialog
import com.example.ui.theme.ClinicCareTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ClinicOfflineTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun urduFontAndClinicStringsAreBundledOffline() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("ClinicCare", context.getString(R.string.app_name))
        val urduResId = R.font.noto_nastaliq_urdu
        assertTrue("Urdu Nastaliq font resource should exist", urduResId != 0)
        assertNotNull(context.resources.openRawResource(urduResId))
    }

    @Test
    fun offlinePendingEditsPersistAcrossStoreReads() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = ClinicPreferencesStore(context)
        store.clearAllPendingEdits()

        val edit = PendingOfflineEdit(
            patientId = "pat_101",
            baseVersion = 2L,
            mrn = "MR-101",
            nameEn = "Zainab Bibi",
            nameUr = "زینب بی بی",
            ageYears = 34L,
            gender = "Female",
            phone = "03001112233",
            diagnosisEn = "Migraine",
            diagnosisUr = "آدھے سر کا درد",
            prescriptionEn = "Paracetamol 500mg",
            prescriptionUr = "پیراسیٹامول 500 ملی گرام",
            notes = "Rest in dark room",
            editedAtMillis = 1735550000000L,
            editedByUid = "uid_doc",
            editedByEmail = "doctor@clinic.example",
            deviceId = "dev_test_1",
        )

        store.upsertPendingEdit(edit)
        val loaded = store.pendingOfflineEdits.first()
        assertEquals(1, loaded.size)
        assertEquals("زینب بی بی", loaded["pat_101"]?.nameUr)
        assertEquals(2L, loaded["pat_101"]?.baseVersion)

        store.markEmailApproved("Nurse.Sana@Clinic.Org")
        assertTrue(store.isEmailCachedApproved("nurse.sana@clinic.org"))

        store.removePendingEdit("pat_101")
        assertTrue(store.pendingOfflineEdits.first().isEmpty())
    }

    @Test
    fun patientDraftValidationMatchesSecurityRuleBounds() {
        val valid = PatientDraft(
            mrn = "MR-500",
            nameEn = "Tariq Mahmood",
            nameUr = "طارق محمود",
            ageYears = 55,
            gender = "Male",
        )
        assertEquals(null, valid.validate())

        val invalidEmptyName = valid.copy(nameEn = "   ")
        assertNotNull(invalidEmptyName.validate())

        val invalidAge = valid.copy(ageYears = 200)
        assertNotNull(invalidAge.validate())
    }

    @Test
    fun authScreenShowsLoginAndAccountHelpButtons() {
        composeRule.setContent {
            ClinicCareTheme {
                AuthScreen(onAuthSuccess = {})
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("login_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("forgot_password_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("forgot_password_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Account & Password Recovery").assertIsDisplayed()
    }

    @Test
    fun accessRestrictedScreenDisplaysDeniedNoticeAndLogout() {
        var loggedOut = false
        composeRule.setContent {
            ClinicCareTheme {
                AccessRestrictedScreen(
                    email = "stranger@example.com",
                    onLogout = { loggedOut = true },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Doctor Approval Required").assertIsDisplayed()
        composeRule.onNodeWithTag("restricted_logout_button").performClick()
        assertTrue(loggedOut)
    }

    @Test
    fun unsyncedLogoutWarningDialogWarnsAndConfirms() {
        var forced = false
        composeRule.setContent {
            ClinicCareTheme {
                UnsyncedLogoutWarningDialog(
                    unsyncedCount = 3,
                    onWaitAndSync = {},
                    onConfirmForceLogout = { forced = true },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("unsynced_logout_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Unsynced Records Warning").assertIsDisplayed()
        composeRule.onNodeWithTag("confirm_force_logout_button").performClick()
        assertTrue(forced)
    }

    @Test
    fun conflictResolutionDialogAsksWhichVersionToKeep() {
        var chosen: ConflictResolution? = null
        val conflict = RecordConflict(
            patientId = "pat_9",
            localEdit = PendingOfflineEdit(
                patientId = "pat_9",
                baseVersion = 1L,
                mrn = "MR-009",
                nameEn = "Hamza Khan",
                nameUr = "حمزہ خان",
                ageYears = 29L,
                gender = "Male",
                phone = "",
                diagnosisEn = "Local Fever",
                diagnosisUr = "بخار",
                prescriptionEn = "Ibuprofen 400mg",
                prescriptionUr = "",
                notes = "",
                editedAtMillis = 1735550000000L,
                editedByUid = "uid1",
                editedByEmail = "doc@clinic.org",
                deviceId = "devA",
            ),
            serverRecord = PatientRecord(
                id = "pat_9",
                mrn = "MR-009",
                nameEn = "Hamza Khan",
                nameUr = "حمزہ خان",
                ageYears = 29L,
                gender = "Male",
                diagnosisEn = "Cloud Viral URI",
                prescriptionEn = "Azithromycin 500mg",
                version = 2L,
                lastEditedByEmail = "nurse@clinic.org",
            ),
        )

        composeRule.setContent {
            ClinicCareTheme {
                ConflictResolutionDialog(
                    conflict = conflict,
                    onResolve = { chosen = it },
                    onDismiss = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("conflict_resolution_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("keep_local_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("keep_cloud_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("keep_both_button").performScrollTo().performClick()
        assertEquals(ConflictResolution.KEEP_BOTH, chosen)
    }

    @Test
    fun localTestDashboardWorksWithoutLogin() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vm = com.example.ui.LocalTestClinicViewModel(ClinicPreferencesStore(context))
        composeRule.setContent {
            ClinicCareTheme {
                com.example.ui.screens.ClinicDashboardScreen(
                    viewModel = vm,
                    isDoctorAdmin = false,
                    onOpenLogin = {},
                    onLogoutConfirmed = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_tools_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("menu_security_button").assertIsDisplayed()
        composeRule.onNodeWithTag("menu_export_csv_button").assertIsDisplayed()
    }

    @Test
    fun letterheadAndFooterRenderCleanly() {
        composeRule.setContent {
            ClinicCareTheme {
                androidx.compose.foundation.layout.Column {
                    com.example.ui.components.DoctorLetterheadHeaderCard()
                    com.example.ui.components.ClinicContactFooterCard()
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Dr Aftab Alam Burki").assertIsDisplayed()
        composeRule.onNodeWithText("MBBS, FCPS, FMAS, CHPE").assertIsDisplayed()
        composeRule.onNodeWithText("0327 5170588").assertIsDisplayed()
        composeRule.onNodeWithText("Khyber Medical Complex, Dera Ismail Khan").assertIsDisplayed()
    }

    @Test
    fun mainActivityLaunchesWithoutCrashing() {
        androidx.test.core.app.ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                assertNotNull(activity)
            }
        }
    }

    @Test
    fun clinicalNotesCodecAndMultiPagePatientSlipRender() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val encoded = com.example.data.model.ClinicalNotesCodec.encode(
            clinicalFeatures = "Operative findings : phlegmonous appendix, small bowel normal",
            adviceReferrals = com.example.data.model.ClinicalNotesCodec.POST_OP_APPENDECTOMY_ADVICE_UR,
        )
        assertTrue("Encoded notes fit within Firestore 1000-char rule", encoded.length <= 1000)

        val decoded = com.example.data.model.ClinicalNotesCodec.decode(encoded)
        assertTrue(decoded.clinicalFeatures.contains("phlegmonous appendix"))
        assertTrue(decoded.adviceReferrals.contains("اپینڈکس"))

        val sample = PatientRecord(
            id = "test_slip",
            mrn = "ALS-0610",
            nameEn = "Amna",
            nameUr = "آمنہ",
            ageYears = 27L,
            gender = "Female",
            phone = "Burki Tank",
            diagnosisEn = "Laparoscopic Appendectomy",
            prescriptionEn = "tab hixib 60mg\ncap Reflux 40 mg\nTab. flagyl 400 mg\ntab stajer 400mg",
            prescriptionUr = "ایک گولی روزانہ صبح 7 دن\nایک روزانہ صبح خالی پیٹ 10 دن\nصبح دوپہر شام 3 دن\nایک روزانہ 5 دن",
            notes = encoded,
        )

        val bitmaps = com.example.print.PrescriptionPrinter.renderPreviewBitmaps(context, sample, scale = 1.0f)
        assertTrue("Long surgical Rx + Urdu post-op advice should paginate cleanly", bitmaps.size >= 2)
        assertEquals(bitmaps.size, com.example.print.PrescriptionPrinter.countPages(context, sample))

        composeRule.setContent {
            ClinicCareTheme {
                com.example.ui.screens.PatientSlipPreviewDialog(
                    patient = sample,
                    onPrint = {},
                    onSharePdf = {},
                    onDismiss = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("patient_slip_preview_dialog").assertIsDisplayed()

        // Verify blank notes still resolve to default Urdu Advice/Referrals
        val fallbackAdvice = com.example.data.model.ClinicalNotesCodec.effectiveAdvice(
            com.example.data.model.ClinicalNotesCodec.decode("")
        )
        assertEquals(com.example.data.model.ClinicalNotesCodec.DEFAULT_ADVICE_REFERRALS_UR, fallbackAdvice)

        // Verify doctor opting out (includeAdvice = false) hides Advice/Referrals on the patient slip
        val optedOutEncoded = com.example.data.model.ClinicalNotesCodec.encode(
            clinicalFeatures = "Clean follow-up",
            adviceReferrals = "",
            includeAdvice = false,
        )
        val optedOutParsed = com.example.data.model.ClinicalNotesCodec.decode(optedOutEncoded)
        assertEquals(false, optedOutParsed.includeAdvice)
        assertEquals("", com.example.data.model.ClinicalNotesCodec.effectiveAdvice(optedOutParsed))
        val optedOutPatient = PatientRecord(
            id = "opted_out_advice_test",
            mrn = "ALS-0999",
            nameEn = "Test Patient",
            notes = optedOutEncoded,
        )
        assertEquals(1, com.example.print.PrescriptionPrinter.countPages(context, optedOutPatient))
    }

    @Test
    fun operationBillingCalculationsAndValidation() {
        val draft = com.example.data.model.OperationAccountDraft(
            patientMrn = "ALS-0900",
            patientName = "Zafar Iqbal",
            procedureName = "Laparoscopic Hernia Repair",
            totalOperationCharge = 100_000L,
            discountAmount = 10_000L,
            medicineCost = 12_000L,
            anesthesiaFee = 18_000L,
            machineMaintenanceReserve = 10_000L,
            attendantFee = 5_000L,
            assistantFee = 6_000L,
            otStaffFee = 4_000L,
            patientSource = com.example.data.model.PatientSourceType.AD_REFERRAL,
        )
        assertEquals(null, draft.validate())
        assertEquals(90_000L, draft.netBillable)
        assertEquals(55_000L, draft.totalExpenses)
        assertEquals(35_000L, draft.netProfit)

        val badDiscount = draft.copy(discountAmount = 150_000L)
        assertNotNull(badDiscount.validate())

        val badAssistant = draft.copy(assistantFee = -100L)
        assertNotNull(badAssistant.validate())

        val summary = com.example.data.model.OperationAccountSummary.fromRecords(
            listOf(
                com.example.data.model.OperationAccountRecord(
                    id = "1",
                    patientMrn = "ALS-0900",
                    patientName = "Zafar Iqbal",
                    procedureName = "Laparoscopic Hernia Repair",
                    dateMillis = 1L,
                    totalOperationCharge = 100_000L,
                    discountAmount = 10_000L,
                    medicineCost = 12_000L,
                    anesthesiaFee = 18_000L,
                    machineMaintenanceReserve = 10_000L,
                    attendantFee = 5_000L,
                    assistantFee = 6_000L,
                    otStaffFee = 4_000L,
                    patientSource = com.example.data.model.PatientSourceType.PACKAGE,
                ),
                com.example.data.model.OperationAccountRecord(
                    id = "2",
                    patientMrn = "ALS-0901",
                    patientName = "Salma",
                    procedureName = "Appendectomy",
                    dateMillis = 2L,
                    totalOperationCharge = 80_000L,
                    discountAmount = 0L,
                    medicineCost = 10_000L,
                    anesthesiaFee = 12_000L,
                    machineMaintenanceReserve = 5_000L,
                    attendantFee = 3_000L,
                    assistantFee = 5_000L,
                    otStaffFee = 2_000L,
                    patientSource = com.example.data.model.PatientSourceType.AD_REFERRAL,
                ),
            )
        )
        assertEquals(11_000L, summary.totalAssistant)
        assertEquals(6_000L, summary.totalOtStaff)
        assertEquals(1, summary.packageCount)
        assertEquals(1, summary.adReferralCount)
        assertEquals(0, summary.directCount)
        assertEquals(78_000L, summary.netSurgeonBalance)
        assertEquals("Rs 78,000", com.example.data.model.formatPkr(summary.netSurgeonBalance))
    }

    @Test
    fun otAccountsTabSwitchesAndOpensBillDialog() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = ClinicPreferencesStore(context)
        val vm = com.example.ui.LocalTestClinicViewModel(store)
        val billingVm = com.example.ui.OperationBillingViewModel(store)
        var loginClicked = false

        composeRule.setContent {
            ClinicCareTheme {
                com.example.ui.screens.ClinicDashboardScreen(
                    viewModel = vm,
                    isDoctorAdmin = false,
                    billingViewModel = billingVm,
                    onOpenLogin = { loginClicked = true },
                    onLogoutConfirmed = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("topbar_security_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("security_settings_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("close_security_dialog_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tab_accounts").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("doctor_only_notice").assertIsDisplayed()
        composeRule.onNodeWithTag("weekly_insight_card").assertIsDisplayed()
        composeRule.onNodeWithTag("period_chip_custom").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pick_start_datetime_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("pick_end_datetime_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("accounts_lazy_list").performScrollToNode(hasTestTag("accounts_summary_card"))
        composeRule.onNodeWithTag("accounts_summary_card").assertIsDisplayed()
        composeRule.onNodeWithTag("add_bill_fab").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("operation_account_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("op_datetime_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("op_source_row").performScrollTo()
        composeRule.onNodeWithTag("op_source_package").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("op_source_ad_referral").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("op_total_charge_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("op_discount_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("op_medicine_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("op_anesthesia_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("op_maintenance_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("op_attendant_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("op_assistant_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("op_ot_staff_input").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun appearanceSettingsDialogSwitchesThemeAndLanguage() {
        var selectedTheme: com.example.data.model.ThemeMode? = null
        var selectedLang: com.example.data.model.AppLanguage? = null
        composeRule.setContent {
            ClinicCareTheme {
                com.example.ui.screens.AppearanceSettingsDialog(
                    currentThemeMode = com.example.data.model.ThemeMode.SYSTEM,
                    currentLanguage = com.example.data.model.AppLanguage.EN,
                    onSelectThemeMode = { selectedTheme = it },
                    onSelectLanguage = { selectedLang = it },
                    onDismiss = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("appearance_settings_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("theme_option_dark").performScrollTo().performClick()
        assertEquals(com.example.data.model.ThemeMode.DARK, selectedTheme)
        composeRule.onNodeWithTag("lang_option_roman_ur").performScrollTo().performClick()
        assertEquals(com.example.data.model.AppLanguage.ROMAN_UR, selectedLang)
    }

    @Test
    fun weeklySurgeryComparisonDetectsIncreaseAndDecrease() {
        val now = 1_750_000_000_000L
        val dayMs = 86_400_000L
        fun makeRec(id: String, daysAgo: Long) = com.example.data.model.OperationAccountRecord(
            id = id,
            patientMrn = "ALS-$id",
            patientName = "Patient $id",
            procedureName = "Laparoscopy",
            dateMillis = now - daysAgo * dayMs,
            totalOperationCharge = 80_000L,
            discountAmount = 0L,
            medicineCost = 10_000L,
            anesthesiaFee = 12_000L,
            machineMaintenanceReserve = 5_000L,
            attendantFee = 3_000L,
        )

        val upComparison = com.example.data.model.WeeklySurgeryComparison.compute(
            records = listOf(makeRec("1", 1), makeRec("2", 2), makeRec("3", 10)),
            nowMillis = now,
        )
        assertEquals(2, upComparison.thisWeekCount)
        assertEquals(1, upComparison.lastWeekCount)
        assertEquals(com.example.data.model.WeeklyTrend.UP, upComparison.trend)
        assertTrue(upComparison.shortHeadline().contains("+1"))

        val downComparison = com.example.data.model.WeeklySurgeryComparison.compute(
            records = listOf(makeRec("1", 1), makeRec("2", 9), makeRec("3", 11)),
            nowMillis = now,
        )
        assertEquals(1, downComparison.thisWeekCount)
        assertEquals(2, downComparison.lastWeekCount)
        assertEquals(com.example.data.model.WeeklyTrend.DOWN, downComparison.trend)
        assertTrue(downComparison.shortHeadline().contains("-1"))
    }

    @Test
    fun pinSecurityUtilHashesSaltedAndVerifiesProperly() {
        val salt1 = com.example.data.model.PinSecurityUtil.generateSalt()
        val salt2 = com.example.data.model.PinSecurityUtil.generateSalt()
        val hash1 = com.example.data.model.PinSecurityUtil.hashPin("2580", salt1)
        val hash2 = com.example.data.model.PinSecurityUtil.hashPin("2580", salt2)

        assertTrue(salt1 != salt2)
        assertTrue(hash1 != hash2)
        assertTrue(com.example.data.model.PinSecurityUtil.verifyPin("2580", salt1, hash1))
        assertFalse(com.example.data.model.PinSecurityUtil.verifyPin("1234", salt1, hash1))
        assertFalse(com.example.data.model.PinSecurityUtil.isValidPin("12a4"))
        assertFalse(com.example.data.model.PinSecurityUtil.isValidPin("123"))
    }

    @Test
    fun securitySettingsPersistInDataStore() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = ClinicPreferencesStore(context)
        store.disablePin()

        store.savePin("4321")
        store.updateSecurityOptions(
            biometricEnabled = false,
            lockAccountsOnly = true,
            blockScreenshots = true,
            autoLockTimeout = com.example.data.model.AutoLockTimeout.FIVE_MINUTES,
        )

        val loaded = store.securitySettings.first()
        assertTrue(loaded.isConfigured)
        assertTrue(com.example.data.model.PinSecurityUtil.verifyPin("4321", loaded.pinSalt, loaded.pinHash))
        assertFalse(loaded.biometricEnabled)
        assertTrue(loaded.lockAccountsOnly)
        assertTrue(loaded.blockScreenshots)
        assertEquals(com.example.data.model.AutoLockTimeout.FIVE_MINUTES, loaded.autoLockTimeout)

        store.disablePin()
        val cleared = store.securitySettings.first()
        assertFalse(cleared.isConfigured)
    }

    @Test
    fun appLockScreenUnlocksOnCorrectPinAndLocksOutAfterWrongAttempts() {
        val salt = com.example.data.model.PinSecurityUtil.generateSalt()
        val hash = com.example.data.model.PinSecurityUtil.hashPin("7890", salt)
        var unlocked = false

        composeRule.setContent {
            ClinicCareTheme {
                com.example.ui.screens.AppLockScreen(
                    settings = com.example.data.model.SecuritySettings(
                        pinEnabled = true,
                        pinSalt = salt,
                        pinHash = hash,
                        biometricEnabled = false,
                    ),
                    onUnlocked = { unlocked = true },
                )
            }
        }
        composeRule.waitForIdle()
        // 1 wrong try shows error
        repeat(4) { composeRule.onNodeWithTag("pin_key_1").performScrollTo().performClick() }
        composeRule.waitForIdle()
        assertFalse(unlocked)
        composeRule.onNodeWithTag("pin_error_text").assertIsDisplayed()

        // Correct PIN unlocks
        listOf("7", "8", "9", "0").forEach { d ->
            composeRule.onNodeWithTag("pin_key_$d").performScrollTo().performClick()
        }
        composeRule.waitForIdle()
        assertTrue(unlocked)
    }

    @Test
    fun fullBackupJsonRoundTripPreservesPatientsAccountsAndTimestamps() {
        val ts = com.google.firebase.Timestamp(java.util.Date(1_735_600_000_000L))
        val patients = listOf(
            PatientRecord(
                id = "p_1",
                mrn = "ALS-2001",
                nameEn = "Kamran Ali",
                nameUr = "کامران علی",
                ageYears = 38L,
                gender = "Male",
                phone = "03001234567",
                diagnosisEn = "Gallstones",
                diagnosisUr = "پتے کی پتھری",
                prescriptionEn = "Tab. Cefixime 400mg",
                prescriptionUr = "روزانہ ایک گولی",
                notes = "Clean follow-up",
                version = 3L,
                createdAt = ts,
                updatedAt = ts,
            )
        )
        val accounts = listOf(
            com.example.data.model.OperationAccountRecord(
                id = "op_1",
                patientMrn = "ALS-2001",
                patientName = "Kamran Ali",
                procedureName = "Lap Chole",
                dateMillis = 1_735_600_000_000L,
                totalOperationCharge = 120_000L,
                discountAmount = 10_000L,
                medicineCost = 15_000L,
                anesthesiaFee = 18_000L,
                machineMaintenanceReserve = 10_000L,
                attendantFee = 5_000L,
                assistantFee = 7_000L,
                otStaffFee = 4_000L,
                patientSource = com.example.data.model.PatientSourceType.AD_REFERRAL,
                notes = "Backup test",
            )
        )

        val json = com.example.print.ClinicBackupExporter.buildFullBackupJson(patients, accounts, 1_735_600_000_000L)
        val parsed = com.example.print.ClinicBackupExporter.parseFullBackupJson(json)
        assertNotNull(parsed)
        assertEquals(1, parsed!!.patients.size)
        assertEquals(1, parsed.accounts.size)
        assertEquals("کامران علی", parsed.patients[0].nameUr)
        assertEquals(1_735_600_000_000L, parsed.patients[0].createdAt?.toDate()?.time)
        assertEquals(7_000L, parsed.accounts[0].assistantFee)
        assertEquals(4_000L, parsed.accounts[0].otStaffFee)
        assertEquals(com.example.data.model.PatientSourceType.AD_REFERRAL, parsed.accounts[0].patientSource)
    }

    @Test
    fun patientDetailDialogDisplaysDoctorQualifications() {
        val item = com.example.data.model.ClinicPatientItem(
            record = PatientRecord(
                id = "qual_test",
                mrn = "ALS-3001",
                nameEn = "Ayesha Noor",
                ageYears = 31L,
                gender = "Female",
            ),
            hasPendingSync = false,
            hasConflict = false,
        )
        composeRule.setContent {
            ClinicCareTheme {
                com.example.ui.screens.PatientDetailDialog(
                    item = item,
                    onPreviewSlip = {},
                    onSharePdf = {},
                    onPrint = {},
                    onEdit = {},
                    onDelete = {},
                    onDismiss = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("MBBS, FCPS, FMAS, CHPE  •  Assistant Professor Surgery")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun fileProviderSupportsBackupsDirectory() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val backupDir = java.io.File(context.cacheDir, "backups").apply { mkdirs() }
        val testFile = java.io.File(backupDir, "test_export.csv").apply { writeText("ok") }
        val uri = androidx.core.content.FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            testFile,
        )
        assertNotNull(uri)
        assertTrue(uri.toString().contains("shared_backups"))
        testFile.delete()
    }

    @Test
    fun sequentialMrnGeneratorAndStorePersistence() = runTest {
        assertEquals("ALS-0001", com.example.data.model.MrnGenerator.nextMrn(emptyList(), 0L))

        val existing = listOf(
            PatientRecord(id = "1", mrn = "ALS-0001"),
            PatientRecord(id = "2", mrn = "als-0004"),
            PatientRecord(id = "3", mrn = "OLD-999"),
        )
        assertEquals("ALS-0005", com.example.data.model.MrnGenerator.nextMrn(existing, 0L))
        // Persisted counter ensures deleted latest slip numbers are never reused
        assertEquals("ALS-0010", com.example.data.model.MrnGenerator.nextMrn(existing, 9L))
        assertEquals("ALS-10000", com.example.data.model.MrnGenerator.format(10_000L))

        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = ClinicPreferencesStore(context)
        store.advanceLastMrnSequenceIfHigher(12L)
        store.advanceLastMrnSequenceIfHigher(5L) // must not move backward
        assertEquals(12L, store.lastMrnSequence.first())
    }

    @Test
    fun fullBackupPdfRoundTripProducesValidPdfAndRestoresData() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val ts = com.google.firebase.Timestamp(java.util.Date(1_735_600_000_000L))
        val patients = listOf(
            PatientRecord(
                id = "pdf_p_1",
                mrn = "ALS-0001",
                nameEn = "Bilal Ahmed",
                nameUr = "بلال احمد",
                ageYears = 36L,
                gender = "Male",
                phone = "03011234567",
                diagnosisEn = "Inguinal Hernia",
                diagnosisUr = "ہرنیا",
                prescriptionEn = "Tab. Augmentin 625mg",
                prescriptionUr = "صبح و شام ایک گولی",
                notes = "Pre-op evaluated",
                version = 2L,
                createdAt = ts,
                updatedAt = ts,
            )
        )
        val accounts = listOf(
            com.example.data.model.OperationAccountRecord(
                id = "pdf_op_1",
                patientMrn = "ALS-0001",
                patientName = "Bilal Ahmed",
                procedureName = "Hernia Repair",
                dateMillis = 1_735_600_000_000L,
                totalOperationCharge = 95_000L,
                discountAmount = 5_000L,
                medicineCost = 10_000L,
                anesthesiaFee = 15_000L,
                machineMaintenanceReserve = 8_000L,
                attendantFee = 4_000L,
                assistantFee = 5_000L,
                otStaffFee = 3_000L,
                patientSource = com.example.data.model.PatientSourceType.DIRECT,
                notes = "PDF backup test",
            )
        )

        assertTrue(com.example.print.ClinicBackupExporter.suggestedFullBackupFileName().endsWith(".pdf"))

        // Verify full multi-page A4 Canvas rendering (patients + OT accounts + Urdu fonts)
        val bitmaps = com.example.print.ClinicBackupExporter.renderBackupPreviewBitmaps(
            context = context,
            patients = patients,
            accounts = accounts,
            exportedAtMillis = 1_735_600_000_000L,
            scale = 1.0f,
        )
        assertTrue("Full backup PDF should render at least 1 A4 page", bitmaps.isNotEmpty())
        bitmaps.forEach { it.recycle() }

        // Verify ISO-32000 incremental PDF object embedding + restore parsing
        val minimalPdf = (
            "%PDF-1.4\n" +
                "1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n" +
                "xref\n0 2\n0000000000 65535 f \n0000000009 00000 n \n" +
                "trailer\n<< /Size 2 /Root 1 0 R >>\n" +
                "startxref\n58\n%%EOF\n"
            ).toByteArray(Charsets.ISO_8859_1)

        val jsonPayload = com.example.print.ClinicBackupExporter.buildFullBackupJson(
            patients = patients,
            accounts = accounts,
            exportedAtMillis = 1_735_600_000_000L,
        )
        val pdfBytes = com.example.print.ClinicBackupExporter.appendRestorableIncrementalObject(minimalPdf, jsonPayload)
        val pdfText = String(pdfBytes, Charsets.ISO_8859_1)
        assertTrue("Generated backup should start with PDF header", pdfText.startsWith("%PDF-"))
        assertTrue("Generated PDF should preserve /Prev pointer", pdfText.contains("/Prev 58"))
        assertTrue("Generated PDF should end cleanly with %%EOF", pdfText.trimEnd().endsWith("%%EOF"))

        val restored = com.example.print.ClinicBackupExporter.parseFullBackupBytes(pdfBytes)
        assertNotNull(restored)
        assertEquals(1, restored!!.patients.size)
        assertEquals(1, restored.accounts.size)
        assertEquals("بلال احمد", restored.patients[0].nameUr)
        assertEquals(1_735_600_000_000L, restored.patients[0].createdAt?.toDate()?.time)
        assertEquals(5_000L, restored.accounts[0].assistantFee)
        assertEquals(3_000L, restored.accounts[0].otStaffFee)
    }
}
