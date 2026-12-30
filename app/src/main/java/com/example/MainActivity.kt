package com.example

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.authStateFlow
import com.example.auth.signOutWithCleanup
import com.example.data.firebase.ClinicPreferencesStore
import com.example.data.model.AccessCheckState
import com.example.data.model.AppLanguage
import com.example.data.model.AutoLockTimeout
import com.example.data.model.SecuritySettings
import com.example.data.model.ThemeMode
import com.example.data.repository.ClinicRepository
import com.example.ui.ClinicViewModel
import com.example.ui.LocalTestClinicViewModel
import com.example.ui.OperationBillingViewModel
import com.example.ui.screens.AccessRestrictedScreen
import com.example.ui.screens.AppLockScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ClinicDashboardScreen
import com.example.ui.theme.ClinicCareTheme
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.stringsFor
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            val prefsStore = remember(context) { ClinicPreferencesStore(context) }
            val themeMode by prefsStore.themeMode.collectAsStateWithLifecycle(initialValue = ThemeMode.LIGHT)
            val appLanguage by prefsStore.appLanguage.collectAsStateWithLifecycle(initialValue = AppLanguage.EN)
            val securitySettings by prefsStore.securitySettings.collectAsStateWithLifecycle(initialValue = SecuritySettings())
            val scope = rememberCoroutineScope()
            val darkTheme = when (themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            // Dynamic screenshot & recent-apps privacy protection (FLAG_SECURE)
            DisposableEffect(securitySettings.blockScreenshots) {
                if (securitySettings.blockScreenshots) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
                onDispose {}
            }

            var isAppLocked by remember { mutableStateOf(false) }
            var lastStoppedMillis by remember { mutableLongStateOf(0L) }
            val lifecycleOwner = LocalLifecycleOwner.current

            DisposableEffect(lifecycleOwner, securitySettings) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_STOP -> {
                            lastStoppedMillis = System.currentTimeMillis()
                        }
                        Lifecycle.Event.ON_START -> {
                            if (
                                securitySettings.isConfigured &&
                                !securitySettings.lockAccountsOnly &&
                                lastStoppedMillis > 0L
                            ) {
                                val elapsed = System.currentTimeMillis() - lastStoppedMillis
                                if (elapsed >= securitySettings.autoLockTimeout.millis) {
                                    isAppLocked = true
                                }
                            }
                        }
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            ClinicCareTheme(darkTheme = darkTheme) {
                CompositionLocalProvider(LocalAppStrings provides stringsFor(appLanguage)) {
                    if (isAppLocked && securitySettings.isConfigured) {
                        AppLockScreen(
                            settings = securitySettings,
                            isAccountsUnlock = false,
                            onUnlocked = {
                                isAppLocked = false
                                lastStoppedMillis = 0L
                            },
                        )
                    } else {
                        AppContent(
                            themeMode = themeMode,
                            appLanguage = appLanguage,
                            securitySettings = securitySettings,
                            onSelectThemeMode = { mode ->
                                scope.launch { prefsStore.setThemeMode(mode) }
                            },
                            onSelectLanguage = { lang ->
                                scope.launch { prefsStore.setAppLanguage(lang) }
                            },
                            onSavePin = { pin ->
                                scope.launch { prefsStore.savePin(pin) }
                            },
                            onDisablePin = {
                                isAppLocked = false
                                scope.launch { prefsStore.disablePin() }
                            },
                            onToggleBiometric = { enabled ->
                                scope.launch { prefsStore.updateSecurityOptions(biometricEnabled = enabled) }
                            },
                            onToggleLockAccountsOnly = { enabled ->
                                scope.launch { prefsStore.updateSecurityOptions(lockAccountsOnly = enabled) }
                            },
                            onToggleBlockScreenshots = { enabled ->
                                scope.launch { prefsStore.updateSecurityOptions(blockScreenshots = enabled) }
                            },
                            onSelectAutoLockTimeout = { timeout ->
                                scope.launch { prefsStore.updateSecurityOptions(autoLockTimeout = timeout) }
                            },
                            onLockNow = {
                                if (securitySettings.isConfigured) {
                                    isAppLocked = true
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AppContent(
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
) {
    val context = LocalContext.current

    val billingViewModel: OperationBillingViewModel = viewModel(
        key = "clinic_operation_billing",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                OperationBillingViewModel(ClinicPreferencesStore(app))
            }
        },
    )

    val firebaseAuth = remember(context) {
        runCatching {
            if (FirebaseApp.getApps(context).isNotEmpty()) Firebase.auth else null
        }.getOrNull()
    }

    val currentUser by remember(firebaseAuth) {
        firebaseAuth?.authStateFlow() ?: flowOf<FirebaseUser?>(null)
    }.collectAsStateWithLifecycle(initialValue = firebaseAuth?.currentUser)

    var showLoginScreen by remember { mutableStateOf(false) }

    val user = currentUser
    if (user == null) {
        if (showLoginScreen) {
            BackHandler { showLoginScreen = false }
            AuthScreen(
                onAuthSuccess = { showLoginScreen = false },
                onContinueWithoutLogin = { showLoginScreen = false },
            )
        } else {
            LocalTestClinicContent(
                billingViewModel = billingViewModel,
                themeMode = themeMode,
                appLanguage = appLanguage,
                securitySettings = securitySettings,
                onSelectThemeMode = onSelectThemeMode,
                onSelectLanguage = onSelectLanguage,
                onSavePin = onSavePin,
                onDisablePin = onDisablePin,
                onToggleBiometric = onToggleBiometric,
                onToggleLockAccountsOnly = onToggleLockAccountsOnly,
                onToggleBlockScreenshots = onToggleBlockScreenshots,
                onSelectAutoLockTimeout = onSelectAutoLockTimeout,
                onLockNow = onLockNow,
                onOpenLogin = { showLoginScreen = true },
            )
        }
    } else {
        val uid = user.uid
        val email = user.email.orEmpty().lowercase()
        val credentialManager = remember(context) { CredentialManager.create(context) }
        key(uid) {
            AuthenticatedClinicContent(
                currentUserId = uid,
                currentUserEmail = email,
                credentialManager = credentialManager,
                billingViewModel = billingViewModel,
                themeMode = themeMode,
                appLanguage = appLanguage,
                securitySettings = securitySettings,
                onSelectThemeMode = onSelectThemeMode,
                onSelectLanguage = onSelectLanguage,
                onSavePin = onSavePin,
                onDisablePin = onDisablePin,
                onToggleBiometric = onToggleBiometric,
                onToggleLockAccountsOnly = onToggleLockAccountsOnly,
                onToggleBlockScreenshots = onToggleBlockScreenshots,
                onSelectAutoLockTimeout = onSelectAutoLockTimeout,
                onLockNow = onLockNow,
            )
        }
    }
}

@Composable
private fun LocalTestClinicContent(
    billingViewModel: OperationBillingViewModel,
    themeMode: ThemeMode,
    appLanguage: AppLanguage,
    securitySettings: SecuritySettings,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSavePin: (String) -> Unit,
    onDisablePin: () -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onToggleLockAccountsOnly: (Boolean) -> Unit,
    onToggleBlockScreenshots: (Boolean) -> Unit,
    onSelectAutoLockTimeout: (AutoLockTimeout) -> Unit,
    onLockNow: () -> Unit,
    onOpenLogin: () -> Unit,
) {
    val testViewModel: LocalTestClinicViewModel = viewModel(
        key = "local_test_clinic",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                LocalTestClinicViewModel(ClinicPreferencesStore(app))
            }
        },
    )

    ClinicDashboardScreen(
        viewModel = testViewModel,
        isDoctorAdmin = false,
        billingViewModel = billingViewModel,
        themeMode = themeMode,
        appLanguage = appLanguage,
        securitySettings = securitySettings,
        onSelectThemeMode = onSelectThemeMode,
        onSelectLanguage = onSelectLanguage,
        onSavePin = onSavePin,
        onDisablePin = onDisablePin,
        onToggleBiometric = onToggleBiometric,
        onToggleLockAccountsOnly = onToggleLockAccountsOnly,
        onToggleBlockScreenshots = onToggleBlockScreenshots,
        onSelectAutoLockTimeout = onSelectAutoLockTimeout,
        onLockNow = onLockNow,
        onOpenLogin = onOpenLogin,
        onLogoutConfirmed = {},
    )
}

@Composable
private fun AuthenticatedClinicContent(
    currentUserId: String,
    currentUserEmail: String,
    credentialManager: CredentialManager,
    billingViewModel: OperationBillingViewModel,
    themeMode: ThemeMode,
    appLanguage: AppLanguage,
    securitySettings: SecuritySettings,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSavePin: (String) -> Unit,
    onDisablePin: () -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onToggleLockAccountsOnly: (Boolean) -> Unit,
    onToggleBlockScreenshots: (Boolean) -> Unit,
    onSelectAutoLockTimeout: (AutoLockTimeout) -> Unit,
    onLockNow: () -> Unit,
) {
    val scope = rememberCoroutineScope()

    val viewModel: ClinicViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                ClinicViewModel(
                    repository = ClinicRepository(app),
                    currentUserId = currentUserId,
                    currentUserEmail = currentUserEmail,
                )
            }
        },
    )

    val accessState by viewModel.accessState.collectAsStateWithLifecycle()

    when (val access = accessState) {
        is AccessCheckState.Checking -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        is AccessCheckState.Denied -> {
            AccessRestrictedScreen(
                email = access.email,
                onLogout = {
                    signOutWithCleanup(credentialManager, scope)
                },
            )
        }
        is AccessCheckState.Error -> {
            AccessRestrictedScreen(
                email = currentUserEmail,
                errorDetail = access.message,
                onLogout = {
                    signOutWithCleanup(credentialManager, scope)
                },
            )
        }
        is AccessCheckState.Approved -> {
            ClinicDashboardScreen(
                viewModel = viewModel,
                isDoctorAdmin = access.isDoctorAdmin,
                billingViewModel = billingViewModel,
                themeMode = themeMode,
                appLanguage = appLanguage,
                securitySettings = securitySettings,
                onSelectThemeMode = onSelectThemeMode,
                onSelectLanguage = onSelectLanguage,
                onSavePin = onSavePin,
                onDisablePin = onDisablePin,
                onToggleBiometric = onToggleBiometric,
                onToggleLockAccountsOnly = onToggleLockAccountsOnly,
                onToggleBlockScreenshots = onToggleBlockScreenshots,
                onSelectAutoLockTimeout = onSelectAutoLockTimeout,
                onLockNow = onLockNow,
                onLogoutConfirmed = { clearLocalUnsynced ->
                    signOutWithCleanup(
                        credentialManager = credentialManager,
                        scope = scope,
                        beforeFirebaseSignOut = {
                            if (clearLocalUnsynced) {
                                viewModel.clearLocalUnsyncedBeforeForcedLogout()
                            }
                        },
                    )
                },
            )
        }
    }
}
