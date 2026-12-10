package com.nispax.lockd.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.graphics.drawable.toBitmap
import com.nispax.lockd.BuildConfig
import com.nispax.lockd.LockdViewModel
import com.nispax.lockd.MainUiState
import com.nispax.lockd.data.LaunchableApp
import com.nispax.lockd.data.RelockTimeouts
import com.nispax.lockd.ui.background.VelvetHazeBackground

@Composable
fun MainScreen(
    viewModel: LockdViewModel,
    onOpenMonitoringSettings: () -> Unit,
    onProtectionChanged: (Boolean) -> Unit,
    onRevokeConsent: () -> Unit,
    recoveryAlarmAccessGranted: Boolean,
    onOpenRecoveryAlarmSettings: () -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showingSettings by rememberSaveable { mutableStateOf(false) }
    Surface(Modifier.fillMaxSize(), color = Color(0xFF08090B)) {
        Box(Modifier.fillMaxSize()) {
            VelvetHazeBackground(Modifier.fillMaxSize())
            Box(
                Modifier.fillMaxSize().background(
                    if (state.settings.hasPin) Color(0x9908090B) else Color(0xC908090B)
                )
            )
            Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding()) {
                if (!state.settings.hasPin) {
                    PinSetupScreen(onCreatePin = viewModel::setPin)
                } else if (showingSettings) {
                    SettingsScreen(
                        relockTimeoutMillis = state.settings.relockTimeoutMillis,
                        onBack = { showingSettings = false },
                        onTimeoutSelected = viewModel::setRelockTimeout
                    )
                } else {
                    AppProtectionScreen(
                        state = state,
                        onAcceptDisclosure = viewModel::acceptDisclosure,
                        onSetLocked = viewModel::setLocked,
                        onSetProtection = onProtectionChanged,
                        onRevokeConsent = onRevokeConsent,
                        recoveryAlarmAccessGranted = recoveryAlarmAccessGranted,
                        onOpenRecoveryAlarmSettings = onOpenRecoveryAlarmSettings,
                        onOpenMonitoringSettings = onOpenMonitoringSettings,
                        onOpenSettings = { showingSettings = true }
                    )
                }
            }
        }
    }
}

@Composable
private fun PinSetupScreen(onCreatePin: (String) -> Unit) {
    var pin by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val pinFieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = Color.White,
        unfocusedTextColor = Color.White,
        focusedContainerColor = Color(0xEE121317),
        unfocusedContainerColor = Color(0xEE121317),
        focusedLabelColor = Color(0xFFE6E6EB),
        unfocusedLabelColor = Color(0xFFBFC0C8),
        focusedBorderColor = Color(0xFFE1E1E7),
        unfocusedBorderColor = Color(0xFF85868F),
        cursorColor = Color.White
    )
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp),
        verticalArrangement = Arrangement.Center
    ) {
        BrandMark()
        Spacer(Modifier.height(34.dp))
        Text(
            "Set your Lockd PIN",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold,
            color = Color(0xFFF7F7F8)
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "This is separate from your phone’s screen-lock PIN.",
            color = Color(0xFFE0E0E5)
        )
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(
            value = pin,
            onValueChange = { pin = it.filter { char -> char in '0'..'9' }.take(12); error = null },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("New PIN") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            colors = pinFieldColors,
            shape = RoundedCornerShape(14.dp)
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = confirmation,
            onValueChange = { confirmation = it.filter { char -> char in '0'..'9' }.take(12); error = null },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Confirm PIN") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            colors = pinFieldColors,
            shape = RoundedCornerShape(14.dp)
        )
        error?.let { Text(it, color = Color(0xFFFF9A9A), modifier = Modifier.padding(top = 10.dp)) }
        Spacer(Modifier.height(22.dp))
        Button(
            onClick = {
                when {
                    pin.length !in 4..12 -> error = "Choose a PIN between 4 and 12 digits."
                    pin != confirmation -> error = "The PINs do not match."
                    else -> onCreatePin(pin)
                }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            shape = RoundedCornerShape(14.dp)
        ) { Text("Create PIN") }
        Spacer(Modifier.height(12.dp))
        Text(
            "Your PIN is stored as a salted PBKDF2 verifier, not as readable text.",
            color = Color(0xFFBFC0C8),
            fontSize = 12.sp
        )
    }
}

@Composable
private fun AppProtectionScreen(
    state: MainUiState,
    onAcceptDisclosure: () -> Unit,
    onSetLocked: (String, Boolean) -> Unit,
    onSetProtection: (Boolean) -> Unit,
    onRevokeConsent: () -> Unit,
    recoveryAlarmAccessGranted: Boolean,
    onOpenRecoveryAlarmSettings: () -> Unit,
    onOpenMonitoringSettings: () -> Unit,
    onOpenSettings: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    var disclosureChecked by remember(state.settings.disclosureAccepted) { mutableStateOf(state.settings.disclosureAccepted) }
    val usageBackend = BuildConfig.USAGE_ACCESS_BACKEND
    val canConfigure = state.settings.hasPin && state.settings.disclosureAccepted && state.monitoringAccessEnabled
    val protectedApps = remember(state.apps, state.settings.lockedPackages) {
        state.apps.filter { it.packageName in state.settings.lockedPackages }
    }
    val availableApps = remember(state.apps, state.settings.lockedPackages, search) {
        state.apps.asSequence()
            .filterNot { it.packageName in state.settings.lockedPackages }
            .filter {
                search.isBlank() ||
                    it.label.contains(search, ignoreCase = true) ||
                    it.packageName.contains(search, ignoreCase = true)
            }
            .toList()
    }

    val monitorTitle = if (usageBackend) "Usage Access monitoring" else "Accessibility access"
    val monitorDisclosure = if (usageBackend) {
        "Lockd uses Usage Access to read recent app-activity events and identify the package name of the app in the foreground. It uses Display over other apps to place the Lockd PIN shield above apps you choose. It does not read screen text, notification content, or passwords entered into other apps. The only secret it processes is the Lockd PIN you enter into Lockd’s own shield, which is verified locally. Lockd runs a foreground service while protection is enabled; Android shows its active-service status, and a notification is shown when your notification settings allow it."
    } else {
        "Lockd uses Android’s AccessibilityService only to detect the package name of the app that comes to the foreground, so it can show a lock screen for apps you select. It does not read screen text, inspect window content, collect passwords, or send this information off your device."
    }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 28.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("LOCKD", fontSize = 12.sp, letterSpacing = 3.sp, color = Color(0xFFF2F2F4))
                    Text("Your apps. Your privacy.", fontSize = 25.sp, fontWeight = FontWeight.SemiBold)
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        Icons.Outlined.Settings,
                        contentDescription = "Settings",
                        tint = Color(0xFFE7E7EA)
                    )
                }
                Image(
                    painter = painterResource(com.nispax.lockd.R.drawable.lockd_logo),
                    contentDescription = "Lockd logo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(52.dp).clip(CircleShape).background(Color.Black)
                )
            }
            Spacer(Modifier.height(20.dp))
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF141519)), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.fillMaxWidth().padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Protection", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Switch(
                            checked = state.settings.protectionEnabled,
                            onCheckedChange = onSetProtection,
                            enabled = state.monitoringAccessEnabled
                        )
                    }
                    Text(
                        when {
                            !state.settings.disclosureAccepted -> "Review and enable app monitoring to get started."
                            !state.monitoringAccessEnabled -> if (usageBackend) {
                                "Usage Access and Display over other apps must both be granted."
                            } else {
                                "Accessibility access is off. Protection is inactive."
                            }
                            !state.settings.protectionEnabled -> "Protection is paused."
                            else -> "Lockd is monitoring app switches locally."
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            if (state.settings.disclosureAccepted && state.monitoringAccessEnabled) {
                Surface(
                    color = Color(0xE614151A),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (usageBackend) "Usage and overlay access are active" else "Accessibility access is active",
                            color = Color(0xFFE7E7EC),
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f)
                        )
                        androidx.compose.material3.TextButton(onClick = onOpenMonitoringSettings) { Text("Manage") }
                        androidx.compose.material3.TextButton(onClick = onRevokeConsent) { Text("Revoke consent") }
                    }
                }
            }
            if (usageBackend && state.settings.disclosureAccepted &&
                state.settings.protectionEnabled && state.monitoringAccessEnabled
            ) {
                Spacer(Modifier.height(10.dp))
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF17181D)),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Delayed recovery", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text(
                                if (recoveryAlarmAccessGranted) {
                                    "A scheduled check can restore monitoring about 5 minutes after Android stops Lockd."
                                } else {
                                    "Allow Alarms & reminders to enable the five-minute recovery check."
                                },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp
                            )
                        }
                        if (!recoveryAlarmAccessGranted) {
                            androidx.compose.material3.TextButton(onClick = onOpenRecoveryAlarmSettings) {
                                Text("Enable")
                            }
                        } else {
                            Icon(
                                Icons.Outlined.Lock,
                                contentDescription = "Delayed recovery enabled",
                                tint = Color(0xFFBFC0C8),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
            if (!state.settings.disclosureAccepted || !state.monitoringAccessEnabled) {
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF191A1F)), shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.fillMaxWidth().padding(18.dp)) {
                        Text(monitorTitle, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(8.dp))
                        Text(monitorDisclosure, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (usageBackend) {
                            Spacer(Modifier.height(12.dp))
                            Text(
                                "Usage access: " + if (state.usageAccessEnabled) "Granted" else "Not granted",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp
                            )
                            Text(
                                "Display over other apps: " + if (state.overlayPermissionEnabled) "Granted" else "Not granted",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp)) {
                            Checkbox(checked = disclosureChecked, onCheckedChange = { disclosureChecked = it })
                            Text("I understand and agree to this use.", fontSize = 13.sp)
                        }
                        Button(
                            onClick = {
                                if (disclosureChecked) {
                                    if (!state.settings.disclosureAccepted) onAcceptDisclosure()
                                    onOpenMonitoringSettings()
                                } else {
                                    onRevokeConsent()
                                }
                            },
                            enabled = state.settings.disclosureAccepted || disclosureChecked,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Text(
                                when {
                                    !state.settings.disclosureAccepted -> "Agree & continue"
                                    usageBackend -> "Continue permission setup"
                                    disclosureChecked -> "Open Android settings"
                                    else -> "Revoke consent"
                                }
                            )
                        }
                    }
                }
            }
        }

        if (state.settings.disclosureAccepted && state.monitoringAccessEnabled) {
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = 8.dp)
            ) {
                item(key = "protected_apps_header") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Protected apps", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                        Text("${protectedApps.size} protected", color = Color(0xFFF2F2F4), fontSize = 12.sp)
                    }
                    Text("Manage apps that currently require your Lockd PIN.", color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
                }
                if (state.loadingApps) {
                    item(key = "protected_apps_loading") {
                        Text("Loading apps…", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 16.dp))
                    }
                } else if (protectedApps.isEmpty()) {
                    item(key = "protected_apps_empty") {
                        Text("No protected apps yet. Add apps from the list below.", color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp))
                    }
                } else {
                    items(protectedApps, key = LaunchableApp::packageName) { app ->
                        AppRow(app, locked = true, enabled = canConfigure, onSetLocked = onSetLocked)
                    }
                }
                item(key = "available_apps_header") {
                    Spacer(Modifier.height(18.dp))
                    Text("Add apps", style = MaterialTheme.typography.titleLarge)
                    Text("Choose installed apps to protect.", color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
                }
                item(key = "app_search") {
                    OutlinedTextField(value = search, onValueChange = { search = it }, modifier = Modifier.fillMaxWidth(),
                        singleLine = true, placeholder = { Text("Search installed apps") },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color(0xFFF2F2F4), unfocusedTextColor = Color(0xFFF2F2F4),
                            focusedContainerColor = Color(0xEE121317), unfocusedContainerColor = Color(0xEE121317),
                            focusedPlaceholderColor = Color(0xFFBFC0C8), unfocusedPlaceholderColor = Color(0xFFBFC0C8),
                            focusedLeadingIconColor = Color(0xFFD9DAE0), unfocusedLeadingIconColor = Color(0xFFD9DAE0),
                            focusedBorderColor = Color(0xFFE1E1E7), unfocusedBorderColor = Color(0xFF8C8D96),
                            cursorColor = Color.White
                        ), shape = RoundedCornerShape(14.dp))
                }
                if (state.loadingApps) {
                    item(key = "available_apps_loading") {
                        Text("Loading installed apps…", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 16.dp))
                    }
                } else if (availableApps.isEmpty()) {
                    item(key = "available_apps_empty") {
                        Text(if (search.isBlank()) "All available apps are already protected." else "No unprotected apps match your search.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 16.dp))
                    }
                } else {
                    items(availableApps, key = LaunchableApp::packageName) { app ->
                        AppRow(app, locked = false, enabled = canConfigure, onSetLocked = onSetLocked)
                    }
                }
                item(key = "list_bottom_space") { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}

@Composable
private fun SettingsScreen(
    relockTimeoutMillis: Long,
    onBack: () -> Unit,
    onTimeoutSelected: (Long) -> Unit
) {
    val options = listOf(
        RelockTimeouts.IMMEDIATELY to "Immediately",
        RelockTimeouts.FIFTEEN_SECONDS to "15 seconds",
        RelockTimeouts.THIRTY_SECONDS to "30 seconds",
        RelockTimeouts.DEFAULT_MILLIS to "1 minute",
        RelockTimeouts.TWO_MINUTES to "2 minutes",
        RelockTimeouts.FIVE_MINUTES to "5 minutes",
        RelockTimeouts.TEN_MINUTES to "10 minutes"
    )

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 24.dp)
    ) {
        androidx.compose.material3.TextButton(onClick = onBack) {
            Text("← Back")
        }
        Spacer(Modifier.height(8.dp))
        Text("Settings", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Text(
            "Control how quickly protected apps ask for authentication again.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(24.dp))

        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF141519)),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Text("Re-lock after leaving an app", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Choose how long an app stays temporarily unlocked after you switch away from it.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(14.dp))
                options.forEach { (millis, label) ->
                    val recommended = millis == RelockTimeouts.DEFAULT_MILLIS
                    Row(
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onTimeoutSelected(millis) }
                            .padding(horizontal = 4.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = relockTimeoutMillis == millis,
                            onClick = { onTimeoutSelected(millis) }
                        )
                        Text(label, modifier = Modifier.weight(1f), fontWeight = if (recommended) FontWeight.SemiBold else FontWeight.Normal)
                        if (recommended) {
                            Text("RECOMMENDED", color = Color(0xFF62D7DE), fontSize = 10.sp, letterSpacing = 0.7.sp)
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF141519)),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Text("How it works", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Text(
                    "The timer starts only after you leave a protected app. Lockd will not interrupt an app while it remains in the foreground. Return before the selected time and it stays unlocked; return after it expires and Lockd asks for your PIN or biometric.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "For safety, turning the screen off or restarting the phone ends any pending grace period.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp
                )
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun AppRow(
    app: LaunchableApp,
    locked: Boolean,
    enabled: Boolean,
    onSetLocked: (String, Boolean) -> Unit
) {
    val appIcon = remember(app.packageName, app.icon) {
        app.icon.toBitmap(width = 96, height = 96).asImageBitmap()
    }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 5.dp).background(Color(0xFF121317), RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            bitmap = appIcon,
            contentDescription = "${app.label} icon",
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(38.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(app.label, fontWeight = FontWeight.Medium, maxLines = 1)
            Text(app.packageName, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, maxLines = 1)
        }
        Icon(if (locked) Icons.Outlined.Lock else Icons.Outlined.LockOpen, contentDescription = null,
            tint = if (locked) Color(0xFFE7E7EA) else Color(0xFF777880), modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Switch(checked = locked, onCheckedChange = { onSetLocked(app.packageName, it) }, enabled = enabled)
    }
}

@Composable
private fun BrandMark() {
    Image(
        painter = painterResource(com.nispax.lockd.R.drawable.lockd_logo),
        contentDescription = "Lockd logo",
        contentScale = ContentScale.Fit,
        modifier = Modifier.size(72.dp).clip(CircleShape).background(Color.Black)
    )
}
