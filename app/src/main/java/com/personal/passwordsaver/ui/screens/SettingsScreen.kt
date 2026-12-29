package com.personal.passwordsaver.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.personal.passwordsaver.MainActivity
import com.personal.passwordsaver.data.backup.RestoreMode
import com.personal.passwordsaver.ui.viewmodel.BackupRestoreUiState
import com.personal.passwordsaver.ui.viewmodel.BackupRestoreViewModel
import com.personal.passwordsaver.ui.viewmodel.PinViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    pinViewModel: PinViewModel,
    onNavigateToLock: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val backupViewModel = remember { BackupRestoreViewModel(context) }
    val backupUiState by backupViewModel.uiState.collectAsState()

    val hasPin = pinViewModel.hasPin()
    val hasRecovery = pinViewModel.hasRecoveryCode()
    val autoLockTimeout by pinViewModel.autoLockTimeoutMinutes.collectAsState()

    var showCreatePinDialog by remember { mutableStateOf(false) }
    var showChangePinDialog by remember { mutableStateOf(false) }
    var showTurnOffLockDialog by remember { mutableStateOf(false) }
    var showRecoveryDialogPinCheck by remember { mutableStateOf(false) }
    var showBackupSecretDialog by remember { mutableStateOf(false) }
    var showRestoreSecretDialog by remember { mutableStateOf(false) }
    var showRestoreModeDialog by remember { mutableStateOf(false) }

    var pendingRecoveryCode by remember { mutableStateOf<String?>(null) }
    var activePinForRecovery by remember { mutableStateOf("") }
    var pendingBackupSecret by remember { mutableStateOf<String?>(null) }
    var pendingRestoreUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var restoreSecretInput by remember { mutableStateOf("") }
    var isWorking by remember { mutableStateOf(false) }

    val createBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null && pendingBackupSecret != null) {
            backupViewModel.exportVault(uri, pendingBackupSecret!!)
            pendingBackupSecret = null
        }
    }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingRestoreUri = uri
            showRestoreSecretDialog = true
        }
    }

    when (val state = backupUiState) {
        is BackupRestoreUiState.Success -> {
            Toast.makeText(context, state.message, Toast.LENGTH_LONG).show()
            backupViewModel.resetState()
        }
        is BackupRestoreUiState.Error -> {
            Toast.makeText(context, state.message, Toast.LENGTH_LONG).show()
            backupViewModel.resetState()
        }
        is BackupRestoreUiState.Working -> {
            // loading handled by isWorking or spinner
        }
        else -> {}
    }

    if (pendingRecoveryCode != null) {
        RecoveryCodeScreen(
            recoveryCode = pendingRecoveryCode!!,
            onConfirmed = {
                scope.launch {
                    isWorking = true
                    pinViewModel.createOrUpdateRecoveryCode(activePinForRecovery, pendingRecoveryCode!!)
                    isWorking = false
                    pendingRecoveryCode = null
                    activePinForRecovery = ""
                    Toast.makeText(context, "Recovery code activated successfully", Toast.LENGTH_SHORT).show()
                }
            }
        )
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Settings") })
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Security Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(text = "Security & PIN", style = MaterialTheme.typography.titleLarge)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = if (hasPin) "PIN protection is enabled (8+ digits)." else "No PIN set. Your vault is currently unlocked.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(modifier = Modifier.height(16.dp))

                        if (!hasPin) {
                            Button(
                                onClick = { showCreatePinDialog = true },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Create PIN")
                            }
                        } else {
                            Button(
                                onClick = { showChangePinDialog = true },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Change PIN")
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            OutlinedButton(
                                onClick = { showRecoveryDialogPinCheck = true },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(if (hasRecovery) "Generate New Recovery Code" else "Create Recovery Code")
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            OutlinedButton(
                                onClick = { showTurnOffLockDialog = true },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Turn off app lock")
                            }
                        }
                    }
                }

                // Backup & Restore Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(text = "Backup & Restore", style = MaterialTheme.typography.titleLarge)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Export an encrypted backup file or restore from a previous backup.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(modifier = Modifier.height(16.dp))

                        Button(
                            onClick = { showBackupSecretDialog = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Backup Vault")
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedButton(
                            onClick = {
                                (context as? MainActivity)?.isFilePickerActive = true
                                restoreBackupLauncher.launch(arrayOf("text/plain", "application/octet-stream", "*/*"))
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Restore Vault")
                        }
                    }
                }

                // Auto-lock Timeout Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(text = "Auto-Lock Timeout", style = MaterialTheme.typography.titleLarge)
                        Spacer(modifier = Modifier.height(8.dp))

                        val timeouts = listOf(
                            0 to "Immediately",
                            30 to "30 seconds",
                            1 to "1 minute",
                            5 to "5 minutes"
                        )

                        timeouts.forEach { (minutes, label) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .selectable(
                                        selected = autoLockTimeout == minutes,
                                        onClick = {
                                            pinViewModel.setAutoLockTimeout(minutes)
                                            Toast.makeText(context, "Auto-lock set to $label", Toast.LENGTH_SHORT).show()
                                        }
                                    )
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = autoLockTimeout == minutes,
                                    onClick = {
                                        pinViewModel.setAutoLockTimeout(minutes)
                                        Toast.makeText(context, "Auto-lock set to $label", Toast.LENGTH_SHORT).show()
                                    }
                                )
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier.padding(start = 8.dp)
                                )
                            }
                        }
                    }
                }

                // App Info Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(text = "About PassVault", style = MaterialTheme.typography.titleLarge)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(text = "Fully offline, zero analytics, zero internet access.", style = MaterialTheme.typography.bodyMedium)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Developed by Adam Maulana Hakim",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            if (isWorking || backupUiState is BackupRestoreUiState.Working) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }
        }
    }

    // Backup Secret Dialog
    if (showBackupSecretDialog) {
        var secret1 by remember { mutableStateOf("") }
        var secret2 by remember { mutableStateOf("") }
        var recoveryCodeInput by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showBackupSecretDialog = false },
            title = { Text("Backup Vault Encryption") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (hasPin) {
                        Text("Enter your current PIN to secure this backup file:")
                        OutlinedTextField(
                            value = secret1,
                            onValueChange = { secret1 = it.filter { c -> c.isDigit() } },
                            label = { Text("Current PIN") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Text("App lock is off. Create a backup PIN (min 8 digits) to secure this file:")
                        OutlinedTextField(
                            value = secret1,
                            onValueChange = { secret1 = it.filter { c -> c.isDigit() } },
                            label = { Text("Backup PIN") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = secret2,
                            onValueChange = { secret2 = it.filter { c -> c.isDigit() } },
                            label = { Text("Confirm Backup PIN") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Optional: You can also use your Recovery Code instead of PIN:")
                    OutlinedTextField(
                        value = recoveryCodeInput,
                        onValueChange = { recoveryCodeInput = it.uppercase() },
                        label = { Text("Recovery Code (Optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (error != null) {
                        Text(text = error!!, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val secretToUse = if (recoveryCodeInput.isNotBlank()) {
                            recoveryCodeInput.trim()
                        } else {
                            secret1
                        }

                        if (recoveryCodeInput.isBlank()) {
                            if (hasPin) {
                                scope.launch {
                                    isWorking = true
                                    val isValid = pinViewModel.verifyCurrentPin(secret1)
                                    isWorking = false
                                    if (!isValid) {
                                        error = "Incorrect PIN"
                                    } else {
                                        showBackupSecretDialog = false
                                        pendingBackupSecret = secret1
                                        (context as? MainActivity)?.isFilePickerActive = true
                                        createBackupLauncher.launch("passwords_backup.txt")
                                    }
                                }
                                return@TextButton
                            } else {
                                if (secret1.length < 8) {
                                    error = "Backup PIN must be at least 8 digits"
                                    return@TextButton
                                }
                                if (secret1 != secret2) {
                                    error = "Backup PINs do not match"
                                    return@TextButton
                                }
                            }
                        }

                        showBackupSecretDialog = false
                        pendingBackupSecret = secretToUse
                        (context as? MainActivity)?.isFilePickerActive = true
                        createBackupLauncher.launch("passwords_backup.txt")
                    }
                ) {
                    Text("Export")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBackupSecretDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Restore Secret Dialog
    if (showRestoreSecretDialog) {
        var secretInput by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showRestoreSecretDialog = false },
            title = { Text("Decrypt Backup File") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Enter the PIN or Recovery Code used to create this backup:")
                    OutlinedTextField(
                        value = secretInput,
                        onValueChange = { secretInput = it.trim() },
                        label = { Text("PIN or Recovery Code") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (error != null) {
                        Text(text = error!!, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (secretInput.isBlank()) {
                            error = "Secret cannot be empty"
                        } else {
                            restoreSecretInput = secretInput
                            showRestoreSecretDialog = false
                            showRestoreModeDialog = true
                        }
                    }
                ) {
                    Text("Decrypt")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRestoreSecretDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Restore Mode Dialog (Merge vs Replace)
    if (showRestoreModeDialog) {
        var isReplaceMode by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showRestoreModeDialog = false },
            title = { Text("Restore Options") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Choose how to restore your data:")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = !isReplaceMode,
                                onClick = { isReplaceMode = false }
                            )
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = !isReplaceMode, onClick = { isReplaceMode = false })
                        Text("Merge (keep existing, add new)", modifier = Modifier.padding(start = 8.dp))
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = isReplaceMode,
                                onClick = { isReplaceMode = true }
                            )
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = isReplaceMode, onClick = { isReplaceMode = true })
                        Text("Replace (overwrite all existing data)", modifier = Modifier.padding(start = 8.dp), color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRestoreModeDialog = false
                        val uri = pendingRestoreUri
                        val secret = restoreSecretInput
                        if (uri != null && secret.isNotBlank()) {
                            val mode = if (isReplaceMode) RestoreMode.REPLACE else RestoreMode.MERGE
                            backupViewModel.importVault(uri, secret, mode)
                        }
                        pendingRestoreUri = null
                        restoreSecretInput = ""
                    }
                ) {
                    Text(if (isReplaceMode) "Confirm Replace" else "Restore", color = if (isReplaceMode) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRestoreModeDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Create PIN Dialog
    if (showCreatePinDialog) {
        var pin1 by remember { mutableStateOf("") }
        var pin2 by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showCreatePinDialog = false },
            title = { Text("Create PIN") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Enter a new PIN (minimum 8 digits):")
                    OutlinedTextField(
                        value = pin1,
                        onValueChange = { pin1 = it.filter { c -> c.isDigit() } },
                        label = { Text("New PIN") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = pin2,
                        onValueChange = { pin2 = it.filter { c -> c.isDigit() } },
                        label = { Text("Confirm PIN") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (error != null) {
                        Text(text = error!!, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (pin1.length < 8) {
                            error = "PIN must be at least 8 digits"
                        } else if (pin1 != pin2) {
                            error = "PINs do not match"
                        } else {
                            scope.launch {
                                isWorking = true
                                val success = pinViewModel.createOrChangePin(null, pin1)
                                isWorking = false
                                if (success) {
                                    showCreatePinDialog = false
                                    Toast.makeText(context, "PIN created successfully. Please set up your recovery code.", Toast.LENGTH_SHORT).show()
                                    activePinForRecovery = pin1
                                    pendingRecoveryCode = pinViewModel.generateRecoveryCode()
                                } else {
                                    error = "Failed to create PIN"
                                }
                            }
                        }
                    }
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePinDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Change PIN Dialog
    if (showChangePinDialog) {
        var currentPin by remember { mutableStateOf("") }
        var newPin1 by remember { mutableStateOf("") }
        var newPin2 by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showChangePinDialog = false },
            title = { Text("Change PIN") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = currentPin,
                        onValueChange = { currentPin = it.filter { c -> c.isDigit() } },
                        label = { Text("Current PIN") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newPin1,
                        onValueChange = { newPin1 = it.filter { c -> c.isDigit() } },
                        label = { Text("New PIN (min 8 digits)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newPin2,
                        onValueChange = { newPin2 = it.filter { c -> c.isDigit() } },
                        label = { Text("Confirm New PIN") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (error != null) {
                        Text(text = error!!, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            isWorking = true
                            val isValidCurrent = pinViewModel.verifyCurrentPin(currentPin)
                            if (!isValidCurrent) {
                                isWorking = false
                                error = "Incorrect current PIN"
                            } else if (newPin1.length < 8) {
                                isWorking = false
                                error = "New PIN must be at least 8 digits"
                            } else if (newPin1 != newPin2) {
                                isWorking = false
                                error = "New PINs do not match"
                            } else {
                                val success = pinViewModel.createOrChangePin(currentPin, newPin1)
                                isWorking = false
                                if (success) {
                                    showChangePinDialog = false
                                    Toast.makeText(context, "PIN changed successfully", Toast.LENGTH_SHORT).show()
                                } else {
                                    error = "Failed to change PIN"
                                }
                            }
                        }
                    }
                ) {
                    Text("Change")
                }
            },
            dismissButton = {
                TextButton(onClick = { showChangePinDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Turn Off App Lock Dialog
    if (showTurnOffLockDialog) {
        var pinInput by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showTurnOffLockDialog = false },
            title = { Text("Turn Off App Lock?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Warning: Anyone using my unlocked phone can see all passwords.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Enter your current PIN to confirm:")
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { pinInput = it.filter { c -> c.isDigit() } },
                        label = { Text("Current PIN") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (error != null) {
                        Text(text = error!!, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            isWorking = true
                            val success = pinViewModel.turnOffAppLock(pinInput)
                            isWorking = false
                            if (success) {
                                showTurnOffLockDialog = false
                                Toast.makeText(context, "App lock turned off", Toast.LENGTH_SHORT).show()
                            } else {
                                error = "Incorrect PIN"
                            }
                        }
                    }
                ) {
                    Text("Turn Off", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showTurnOffLockDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Recovery PIN Check Dialog
    if (showRecoveryDialogPinCheck) {
        var pinInput by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showRecoveryDialogPinCheck = false },
            title = { Text("Enter PIN to Generate Recovery Code") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { pinInput = it.filter { c -> c.isDigit() } },
                        label = { Text("Current PIN") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (error != null) {
                        Text(text = error!!, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            isWorking = true
                            val isValid = pinViewModel.verifyCurrentPin(pinInput)
                            isWorking = false
                            if (isValid) {
                                showRecoveryDialogPinCheck = false
                                activePinForRecovery = pinInput
                                pendingRecoveryCode = pinViewModel.generateRecoveryCode()
                            } else {
                                error = "Incorrect PIN"
                            }
                        }
                    }
                ) {
                    Text("Continue")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRecoveryDialogPinCheck = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
