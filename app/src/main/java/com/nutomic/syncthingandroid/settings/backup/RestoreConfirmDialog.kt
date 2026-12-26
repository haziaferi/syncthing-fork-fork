package com.nutomic.syncthingandroid.settings.backup

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.backup.ui.RestoreConfirmModel

/**
 * The restore confirmation (spec ui-design R31). [wrongPassword] keeps the dialog open with the
 * message under the field.
 */
@Composable
fun RestoreConfirmDialog(
    model: RestoreConfirmModel,
    wrongPassword: Boolean,
    busy: Boolean,
    onRestore: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var password by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.fork_backup_restore_confirm_title)) },
        text = {
            // Scrolls: at 200% text or in landscape the fields do not fit (SPEC:ui-design:R36).
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(model.body)
                if (model.showPassword) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        modifier = Modifier.padding(top = 16.dp),
                        label = { Text(stringResource(R.string.fork_backup_restore_password_label)) },
                        singleLine = true,
                        isError = wrongPassword,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        supportingText = {
                            if (wrongPassword) {
                                DialogErrorText(stringResource(R.string.fork_backup_restore_wrong_password))
                            } else if (model.showHelper) {
                                Text(stringResource(R.string.fork_backup_restore_password_helper))
                            }
                        },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = { onRestore(password) }) {
                Text(stringResource(R.string.fork_action_restore))
            }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = onDismiss) {
                Text(stringResource(R.string.fork_action_cancel))
            }
        },
    )
}
