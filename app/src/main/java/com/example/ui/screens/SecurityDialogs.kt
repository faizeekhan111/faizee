package com.example.ui.screens

import android.app.Activity
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Password
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.AutoLockTimeout
import com.example.data.model.PinSecurityUtil
import com.example.data.model.SecuritySettings
import com.example.security.BiometricUnlockHelper
import com.example.ui.components.AlsClinicEmblem
import com.example.ui.components.ClinicBrandInfo
import com.example.ui.theme.LocalAppStrings
import kotlinx.coroutines.delay

@Composable
fun AppLockScreen(
    settings: SecuritySettings,
    isAccountsUnlock: Boolean = false,
    onUnlocked: () -> Unit,
    onCancel: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val strings = LocalAppStrings.current

    val biometricReady = remember(context, settings.biometricEnabled) {
        settings.biometricEnabled && BiometricUnlockHelper.isBiometricAvailable(context)
    }

    var enteredPin by remember { mutableStateOf("") }
    var failedAttempts by remember { mutableIntStateOf(0) }
    var lockoutUntilMillis by remember { mutableLongStateOf(0L) }
    var remainingSeconds by remember { mutableIntStateOf(0) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(lockoutUntilMillis) {
        if (lockoutUntilMillis <= 0L) {
            remainingSeconds = 0
            return@LaunchedEffect
        }
        while (true) {
            val leftMs = lockoutUntilMillis - System.currentTimeMillis()
            if (leftMs <= 0L) {
                remainingSeconds = 0
                lockoutUntilMillis = 0L
                failedAttempts = 0
                errorMessage = null
                break
            }
            remainingSeconds = ((leftMs + 999L) / 1000L).toInt()
            delay(300L)
        }
    }

    fun triggerBiometric() {
        if (activity == null || !biometricReady) return
        BiometricUnlockHelper.promptUnlock(
            activity = activity,
            title = if (isAccountsUnlock) strings.enterPinAccountsTitle else strings.enterPinTitle,
            subtitle = ClinicBrandInfo.CLINIC_FULL_NAME,
            negativeButtonText = "Use PIN",
            onSuccess = onUnlocked,
            onError = { msg -> errorMessage = msg },
        )
    }

    LaunchedEffect(biometricReady) {
        if (biometricReady && activity != null) {
            delay(180L)
            triggerBiometric()
        }
    }

    fun appendDigit(digit: String) {
        if (remainingSeconds > 0 || enteredPin.length >= PinSecurityUtil.PIN_LENGTH) return
        errorMessage = null
        val next = enteredPin + digit
        enteredPin = next
        if (next.length == PinSecurityUtil.PIN_LENGTH) {
            val ok = PinSecurityUtil.verifyPin(next, settings.pinSalt, settings.pinHash)
            if (ok) {
                failedAttempts = 0
                enteredPin = ""
                onUnlocked()
            } else {
                val tries = failedAttempts + 1
                failedAttempts = tries
                enteredPin = ""
                if (tries >= PinSecurityUtil.MAX_FAILED_ATTEMPTS) {
                    lockoutUntilMillis = System.currentTimeMillis() + PinSecurityUtil.LOCKOUT_DURATION_MS
                    errorMessage = "Too many wrong tries. Wait 30s."
                } else {
                    val left = PinSecurityUtil.MAX_FAILED_ATTEMPTS - tries
                    errorMessage = "Wrong PIN ($left attempts left)"
                }
            }
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxSize()
            .testTag("app_lock_screen"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    if (onCancel != null) {
                        TextButton(
                            onClick = onCancel,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("lock_cancel_button"),
                        ) {
                            Text(strings.cancel)
                        }
                    } else {
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Box(modifier = Modifier.padding(8.dp)) {
                        AlsClinicEmblem(compact = false)
                    }
                }

                Text(
                    text = if (isAccountsUnlock) strings.enterPinAccountsTitle else strings.enterPinTitle,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = ClinicBrandInfo.DOCTOR_NAME_EN,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(modifier = Modifier.height(8.dp))

                // 4 PIN Dots
                Row(
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.testTag("pin_dots_row"),
                ) {
                    repeat(PinSecurityUtil.PIN_LENGTH) { idx ->
                        val filled = idx < enteredPin.length
                        val dotColor by animateColorAsState(
                            targetValue = when {
                                remainingSeconds > 0 -> MaterialTheme.colorScheme.error
                                filled -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.outlineVariant
                            },
                            label = "pin_dot_$idx",
                        )
                        Box(
                            modifier = Modifier
                                .size(if (filled) 18.dp else 15.dp)
                                .clip(CircleShape)
                                .background(dotColor),
                        )
                    }
                }

                Box(
                    modifier = Modifier.heightIn(min = 24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (remainingSeconds > 0) {
                        Text(
                            text = "Locked — try again in ${remainingSeconds}s",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.testTag("pin_lockout_text"),
                        )
                    } else if (errorMessage != null) {
                        Text(
                            text = errorMessage.orEmpty(),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.testTag("pin_error_text"),
                        )
                    }
                }
            }

            // Tactile Numeric Keypad
            Column(
                modifier = Modifier
                    .widthIn(max = 310.dp)
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val rows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9"),
                )
                rows.forEach { rowDigits ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        rowDigits.forEach { digit ->
                            PinKeypadDigitButton(
                                digit = digit,
                                enabled = remainingSeconds == 0,
                                onClick = { appendDigit(digit) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("pin_key_$digit"),
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (biometricReady) {
                        Surface(
                            onClick = { triggerBiometric() },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .weight(1f)
                                .height(64.dp)
                                .testTag("pin_biometric_button"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.Fingerprint,
                                    contentDescription = "Unlock with fingerprint",
                                    modifier = Modifier.size(30.dp),
                                )
                            }
                        }
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }

                    PinKeypadDigitButton(
                        digit = "0",
                        enabled = remainingSeconds == 0,
                        onClick = { appendDigit("0") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pin_key_0"),
                    )

                    Surface(
                        onClick = {
                            if (enteredPin.isNotEmpty()) {
                                enteredPin = enteredPin.dropLast(1)
                            }
                        },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .weight(1f)
                            .height(64.dp)
                            .testTag("pin_key_backspace"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.Backspace,
                                contentDescription = "Delete digit",
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PinKeypadDigitButton(
    digit: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 1.dp,
        modifier = modifier.height(58.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = digit,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 24.sp,
                ),
                color = if (enabled) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}

private enum class PinFlowStep {
    NONE,
    VERIFY_FOR_CHANGE,
    VERIFY_FOR_DISABLE,
    ENTER_NEW,
    CONFIRM_NEW,
}

@Composable
fun SecuritySettingsDialog(
    settings: SecuritySettings,
    onSavePin: (String) -> Unit,
    onDisablePin: () -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onToggleLockAccountsOnly: (Boolean) -> Unit,
    onToggleBlockScreenshots: (Boolean) -> Unit,
    onSelectAutoLockTimeout: (AutoLockTimeout) -> Unit,
    onLockNow: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val biometricSupported = remember(context) { BiometricUnlockHelper.isBiometricAvailable(context) }

    var pinFlowStep by remember { mutableStateOf(PinFlowStep.NONE) }
    var draftFirstPin by remember { mutableStateOf("") }
    var flowInput by remember { mutableStateOf("") }
    var flowMessage by remember { mutableStateOf<String?>(null) }
    var flowIsError by remember { mutableStateOf(false) }

    fun resetPinFlow() {
        pinFlowStep = PinFlowStep.NONE
        draftFirstPin = ""
        flowInput = ""
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            tonalElevation = 2.dp,
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .padding(16.dp)
                .testTag("security_settings_dialog"),
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        color = if (settings.isConfigured) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.size(46.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (settings.isConfigured) {
                                    Icons.Outlined.VerifiedUser
                                } else {
                                    Icons.Outlined.Shield
                                },
                                contentDescription = null,
                                tint = if (settings.isConfigured) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.securityTitle,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = strings.securitySubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // Inline PIN setup/change/disable panel OR main security controls
                if (pinFlowStep != PinFlowStep.NONE) {
                    val stepTitle = when (pinFlowStep) {
                        PinFlowStep.VERIFY_FOR_CHANGE -> "Enter Current PIN"
                        PinFlowStep.VERIFY_FOR_DISABLE -> "Enter PIN to Turn Off"
                        PinFlowStep.ENTER_NEW -> "Enter New 4-Digit PIN"
                        PinFlowStep.CONFIRM_NEW -> "Confirm New 4-Digit PIN"
                        PinFlowStep.NONE -> ""
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.background,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = stepTitle,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.primary,
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                repeat(PinSecurityUtil.PIN_LENGTH) { idx ->
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (idx < flowInput.length) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.outlineVariant
                                                }
                                            ),
                                    )
                                }
                            }

                            if (flowMessage != null) {
                                Text(
                                    text = flowMessage.orEmpty(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (flowIsError) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.secondary
                                    },
                                )
                            }

                            val digitsRows = listOf(
                                listOf("1", "2", "3"),
                                listOf("4", "5", "6"),
                                listOf("7", "8", "9"),
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                digitsRows.forEach { row ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        row.forEach { d ->
                                            MiniPinKey(
                                                label = d,
                                                onClick = {
                                                    if (flowInput.length < 4) {
                                                        flowMessage = null
                                                        val next = flowInput + d
                                                        flowInput = next
                                                        if (next.length == 4) {
                                                            when (pinFlowStep) {
                                                                PinFlowStep.VERIFY_FOR_CHANGE -> {
                                                                    if (PinSecurityUtil.verifyPin(next, settings.pinSalt, settings.pinHash)) {
                                                                        flowInput = ""
                                                                        pinFlowStep = PinFlowStep.ENTER_NEW
                                                                    } else {
                                                                        flowInput = ""
                                                                        flowIsError = true
                                                                        flowMessage = "Wrong current PIN"
                                                                    }
                                                                }
                                                                PinFlowStep.VERIFY_FOR_DISABLE -> {
                                                                    if (PinSecurityUtil.verifyPin(next, settings.pinSalt, settings.pinHash)) {
                                                                        onDisablePin()
                                                                        flowIsError = false
                                                                        flowMessage = "PIN lock turned off"
                                                                        resetPinFlow()
                                                                    } else {
                                                                        flowInput = ""
                                                                        flowIsError = true
                                                                        flowMessage = "Wrong current PIN"
                                                                    }
                                                                }
                                                                PinFlowStep.ENTER_NEW -> {
                                                                    draftFirstPin = next
                                                                    flowInput = ""
                                                                    pinFlowStep = PinFlowStep.CONFIRM_NEW
                                                                }
                                                                PinFlowStep.CONFIRM_NEW -> {
                                                                    if (next == draftFirstPin) {
                                                                        onSavePin(next)
                                                                        flowIsError = false
                                                                        flowMessage = "4-digit PIN saved!"
                                                                        resetPinFlow()
                                                                    } else {
                                                                        draftFirstPin = ""
                                                                        flowInput = ""
                                                                        flowIsError = true
                                                                        flowMessage = "PINs did not match. Try again."
                                                                        pinFlowStep = PinFlowStep.ENTER_NEW
                                                                    }
                                                                }
                                                                PinFlowStep.NONE -> Unit
                                                            }
                                                        }
                                                    }
                                                },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("setup_pin_key_$d"),
                                            )
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    TextButton(
                                        onClick = {
                                            flowMessage = null
                                            resetPinFlow()
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp),
                                    ) {
                                        Text(strings.cancel)
                                    }
                                    MiniPinKey(
                                        label = "0",
                                        onClick = {
                                            if (flowInput.length < 4) {
                                                flowMessage = null
                                                val next = flowInput + "0"
                                                flowInput = next
                                                if (next.length == 4) {
                                                    when (pinFlowStep) {
                                                        PinFlowStep.VERIFY_FOR_CHANGE -> {
                                                            if (PinSecurityUtil.verifyPin(next, settings.pinSalt, settings.pinHash)) {
                                                                flowInput = ""
                                                                pinFlowStep = PinFlowStep.ENTER_NEW
                                                            } else {
                                                                flowInput = ""
                                                                flowIsError = true
                                                                flowMessage = "Wrong current PIN"
                                                            }
                                                        }
                                                        PinFlowStep.VERIFY_FOR_DISABLE -> {
                                                            if (PinSecurityUtil.verifyPin(next, settings.pinSalt, settings.pinHash)) {
                                                                onDisablePin()
                                                                flowIsError = false
                                                                flowMessage = "PIN lock turned off"
                                                                resetPinFlow()
                                                            } else {
                                                                flowInput = ""
                                                                flowIsError = true
                                                                flowMessage = "Wrong current PIN"
                                                            }
                                                        }
                                                        PinFlowStep.ENTER_NEW -> {
                                                            draftFirstPin = next
                                                            flowInput = ""
                                                            pinFlowStep = PinFlowStep.CONFIRM_NEW
                                                        }
                                                        PinFlowStep.CONFIRM_NEW -> {
                                                            if (next == draftFirstPin) {
                                                                onSavePin(next)
                                                                flowIsError = false
                                                                flowMessage = "4-digit PIN saved!"
                                                                resetPinFlow()
                                                            } else {
                                                                draftFirstPin = ""
                                                                flowInput = ""
                                                                flowIsError = true
                                                                flowMessage = "PINs did not match. Try again."
                                                                pinFlowStep = PinFlowStep.ENTER_NEW
                                                            }
                                                        }
                                                        PinFlowStep.NONE -> Unit
                                                    }
                                                }
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("setup_pin_key_0"),
                                    )
                                    Surface(
                                        onClick = { if (flowInput.isNotEmpty()) flowInput = flowInput.dropLast(1) },
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Outlined.Backspace,
                                                contentDescription = "Delete",
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    if (flowMessage != null) {
                        Surface(
                            color = if (flowIsError) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                MaterialTheme.colorScheme.secondaryContainer
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = flowMessage.orEmpty(),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (flowIsError) {
                                    MaterialTheme.colorScheme.onErrorContainer
                                } else {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                },
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }

                    // PIN Status & Actions Card
                    Surface(
                        color = if (settings.isConfigured) {
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        },
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = if (settings.isConfigured) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                                    contentDescription = null,
                                    tint = if (settings.isConfigured) {
                                        MaterialTheme.colorScheme.secondary
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = strings.pinLockLabel,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    )
                                    Text(
                                        text = if (settings.isConfigured) {
                                            strings.pinEnabledSubtitle
                                        } else {
                                            strings.pinDisabledSubtitle
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            if (!settings.isConfigured) {
                                Button(
                                    onClick = {
                                        flowMessage = null
                                        draftFirstPin = ""
                                        flowInput = ""
                                        pinFlowStep = PinFlowStep.ENTER_NEW
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("set_pin_button"),
                                ) {
                                    Icon(Icons.Outlined.Password, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(strings.setPinBtn)
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            flowMessage = null
                                            flowInput = ""
                                            pinFlowStep = PinFlowStep.VERIFY_FOR_CHANGE
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("change_pin_button"),
                                    ) {
                                        Text(strings.changePinBtn, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            flowMessage = null
                                            flowInput = ""
                                            pinFlowStep = PinFlowStep.VERIFY_FOR_DISABLE
                                        },
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = MaterialTheme.colorScheme.error,
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("disable_pin_button"),
                                    ) {
                                        Text(strings.removePinBtn, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    SecuritySwitchRow(
                        icon = Icons.Outlined.Fingerprint,
                        title = strings.biometricLabel,
                        subtitle = if (biometricSupported) {
                            strings.biometricSubtitle
                        } else {
                            "No fingerprint/face enrolled on this device"
                        },
                        checked = settings.biometricEnabled && biometricSupported,
                        enabled = biometricSupported && settings.isConfigured,
                        onCheckedChange = onToggleBiometric,
                        testTag = "biometric_switch",
                    )

                    SecuritySwitchRow(
                        icon = Icons.Outlined.Security,
                        title = strings.lockAccountsOnlyLabel,
                        subtitle = strings.lockAccountsOnlySubtitle,
                        checked = settings.lockAccountsOnly,
                        enabled = settings.isConfigured,
                        onCheckedChange = onToggleLockAccountsOnly,
                        testTag = "lock_accounts_only_switch",
                    )

                    SecuritySwitchRow(
                        icon = Icons.Outlined.PrivacyTip,
                        title = strings.blockScreenshotsLabel,
                        subtitle = strings.blockScreenshotsSubtitle,
                        checked = settings.blockScreenshots,
                        enabled = true,
                        onCheckedChange = onToggleBlockScreenshots,
                        testTag = "block_screenshots_switch",
                    )

                    // Auto-lock timer chips
                    if (settings.isConfigured && !settings.lockAccountsOnly) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Timer,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = strings.autoLockLabel,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                AutoLockTimeout.entries.forEach { timeout ->
                                    val selected = settings.autoLockTimeout == timeout
                                    val label = when (timeout) {
                                        AutoLockTimeout.IMMEDIATE -> strings.autoLockImmediate
                                        AutoLockTimeout.ONE_MINUTE -> strings.autoLock1Min
                                        AutoLockTimeout.FIVE_MINUTES -> strings.autoLock5Min
                                    }
                                    Surface(
                                        onClick = { onSelectAutoLockTimeout(timeout) },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.background
                                        },
                                        border = BorderStroke(
                                            width = if (selected) 1.5.dp else 1.dp,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.outlineVariant
                                            },
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("autolock_${timeout.key.lowercase()}"),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                ),
                                                color = if (selected) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface
                                                },
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (settings.isConfigured) {
                            OutlinedButton(
                                onClick = {
                                    onDismiss()
                                    onLockNow()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("lock_app_now_button"),
                            ) {
                                Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.lockNowBtn, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Button(
                            onClick = onDismiss,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("close_security_dialog_button"),
                        ) {
                            Text(strings.done)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniPinKey(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.height(48.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun SecuritySwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
        )
    }
}
