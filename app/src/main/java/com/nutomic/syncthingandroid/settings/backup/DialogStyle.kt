package com.nutomic.syncthingandroid.settings.backup

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.nutomic.syncthingandroid.theme.DialogColours

/** Body text colour for the fork's dialogs; pass it as AlertDialog's textContentColor (R36). */
@Composable
fun dialogTextColour(): Color = DialogColours.text(MaterialTheme.colorScheme)

/** Text field colours whose label and supporting text keep 7:1 on the dialog (R36). */
@Composable
fun dialogFieldColours(): TextFieldColors {
    val scheme = MaterialTheme.colorScheme
    val text = DialogColours.text(scheme)
    val error = DialogColours.errorText(scheme)
    return OutlinedTextFieldDefaults.colors(
        focusedLabelColor = text,
        unfocusedLabelColor = text,
        errorLabelColor = error,
        focusedSupportingTextColor = text,
        unfocusedSupportingTextColor = text,
        errorSupportingTextColor = error,
    )
}

/** An error line in a dialog: the error icon in the error colour, the words at 7:1 (R36). */
@Composable
fun DialogErrorText(text: String) {
    val scheme = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Icons.Outlined.ErrorOutline,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = DialogColours.errorIcon(scheme),
        )
        Spacer(Modifier.width(4.dp))
        Text(text, color = DialogColours.errorText(scheme))
    }
}
