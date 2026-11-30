package com.jksalcedo.tend.ui.backup

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.jksalcedo.tend.R
import com.jksalcedo.tend.data.backup.DailyBackupSettings
import org.koin.androidx.compose.koinViewModel

@Composable
fun DailyBackupDialog(
    onDismiss: () -> Unit,
    viewModel: DailyBackupViewModel = koinViewModel()
) {
    val settingsResult by viewModel.settings.collectAsState()
    val saveState by viewModel.saveState.collectAsState()

    LaunchedEffect(saveState) {
        if (saveState == DailyBackupViewModel.SaveState.Saved) {
            viewModel.clearSaveResult()
            onDismiss()
        }
    }

    val currentSettings = settingsResult?.getOrNull()
    if (currentSettings == null) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.daily_backup_title)) },
            text = {
                val message = if (settingsResult?.isFailure == true) {
                    R.string.daily_backup_load_error
                } else {
                    R.string.daily_backup_loading
                }
                Text(stringResource(message))
            },
            confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } }
        )
    } else {
        DailyBackupSettingsDialog(
            settings = currentSettings,
            saveState = saveState,
            onSave = viewModel::save,
            onDismiss = {
                viewModel.clearSaveResult()
                onDismiss()
            }
        )
    }
}

@Composable
private fun DailyBackupSettingsDialog(
    settings: DailyBackupSettings,
    saveState: DailyBackupViewModel.SaveState,
    onSave: (Boolean, Uri?, Int) -> Unit,
    onDismiss: () -> Unit
) {
    var enabled by rememberSaveable { mutableStateOf(settings.enabled) }
    var selectedFolder by rememberSaveable { mutableStateOf<Uri?>(null) }
    var keepCountText by rememberSaveable { mutableStateOf(settings.keepCount.toString()) }
    val folder = selectedFolder ?: settings.folder
    val keepCount = keepCountText.toIntOrNull()?.takeIf { it > 0 }
    val saving = saveState == DailyBackupViewModel.SaveState.Saving
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) selectedFolder = uri
    }

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text(stringResource(R.string.daily_backup_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val label = stringResource(R.string.daily_backup_enable)
                    Text(label, modifier = Modifier.weight(1f))
                    Switch(
                        checked = enabled,
                        onCheckedChange = { enabled = it },
                        enabled = !saving,
                        modifier = Modifier.semantics { contentDescription = label }
                    )
                }
                val folderLabel = when {
                    selectedFolder != null -> stringResource(R.string.daily_backup_new_folder)
                    settings.folderName != null -> settings.folderName
                    else -> stringResource(R.string.daily_backup_no_folder)
                }
                Text(stringResource(R.string.daily_backup_folder, folderLabel))
                TextButton(enabled = !saving, onClick = { folderPicker.launch(folder) }) {
                    Text(stringResource(R.string.daily_backup_choose_folder))
                }
                OutlinedTextField(
                    value = keepCountText,
                    onValueChange = { keepCountText = it },
                    label = { Text(stringResource(R.string.daily_backup_keep_count)) },
                    singleLine = true,
                    enabled = !saving,
                    isError = keepCount == null,
                    supportingText = {
                        Text(stringResource(
                            if (keepCount == null) R.string.daily_backup_invalid_count else R.string.daily_backup_rotation
                        ))
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                if (saveState == DailyBackupViewModel.SaveState.Failed || settings.lastRunFailed) {
                    Text(
                        stringResource(
                            if (saveState == DailyBackupViewModel.SaveState.Failed) R.string.daily_backup_save_error
                            else R.string.daily_backup_run_error
                        ),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !saving && (!enabled || folder != null) && keepCount != null,
                onClick = { keepCount?.let { onSave(enabled, folder, it) } }
            ) {
                Text(stringResource(if (saving) R.string.daily_backup_saving else R.string.common_save))
            }
        },
        dismissButton = {
            TextButton(enabled = !saving, onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        }
    )
}
