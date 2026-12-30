package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MedicalServices
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.firebase.ClinicPreferencesStore
import com.example.data.model.AppLanguage
import com.example.data.model.AutoLockTimeout
import com.example.data.model.ClinicPatientItem
import com.example.data.model.MrnGenerator
import com.example.data.model.OperationAccountRecord
import com.example.data.model.PatientRecord
import com.example.data.model.RecordConflict
import com.example.data.model.SavePatientOutcome
import com.example.data.model.SecuritySettings
import com.example.data.model.SyncStatus
import com.example.data.model.ThemeMode
import com.example.data.model.UiState
import com.example.notifications.WeeklySurgeryNotifier
import com.example.print.ClinicBackupExporter
import com.example.print.PrescriptionPrinter
import com.example.ui.ClinicController
import com.example.ui.LocalTestClinicViewModel
import com.example.ui.OperationBillingViewModel
import com.example.ui.components.AlsClinicEmblem
import com.example.ui.components.ClinicBrandInfo
import com.example.ui.components.ClinicContactFooterCard
import com.example.ui.components.DoctorLetterheadHeaderCard
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.UrduBodyStyle
import com.example.ui.theme.UrduTitleStyle
import kotlinx.coroutines.launch

private enum class ClinicTab(val label: String) {
    PATIENTS("Patients"),
    ACCOUNTS("OT Accounts"),
}

private enum class PatientFilter(val label: String) {
    ALL("All"),
    MALE("Male"),
    FEMALE("Female"),
    PENDING("Pending"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClinicDashboardScreen(
    viewModel: ClinicController,
    isDoctorAdmin: Boolean,
    billingViewModel: OperationBillingViewModel? = null,
    themeMode: ThemeMode = ThemeMode.LIGHT,
    appLanguage: AppLanguage = AppLanguage.EN,
    securitySettings: SecuritySettings = SecuritySettings(),
    onSelectThemeMode: (ThemeMode) -> Unit = {},
    onSelectLanguage: (AppLanguage) -> Unit = {},
    onSavePin: (String) -> Unit = {},
    onDisablePin: () -> Unit = {},
    onToggleBiometric: (Boolean) -> Unit = {},
    onToggleLockAccountsOnly: (Boolean) -> Unit = {},
    onToggleBlockScreenshots: (Boolean) -> Unit = {},
    onSelectAutoLockTimeout: (AutoLockTimeout) -> Unit = {},
    onLockNow: () -> Unit = {},
    onOpenLogin: () -> Unit = {},
    onLogoutConfirmed: (clearLocalUnsynced: Boolean) -> Unit,
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val prefsStore = remember(context) { ClinicPreferencesStore(context) }
    val resolvedBillingVm = billingViewModel ?: remember(prefsStore) {
        OperationBillingViewModel(prefsStore)
    }
    val lastMrnSequence by prefsStore.lastMrnSequence.collectAsStateWithLifecycle(initialValue = 0L)

    val patientsState by viewModel.filteredPatientsState.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()
    val unsyncedCount by viewModel.unsyncedCount.collectAsStateWithLifecycle()
    val conflicts by viewModel.conflicts.collectAsStateWithLifecycle()
    val approvedEmails by viewModel.approvedEmails.collectAsStateWithLifecycle()
    val bannerMessage by viewModel.bannerMessage.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()

    val accountRecords by resolvedBillingVm.filteredRecords.collectAsStateWithLifecycle()
    val accountSummary by resolvedBillingVm.summary.collectAsStateWithLifecycle()
    val weeklyComparison by resolvedBillingVm.weeklyComparison.collectAsStateWithLifecycle()
    val weeklyAlertsEnabled by resolvedBillingVm.weeklyAlertsEnabled.collectAsStateWithLifecycle()
    val periodFilter by resolvedBillingVm.periodFilter.collectAsStateWithLifecycle()
    val customStartMillis by resolvedBillingVm.customStartMillis.collectAsStateWithLifecycle()
    val customEndMillis by resolvedBillingVm.customEndMillis.collectAsStateWithLifecycle()
    val accountSearch by resolvedBillingVm.searchQuery.collectAsStateWithLifecycle()
    val accountFilter by resolvedBillingVm.activeFilter.collectAsStateWithLifecycle()

    // Doctor-only private accounts tab (hidden from non-doctor staff accounts)
    val canViewDoctorAccounts = isDoctorAdmin || viewModel.isLocalTestMode

    var activeTab by remember { mutableStateOf(ClinicTab.PATIENTS) }
    var editingTarget by remember { mutableStateOf<PatientRecord?>(null) }
    var previewSlipTarget by remember { mutableStateOf<PatientRecord?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var selectedItem by remember { mutableStateOf<ClinicPatientItem?>(null) }
    var activeConflict by remember { mutableStateOf<RecordConflict?>(null) }
    var showUnsyncedLogoutDialog by remember { mutableStateOf(false) }
    var showStaffDialog by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showSecurityDialog by remember { mutableStateOf(false) }
    var accountsUnlockedSession by remember { mutableStateOf(false) }
    var showAccountsUnlockOverlay by remember { mutableStateOf(false) }
    var activeFilter by remember { mutableStateOf(PatientFilter.ALL) }
    var pendingDeletePatient by remember { mutableStateOf<PatientRecord?>(null) }
    var pendingDeleteAccount by remember { mutableStateOf<OperationAccountRecord?>(null) }

    val selectAccountsTab: () -> Unit = {
        if (securitySettings.isConfigured && securitySettings.lockAccountsOnly && !accountsUnlockedSession) {
            showAccountsUnlockOverlay = true
        } else {
            activeTab = ClinicTab.ACCOUNTS
        }
    }

    var showAccountDialog by remember { mutableStateOf(false) }
    var editingAccount by remember { mutableStateOf<OperationAccountRecord?>(null) }

    val availablePatients: List<PatientRecord> = when (val s = patientsState) {
        is UiState.Success -> s.data.map { it.record }
        else -> emptyList()
    }

    val createBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val patientsSnapshot = (viewModel as? LocalTestClinicViewModel)?.getAllPatientsSnapshot()
                ?: availablePatients
            val accountsSnapshot = resolvedBillingVm.records.value
            val ok = ClinicBackupExporter.writeFullBackupToUriAsync(
                context = context,
                uri = uri,
                patients = patientsSnapshot,
                accounts = accountsSnapshot,
            )
            snackbarHostState.showSnackbar(
                if (ok) {
                    "PDF backup saved (${patientsSnapshot.size} patients, ${accountsSnapshot.size} OT bills)."
                } else {
                    "Could not save PDF backup file."
                }
            )
        }
    }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val payload = ClinicBackupExporter.readFullBackupFromUriAsync(context, uri)
            if (payload == null) {
                snackbarHostState.showSnackbar("Invalid backup file. Please choose an ALS PDF backup.")
                return@launch
            }
            val addedPatients = (viewModel as? LocalTestClinicViewModel)
                ?.mergeImportedPatients(payload.patients)
                ?: 0
            val addedAccounts = resolvedBillingVm.mergeImportedAccounts(payload.accounts)
            snackbarHostState.showSnackbar(
                "Restored $addedPatients new patient(s) and $addedAccounts new OT bill(s)."
            )
        }
    }

    LaunchedEffect(canViewDoctorAccounts) {
        if (!canViewDoctorAccounts && activeTab == ClinicTab.ACCOUNTS) {
            activeTab = ClinicTab.PATIENTS
        }
        if (canViewDoctorAccounts && resolvedBillingVm.shouldAutoNotifyThisWeek()) {
            if (WeeklySurgeryNotifier.showWeeklySummaryNotification(context, weeklyComparison)) {
                resolvedBillingVm.markCurrentWeekNotified()
            }
        }
    }

    LaunchedEffect(bannerMessage) {
        val msg = bannerMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.dismissBanner()
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideLayout = maxWidth >= 840.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                Column {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ),
                        navigationIcon = {
                            Box(modifier = Modifier.padding(start = 12.dp, end = 4.dp)) {
                                AlsClinicEmblem(compact = true)
                            }
                        },
                        title = {
                            Column {
                                Text(
                                    text = if (activeTab == ClinicTab.PATIENTS) {
                                        "ALS Clinic"
                                    } else {
                                        strings.tabAccounts
                                    },
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = if (activeTab == ClinicTab.PATIENTS) {
                                        ClinicBrandInfo.DOCTOR_NAME_EN
                                    } else {
                                        strings.appSubtitleAccounts
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        },
                        actions = {
                            if (!viewModel.isLocalTestMode) {
                                SyncStatusBadge(
                                    status = syncStatus,
                                    unsyncedCount = unsyncedCount,
                                    compact = false,
                                    onClick = { viewModel.syncNow() },
                                )
                            }

                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                onClick = {
                                    if (securitySettings.isConfigured) {
                                        accountsUnlockedSession = false
                                        if (securitySettings.lockAccountsOnly) {
                                            activeTab = ClinicTab.PATIENTS
                                        }
                                        onLockNow()
                                    } else {
                                        showSecurityDialog = true
                                    }
                                },
                                color = if (securitySettings.isConfigured) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("topbar_security_button"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(
                                        imageVector = if (securitySettings.isConfigured) {
                                            Icons.Outlined.Lock
                                        } else {
                                            Icons.Outlined.Shield
                                        },
                                        contentDescription = if (securitySettings.isConfigured) {
                                            strings.lockBtn
                                        } else {
                                            strings.securityBtn
                                        },
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = if (securitySettings.isConfigured) {
                                            strings.lockBtn
                                        } else {
                                            strings.securityBtn
                                        },
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        maxLines = 1,
                                    )
                                }
                            }

                            IconButton(
                                onClick = { showSettingsDialog = true },
                                modifier = Modifier.testTag("open_settings_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Tune,
                                    contentDescription = strings.settingsTitle,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }

                            Box {
                                IconButton(
                                    onClick = { showOverflowMenu = true },
                                    modifier = Modifier.testTag("more_tools_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.MoreVert,
                                        contentDescription = "Clinic Options",
                                    )
                                }
                                DropdownMenu(
                                    expanded = showOverflowMenu,
                                    onDismissRequest = { showOverflowMenu = false },
                                ) {
                                    DropdownMenuItem(
                                        text = { Text(strings.securityTitle) },
                                        leadingIcon = {
                                            Icon(Icons.Outlined.Shield, contentDescription = null)
                                        },
                                        onClick = {
                                            showOverflowMenu = false
                                            showSecurityDialog = true
                                        },
                                        modifier = Modifier.testTag("menu_security_button"),
                                    )
                                    if (canViewDoctorAccounts) {
                                        DropdownMenuItem(
                                            text = { Text(strings.exportAccountsCsv) },
                                            leadingIcon = {
                                                Icon(Icons.Outlined.Download, contentDescription = null)
                                            },
                                            onClick = {
                                                showOverflowMenu = false
                                                scope.launch {
                                                    val ok = ClinicBackupExporter.exportAccountsCsvAsync(
                                                        context = context,
                                                        records = resolvedBillingVm.records.value,
                                                    )
                                                    if (!ok) {
                                                        snackbarHostState.showSnackbar("Could not export backup file.")
                                                    }
                                                }
                                            },
                                            modifier = Modifier.testTag("menu_export_csv_button"),
                                        )
                                        DropdownMenuItem(
                                            text = { Text(strings.backupAllData) },
                                            leadingIcon = {
                                                Icon(Icons.Outlined.Save, contentDescription = null)
                                            },
                                            onClick = {
                                                showOverflowMenu = false
                                                createBackupLauncher.launch(
                                                    ClinicBackupExporter.suggestedFullBackupFileName()
                                                )
                                            },
                                            modifier = Modifier.testTag("menu_backup_pdf_button"),
                                        )
                                        if (viewModel is LocalTestClinicViewModel) {
                                            DropdownMenuItem(
                                                text = { Text(strings.restoreBackup) },
                                                leadingIcon = {
                                                    Icon(Icons.Outlined.Restore, contentDescription = null)
                                                },
                                                onClick = {
                                                    showOverflowMenu = false
                                                    restoreBackupLauncher.launch(
                                                        arrayOf("application/pdf", "*/*")
                                                    )
                                                },
                                                modifier = Modifier.testTag("menu_restore_pdf_button"),
                                            )
                                        }
                                    }
                                    if (viewModel.isLocalTestMode) {
                                        HorizontalDivider()
                                        DropdownMenuItem(
                                            text = { Text("Cloud Login (Google)") },
                                            leadingIcon = {
                                                Icon(Icons.AutoMirrored.Filled.Login, contentDescription = null)
                                            },
                                            onClick = {
                                                showOverflowMenu = false
                                                onOpenLogin()
                                            },
                                            modifier = Modifier.testTag("open_login_button"),
                                        )
                                    } else {
                                        if (isDoctorAdmin) {
                                            DropdownMenuItem(
                                                text = { Text("Approved Staff Emails") },
                                                leadingIcon = {
                                                    Icon(Icons.Outlined.Group, contentDescription = null)
                                                },
                                                onClick = {
                                                    showOverflowMenu = false
                                                    showStaffDialog = true
                                                },
                                                modifier = Modifier.testTag("manage_staff_button"),
                                            )
                                        }
                                        DropdownMenuItem(
                                            text = { Text("Sync Pending Records") },
                                            leadingIcon = {
                                                Icon(Icons.Outlined.Sync, contentDescription = null)
                                            },
                                            onClick = {
                                                showOverflowMenu = false
                                                viewModel.syncNow()
                                            },
                                        )
                                        HorizontalDivider()
                                        DropdownMenuItem(
                                            text = { Text("Logout") },
                                            leadingIcon = {
                                                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                                            },
                                            onClick = {
                                                showOverflowMenu = false
                                                if (unsyncedCount > 0) {
                                                    showUnsyncedLogoutDialog = true
                                                } else {
                                                    onLogoutConfirmed(false)
                                                }
                                            },
                                            modifier = Modifier.testTag("logout_button"),
                                        )
                                    }
                                }
                            }
                        },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            },
            bottomBar = {
                if (!isWideLayout && canViewDoctorAccounts) {
                    Column {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp,
                        ) {
                            NavigationBarItem(
                                selected = activeTab == ClinicTab.PATIENTS,
                                onClick = { activeTab = ClinicTab.PATIENTS },
                                icon = {
                                    Icon(
                                        imageVector = if (activeTab == ClinicTab.PATIENTS) Icons.Filled.People else Icons.Outlined.People,
                                        contentDescription = "Patients",
                                    )
                                },
                                label = { Text(strings.tabPatients) },
                                modifier = Modifier.testTag("tab_patients"),
                            )
                            NavigationBarItem(
                                selected = activeTab == ClinicTab.ACCOUNTS,
                                onClick = selectAccountsTab,
                                icon = {
                                    Icon(
                                        imageVector = if (activeTab == ClinicTab.ACCOUNTS) Icons.Filled.AccountBalanceWallet else Icons.Outlined.AccountBalanceWallet,
                                        contentDescription = strings.tabAccounts,
                                    )
                                },
                                label = { Text(strings.tabAccounts) },
                                modifier = Modifier.testTag("tab_accounts"),
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                ExtendedFloatingActionButton(
                    onClick = {
                        if (activeTab == ClinicTab.PATIENTS) {
                            showCreateDialog = true
                        } else {
                            editingAccount = null
                            showAccountDialog = true
                        }
                    },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = {
                        Text(if (activeTab == ClinicTab.PATIENTS) strings.newPatientFab else strings.addBillFab)
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag(
                        if (activeTab == ClinicTab.PATIENTS) "add_patient_fab" else "add_bill_fab"
                    ),
                )
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (isWideLayout && canViewDoctorAccounts) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        Spacer(modifier = Modifier.height(12.dp))
                        NavigationRailItem(
                            selected = activeTab == ClinicTab.PATIENTS,
                            onClick = { activeTab = ClinicTab.PATIENTS },
                            icon = {
                                Icon(
                                    imageVector = if (activeTab == ClinicTab.PATIENTS) Icons.Filled.People else Icons.Outlined.People,
                                    contentDescription = strings.tabPatients,
                                )
                            },
                            label = { Text(strings.tabPatients) },
                            modifier = Modifier.testTag("rail_patients"),
                        )
                        NavigationRailItem(
                            selected = activeTab == ClinicTab.ACCOUNTS,
                            onClick = selectAccountsTab,
                            icon = {
                                Icon(
                                    imageVector = if (activeTab == ClinicTab.ACCOUNTS) Icons.Filled.AccountBalanceWallet else Icons.Outlined.AccountBalanceWallet,
                                    contentDescription = strings.tabAccounts,
                                )
                            },
                            label = { Text(strings.accountsRailLabel) },
                            modifier = Modifier.testTag("rail_accounts"),
                        )
                    }
                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    if (activeTab == ClinicTab.ACCOUNTS && canViewDoctorAccounts) {
                        OperationAccountsContent(
                            records = accountRecords,
                            summary = accountSummary,
                            weeklyComparison = weeklyComparison,
                            weeklyAlertsEnabled = weeklyAlertsEnabled,
                            periodFilter = periodFilter,
                            customStartMillis = customStartMillis,
                            customEndMillis = customEndMillis,
                            searchQuery = accountSearch,
                            activeFilter = accountFilter,
                            onPeriodFilterChange = resolvedBillingVm::onPeriodFilterChange,
                            onCustomStartChange = resolvedBillingVm::setCustomStartMillis,
                            onCustomEndChange = resolvedBillingVm::setCustomEndMillis,
                            onToggleWeeklyAlerts = resolvedBillingVm::setWeeklyAlertsEnabled,
                            onNotifyFeedback = { msg ->
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            },
                            onSearchChange = resolvedBillingVm::onSearchQueryChange,
                            onFilterChange = resolvedBillingVm::onFilterChange,
                            onAddClick = {
                                editingAccount = null
                                showAccountDialog = true
                            },
                            onEditClick = { rec ->
                                editingAccount = rec
                                showAccountDialog = true
                            },
                            onDeleteClick = { rec ->
                                pendingDeleteAccount = rec
                            },
                        )
                    } else {
                        PatientsTabContent(
                            patientsState = patientsState,
                            searchQuery = searchQuery,
                            activeFilter = activeFilter,
                            conflicts = conflicts,
                            selectedItem = selectedItem,
                            isWideLayout = isWideLayout,
                            onSearchChange = viewModel::onSearchQueryChange,
                            onFilterChange = { activeFilter = it },
                            onResolveConflict = { activeConflict = it },
                            onCreatePatient = { showCreateDialog = true },
                            onSelectItem = { selectedItem = it },
                            onPreviewSlip = { previewSlipTarget = it },
                            onSharePdf = { patient ->
                                scope.launch { PrescriptionPrinter.sharePatientPdfAsync(context, patient) }
                            },
                            onPrint = { PrescriptionPrinter.printPatientSlip(context, it) },
                            onEdit = { editingTarget = it },
                            onDelete = { patientId ->
                                pendingDeletePatient = availablePatients.firstOrNull { it.id == patientId }
                            },
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        val allPatientsForMrn = (viewModel as? LocalTestClinicViewModel)?.getAllPatientsSnapshot()
            ?: availablePatients
        val suggestedMrn = remember(allPatientsForMrn, lastMrnSequence) {
            MrnGenerator.nextMrn(allPatientsForMrn, lastMrnSequence)
        }
        PatientEditorDialog(
            existingRecord = null,
            suggestedMrn = suggestedMrn,
            isSaving = isSaving,
            onSave = { draft ->
                viewModel.createPatient(draft) { success ->
                    if (success) {
                        MrnGenerator.extractSequence(draft.mrn)?.let { seq ->
                            scope.launch { prefsStore.advanceLastMrnSequenceIfHigher(seq) }
                        }
                        showCreateDialog = false
                    }
                }
            },
            onDismiss = { showCreateDialog = false },
        )
    }

    editingTarget?.let { target ->
        PatientEditorDialog(
            existingRecord = target,
            isSaving = isSaving,
            onSave = { draft ->
                viewModel.savePatientEdit(target.id, target.version, draft) { outcome ->
                    if (outcome != null) {
                        editingTarget = null
                        if (outcome == SavePatientOutcome.CONFLICT_DETECTED) {
                            activeConflict = conflicts.firstOrNull { it.patientId == target.id }
                        }
                    }
                }
            },
            onDismiss = { editingTarget = null },
        )
    }

    if (showAccountDialog) {
        OperationAccountDialog(
            existing = editingAccount,
            availablePatients = availablePatients,
            onSave = { draft ->
                val err = resolvedBillingVm.saveAccount(editingAccount?.id, draft)
                if (err == null) {
                    val savedName = draft.patientName.trim()
                    scope.launch {
                        snackbarHostState.showSnackbar("Saved operation bill for $savedName")
                    }
                }
                err
            },
            onDismiss = {
                showAccountDialog = false
                editingAccount = null
            },
        )
    }

    val currentDetail = selectedItem
    if (currentDetail != null) {
        PatientDetailDialog(
            item = currentDetail,
            onPreviewSlip = {
                selectedItem = null
                previewSlipTarget = currentDetail.record
            },
            onSharePdf = {
                scope.launch { PrescriptionPrinter.sharePatientPdfAsync(context, currentDetail.record) }
            },
            onPrint = {
                PrescriptionPrinter.printPatientSlip(context, currentDetail.record)
            },
            onEdit = {
                selectedItem = null
                editingTarget = currentDetail.record
            },
            onDelete = {
                selectedItem = null
                pendingDeletePatient = currentDetail.record
            },
            onDismiss = { selectedItem = null },
        )
    }

    val slipTarget = previewSlipTarget
    if (slipTarget != null) {
        PatientSlipPreviewDialog(
            patient = slipTarget,
            onPrint = { PrescriptionPrinter.printPatientSlip(context, slipTarget) },
            onSharePdf = {
                scope.launch { PrescriptionPrinter.sharePatientPdfAsync(context, slipTarget) }
            },
            onDismiss = { previewSlipTarget = null },
        )
    }

    val deletePatientTarget = pendingDeletePatient
    if (deletePatientTarget != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { pendingDeletePatient = null },
            title = { Text(strings.confirmDeleteTitle) },
            text = { Text("${strings.confirmDeletePatientMsg}\n\n${deletePatientTarget.nameEn} (${deletePatientTarget.mrn})") },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeletePatient = null
                        viewModel.deletePatient(deletePatientTarget.id)
                        scope.launch {
                            val res = snackbarHostState.showSnackbar(
                                message = "Deleted ${deletePatientTarget.nameEn}",
                                actionLabel = if (viewModel is LocalTestClinicViewModel) strings.undoBtn else null,
                            )
                            if (res == androidx.compose.material3.SnackbarResult.ActionPerformed && viewModel is LocalTestClinicViewModel) {
                                viewModel.restorePatient(deletePatientTarget)
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_delete_button"),
                ) {
                    Text(strings.deleteBtn)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeletePatient = null }) {
                    Text(strings.cancel)
                }
            },
        )
    }

    val deleteAccountTarget = pendingDeleteAccount
    if (deleteAccountTarget != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { pendingDeleteAccount = null },
            title = { Text(strings.confirmDeleteTitle) },
            text = { Text("${strings.confirmDeleteBillMsg}\n\n${deleteAccountTarget.patientName} • ${deleteAccountTarget.procedureName}") },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteAccount = null
                        resolvedBillingVm.deleteAccount(deleteAccountTarget.id)
                        scope.launch {
                            val res = snackbarHostState.showSnackbar(
                                message = "Removed bill for ${deleteAccountTarget.patientName}",
                                actionLabel = strings.undoBtn,
                            )
                            if (res == androidx.compose.material3.SnackbarResult.ActionPerformed) {
                                resolvedBillingVm.restoreAccount(deleteAccountTarget)
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_delete_bill_button"),
                ) {
                    Text(strings.deleteBtn)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteAccount = null }) {
                    Text(strings.cancel)
                }
            },
        )
    }

    val conflictToResolve = activeConflict
    if (conflictToResolve != null) {
        ConflictResolutionDialog(
            conflict = conflictToResolve,
            onResolve = { resolution ->
                viewModel.resolveConflict(conflictToResolve.patientId, resolution)
                activeConflict = null
            },
            onDismiss = { activeConflict = null },
        )
    }

    if (showUnsyncedLogoutDialog) {
        UnsyncedLogoutWarningDialog(
            unsyncedCount = unsyncedCount,
            onWaitAndSync = { showUnsyncedLogoutDialog = false },
            onConfirmForceLogout = {
                showUnsyncedLogoutDialog = false
                scope.launch {
                    viewModel.clearLocalUnsyncedBeforeForcedLogout()
                    onLogoutConfirmed(true)
                }
            },
        )
    }

    if (showStaffDialog) {
        ApprovedStaffDialog(
            entries = approvedEmails,
            onApprove = viewModel::approveStaffEmail,
            onToggleActive = viewModel::toggleStaffEmail,
            onRemove = viewModel::removeStaffEmail,
            onDismiss = { showStaffDialog = false },
        )
    }

    if (showSettingsDialog) {
        AppearanceSettingsDialog(
            currentThemeMode = themeMode,
            currentLanguage = appLanguage,
            onSelectThemeMode = onSelectThemeMode,
            onSelectLanguage = onSelectLanguage,
            onDismiss = { showSettingsDialog = false },
        )
    }

    if (showSecurityDialog) {
        SecuritySettingsDialog(
            settings = securitySettings,
            onSavePin = { pin ->
                onSavePin(pin)
                accountsUnlockedSession = true
            },
            onDisablePin = {
                accountsUnlockedSession = false
                onDisablePin()
            },
            onToggleBiometric = onToggleBiometric,
            onToggleLockAccountsOnly = { onlyAccounts ->
                if (!onlyAccounts) accountsUnlockedSession = false
                onToggleLockAccountsOnly(onlyAccounts)
            },
            onToggleBlockScreenshots = onToggleBlockScreenshots,
            onSelectAutoLockTimeout = onSelectAutoLockTimeout,
            onLockNow = {
                accountsUnlockedSession = false
                if (securitySettings.lockAccountsOnly) {
                    activeTab = ClinicTab.PATIENTS
                }
                onLockNow()
            },
            onDismiss = { showSecurityDialog = false },
        )
    }

    if (showAccountsUnlockOverlay && securitySettings.isConfigured) {
        AppLockScreen(
            settings = securitySettings,
            isAccountsUnlock = true,
            onUnlocked = {
                accountsUnlockedSession = true
                showAccountsUnlockOverlay = false
                activeTab = ClinicTab.ACCOUNTS
            },
            onCancel = { showAccountsUnlockOverlay = false },
        )
    }
}

@Composable
private fun PatientsTabContent(
    patientsState: UiState<List<ClinicPatientItem>>,
    searchQuery: String,
    activeFilter: PatientFilter,
    conflicts: List<RecordConflict>,
    selectedItem: ClinicPatientItem?,
    isWideLayout: Boolean,
    onSearchChange: (String) -> Unit,
    onFilterChange: (PatientFilter) -> Unit,
    onResolveConflict: (RecordConflict) -> Unit,
    onCreatePatient: () -> Unit,
    onSelectItem: (ClinicPatientItem) -> Unit,
    onPreviewSlip: (PatientRecord) -> Unit,
    onSharePdf: (PatientRecord) -> Unit,
    onPrint: (PatientRecord) -> Unit,
    onEdit: (PatientRecord) -> Unit,
    onDelete: (String) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(visible = conflicts.isNotEmpty()) {
            val firstConflict = conflicts.firstOrNull()
            if (firstConflict != null) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${conflicts.size} Sync Conflict(s)",
                                style = MaterialTheme.typography.labelLarge,
                            )
                            Text(
                                text = "Edited on two devices — choose which to keep.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Button(
                            onClick = { onResolveConflict(firstConflict) },
                            modifier = Modifier.testTag("open_conflict_button"),
                        ) {
                            Text("Resolve")
                        }
                    }
                }
            }
        }

        when (patientsState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is UiState.Error -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = patientsState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            is UiState.Success -> {
                val allItems = patientsState.data
                val displayedItems = remember(allItems, activeFilter) {
                    when (activeFilter) {
                        PatientFilter.ALL -> allItems
                        PatientFilter.MALE -> allItems.filter { it.record.gender.equals("Male", true) }
                        PatientFilter.FEMALE -> allItems.filter { it.record.gender.equals("Female", true) }
                        PatientFilter.PENDING -> allItems.filter { it.hasPendingSync || it.hasConflict }
                    }
                }

                if (isWideLayout) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            contentPadding = PaddingValues(top = 10.dp, bottom = 104.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            item(key = "letterhead_header") { DoctorLetterheadHeaderCard() }
                            item(key = "search_and_filters") {
                                SearchAndFilterBar(
                                    searchQuery = searchQuery,
                                    onSearchChange = onSearchChange,
                                    activeFilter = activeFilter,
                                    onFilterChange = onFilterChange,
                                    totalCount = allItems.size,
                                )
                            }
                            if (displayedItems.isEmpty()) {
                                item(key = "empty") {
                                    EmptyPatientsView(
                                        hasQuery = searchQuery.isNotBlank() || activeFilter != PatientFilter.ALL,
                                        onCreate = onCreatePatient,
                                    )
                                }
                            } else {
                                items(displayedItems, key = { it.record.id }) { item ->
                                    PatientRecordCard(
                                        item = item,
                                        isSelected = selectedItem?.record?.id == item.record.id,
                                        onClick = { onSelectItem(item) },
                                        onPreviewSlip = { onPreviewSlip(item.record) },
                                        onPrint = { onPrint(item.record) },
                                        onEdit = { onEdit(item.record) },
                                    )
                                }
                            }
                            item(key = "contact_footer") { ClinicContactFooterCard() }
                        }

                        val activeSelection = selectedItem?.let { sel ->
                            displayedItems.firstOrNull { it.record.id == sel.record.id }
                        } ?: displayedItems.firstOrNull()

                        if (activeSelection != null) {
                            WidePatientDetailPane(
                                item = activeSelection,
                                onPreviewSlip = { onPreviewSlip(activeSelection.record) },
                                onSharePdf = { onSharePdf(activeSelection.record) },
                                onPrint = { onPrint(activeSelection.record) },
                                onEdit = { onEdit(activeSelection.record) },
                                onDelete = { onDelete(activeSelection.record.id) },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .padding(top = 10.dp, bottom = 16.dp),
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .widthIn(max = 700.dp)
                            .align(Alignment.CenterHorizontally)
                            .fillMaxSize(),
                        contentPadding = PaddingValues(top = 10.dp, bottom = 104.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item(key = "letterhead_header") { DoctorLetterheadHeaderCard() }
                        item(key = "search_and_filters") {
                            SearchAndFilterBar(
                                searchQuery = searchQuery,
                                onSearchChange = onSearchChange,
                                activeFilter = activeFilter,
                                onFilterChange = onFilterChange,
                                totalCount = allItems.size,
                            )
                        }
                        if (displayedItems.isEmpty()) {
                            item(key = "empty") {
                                EmptyPatientsView(
                                    hasQuery = searchQuery.isNotBlank() || activeFilter != PatientFilter.ALL,
                                    onCreate = onCreatePatient,
                                )
                            }
                        } else {
                            items(displayedItems, key = { it.record.id }) { item ->
                                PatientRecordCard(
                                    item = item,
                                    isSelected = false,
                                    onClick = { onSelectItem(item) },
                                    onPreviewSlip = { onPreviewSlip(item.record) },
                                    onPrint = { onPrint(item.record) },
                                    onEdit = { onEdit(item.record) },
                                )
                            }
                        }
                        item(key = "contact_footer") { ClinicContactFooterCard() }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchAndFilterBar(
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    activeFilter: PatientFilter,
    onFilterChange: (PatientFilter) -> Unit,
    totalCount: Int,
) {
    val strings = LocalAppStrings.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text(strings.searchPatientsHint) },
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
                .testTag("patient_search_input"),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PatientFilter.entries.forEach { filter ->
                val filterLabel = when (filter) {
                    PatientFilter.ALL -> "${strings.filterAll} ($totalCount)"
                    PatientFilter.MALE -> strings.filterMale
                    PatientFilter.FEMALE -> strings.filterFemale
                    PatientFilter.PENDING -> strings.filterPending
                }
                FilterChip(
                    selected = activeFilter == filter,
                    onClick = { onFilterChange(filter) },
                    label = { Text(filterLabel) },
                )
            }
        }
    }
}

@Composable
private fun SyncStatusBadge(
    status: SyncStatus,
    unsyncedCount: Int,
    compact: Boolean = false,
    onClick: () -> Unit,
) {
    val (label, icon, containerColor, contentColor) = when (status) {
        SyncStatus.OFFLINE -> Quad(
            if (unsyncedCount > 0) "Offline ($unsyncedCount)" else "Offline",
            Icons.Outlined.CloudOff,
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
        )
        SyncStatus.SYNCING -> Quad(
            if (unsyncedCount > 0) "Syncing ($unsyncedCount)" else "Syncing",
            Icons.Outlined.Sync,
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
        )
        SyncStatus.SYNCED -> Quad(
            "Synced",
            Icons.Outlined.CloudDone,
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }

    Surface(
        onClick = onClick,
        color = containerColor,
        contentColor = contentColor,
        shape = RoundedCornerShape(999.dp),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("sync_status_badge"),
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact && unsyncedCount == 0) 8.dp else 10.dp,
                vertical = 6.dp,
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, contentDescription = label, modifier = Modifier.size(16.dp))
            if (!compact) {
                Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
            } else if (unsyncedCount > 0) {
                Text(
                    text = unsyncedCount.toString(),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                )
            }
        }
    }
}

private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

@Composable
private fun PatientAvatarBadge(
    name: String,
    gender: String,
    modifier: Modifier = Modifier,
) {
    val initials = remember(name) {
        name.trim()
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
            .take(2)
            .mapNotNull { it.firstOrNull()?.uppercaseChar() }
            .joinToString("")
            .ifEmpty { "P" }
    }
    val isFemale = gender.equals("Female", ignoreCase = true)
    val bgColor = if (isFemale) {
        MaterialTheme.colorScheme.tertiaryContainer
    } else {
        MaterialTheme.colorScheme.primaryContainer
    }
    val fgColor = if (isFemale) {
        MaterialTheme.colorScheme.onTertiaryContainer
    } else {
        MaterialTheme.colorScheme.onPrimaryContainer
    }
    val borderColor = if (isFemale) {
        MaterialTheme.colorScheme.tertiary.copy(alpha = 0.24f)
    } else {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.20f)
    }

    Surface(
        color = bgColor,
        contentColor = fgColor,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier.size(46.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = initials,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            )
        }
    }
}

@Composable
private fun PatientRecordCard(
    item: ClinicPatientItem,
    isSelected: Boolean,
    onClick: () -> Unit,
    onPreviewSlip: () -> Unit,
    onPrint: () -> Unit,
    onEdit: () -> Unit,
) {
    val record = item.record
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.surface
            },
        ),
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = when {
                item.hasConflict -> MaterialTheme.colorScheme.tertiary
                isSelected -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.outlineVariant
            },
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("patient_card_${record.id}"),
    ) {
        Column(
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Identity Header with Soft Initials Avatar + Bilingual Name
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PatientAvatarBadge(
                    name = record.nameEn.ifBlank { record.nameUr },
                    gender = record.gender,
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = record.nameEn.ifBlank { record.nameUr },
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        if (item.hasConflict || item.hasPendingSync) {
                            Surface(
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                shape = RoundedCornerShape(999.dp),
                            ) {
                                Text(
                                    text = if (item.hasConflict) "Conflict" else "Pending",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                        } else {
                            Text(
                                text = "v${record.version}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    if (record.nameUr.isNotBlank() && record.nameEn.isNotBlank()) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            Text(
                                text = record.nameUr,
                                style = UrduBodyStyle,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(6.dp),
                        ) {
                            Text(
                                text = record.mrn,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                        Text(
                            text = "${record.ageYears} yrs • ${record.gender}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (record.diagnosisEn.isNotBlank() || record.diagnosisUr.isNotBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = record.diagnosisEn.ifBlank { record.diagnosisUr },
                        style = if (record.diagnosisEn.isBlank()) UrduBodyStyle else MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f))

            // Refined editorial action bar (48dp touch targets)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                FilledTonalButton(
                    onClick = onPreviewSlip,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("preview_slip_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Description,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(LocalAppStrings.current.patientSlipBtn, style = MaterialTheme.typography.labelLarge)
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = onPrint,
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.primary,
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("print_patient_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Print,
                            contentDescription = "Print prescription for ${record.nameEn}",
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(LocalAppStrings.current.printBtn)
                    }
                    IconButton(onClick = onEdit) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "Edit ${record.nameEn}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WidePatientDetailPane(
    item: ClinicPatientItem,
    onPreviewSlip: () -> Unit,
    onSharePdf: () -> Unit,
    onPrint: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val patient = item.record
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PatientAvatarBadge(
                    name = patient.nameEn.ifBlank { patient.nameUr },
                    gender = patient.gender,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Text(
                            text = patient.mrn,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(patient.nameEn, style = MaterialTheme.typography.headlineSmall)
                }
            }
            if (patient.nameUr.isNotBlank()) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Text(patient.nameUr, style = UrduTitleStyle, color = MaterialTheme.colorScheme.primary)
                }
            }
            Text(
                "${patient.ageYears} yrs • ${patient.gender} • ${patient.phone.ifBlank { "No phone" }}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text("Diagnosis: ${patient.diagnosisEn.ifBlank { "—" }}", style = MaterialTheme.typography.bodyMedium)
            if (patient.diagnosisUr.isNotBlank()) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Text(patient.diagnosisUr, style = UrduBodyStyle, modifier = Modifier.fillMaxWidth())
                }
            }
            Text("Rx: ${patient.prescriptionEn.ifBlank { "—" }}", style = MaterialTheme.typography.bodyMedium)
            if (patient.prescriptionUr.isNotBlank()) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Text(patient.prescriptionUr, style = UrduBodyStyle, modifier = Modifier.fillMaxWidth())
                }
            }
            val parsedNotes = remember(patient.notes) {
                com.example.data.model.ClinicalNotesCodec.decode(patient.notes)
            }
            val effectiveAdvice = remember(parsedNotes) {
                com.example.data.model.ClinicalNotesCodec.effectiveAdvice(parsedNotes)
            }
            if (effectiveAdvice.isNotBlank()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    text = "Advice / Referrals",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Text(effectiveAdvice, style = UrduBodyStyle, modifier = Modifier.fillMaxWidth())
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onPreviewSlip) {
                    Icon(Icons.Outlined.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("View Slip")
                }
                OutlinedButton(onClick = onSharePdf) {
                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share PDF")
                }
                OutlinedButton(onClick = onPrint) {
                    Icon(Icons.Outlined.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Print")
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onEdit) {
                    Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Edit")
                }
                OutlinedButton(onClick = onDelete) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun EmptyPatientsView(
    hasQuery: Boolean,
    onCreate: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(28.dp),
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.size(56.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.MedicalServices,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
            Text(
                text = if (hasQuery) "No matching patient records" else "No patient records yet",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = if (hasQuery) {
                    "Try clearing the filter or searching by English/Urdu name or MRN."
                } else {
                    "Tap New Patient to create a bilingual English & Urdu clinic prescription."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!hasQuery) {
                Button(onClick = onCreate) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add Patient")
                }
            }
        }
    }
}
