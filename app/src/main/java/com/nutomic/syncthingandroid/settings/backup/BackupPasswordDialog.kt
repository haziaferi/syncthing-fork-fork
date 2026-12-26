package com.nutomic.syncthingandroid.settings.backup

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.backup.ui.PasswordDialogModel
import com.nutomic.syncthingandroid.backup.ui.PasswordRules

/** The backup password dialog (spec ui-design R33): explains, then asks. */
@Composable
fun BackupPasswordDialog(
    model: PasswordDialogModel,
    onSave: (String) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    val problem = PasswordRules.problem(password, confirm)
    // The mismatch shows once the second field has as many characters as the first.
    val showMismatch = problem == PasswordRules.Problem.MISMATCH && confirm.length >= password.length
    var visible by rememberSaveable { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(model.title)) },
        text = {
            // Scrolls: at 200% text or in landscape the fields do not fit (SPEC:ui-design:R36).
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (model.needsPasswordLine) {
                    Text(stringResource(R.string.fork_backup_password_needed))
                }
                Text(stringResource(R.string.fork_backup_password_explanation))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    modifier = Modifier.padding(top = 16.dp),
                    label = { Text(stringResource(R.string.fork_backup_password_field)) },
                    singleLine = true,
                    visualTransformation =
                        if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    supportingText = { Text(stringResource(R.string.fork_backup_password_too_short)) },
                    trailingIcon = {
                        IconButton(onClick = { visible = !visible }) {
                            Icon(
                                if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                stringResource(
                                    if (visible) R.string.fork_backup_password_hide
                                    else R.string.fork_backup_password_show
                                ),
                            )
                        }
                    },
                )
                OutlinedTextField(
                    value = confirm,
                    onValueChange = { confirm = it },
                    label = { Text(stringResource(R.string.fork_backup_password_confirm_field)) },
                    singleLine = true,
                    visualTransformation =
                        if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    isError = showMismatch,
                    supportingText = if (showMismatch) {
                        { Text(stringResource(R.string.fork_backup_password_mismatch)) }
                    } else null,
                )
                if (model.showRemove) {
                    Text(
                        stringResource(R.string.fork_backup_password_remove_warning),
                        modifier = Modifier.padding(top = 16.dp),
                    )
                    TextButton(onClick = onRemove) {
                        Text(stringResource(R.string.fork_backup_password_remove))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(password) }, enabled = problem == null) {
                Text(stringResource(R.string.fork_action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.fork_action_cancel))
            }
        },
    )
}
