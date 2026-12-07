package com.nutomic.syncthingandroid.status

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.runstate.StateAction
import com.nutomic.syncthingandroid.theme.LocalStatusColors
import com.nutomic.syncthingandroid.theme.LocalUiDensity

/**
 * Status (spec ui-design R23): the full run-state card, the fault cards (backup first, then
 * folders), and the details while Syncthing runs ([details] is null otherwise).
 */
@Composable
fun StatusScreen(
    card: RunStateCardModel,
    faults: List<FaultCard>,
    details: List<DetailRow>?,
    onAction: (StateAction) -> Unit,
    onReasonAction: (Int) -> Unit,
    onFault: (FaultAction) -> Unit,
) {
    // The Surface gives the screen its background and onSurface text colour; without it, text
    // outside a card falls back to black (SPEC:ui-design:R36).
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        // 88 dp at the bottom keeps the last row clear of the main screen's exit button.
        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            // On Status the user is already where "Open" leads, so that button is not shown.
            val shown = if (card.action == StateAction.OPEN_STATUS) card.copy(action = null) else card
            RunStateCard(shown, full = true, onAction = onAction, onReasonAction = onReasonAction)
        }
        items(faults) { FaultCardView(it, onFault) }
        if (details != null) {
            // One item, so the list's 12 dp gap between cards does not fall between the rows:
            // the heading and rows take their spacing from the density setting (SPEC:ui-design:R09).
            item {
                val density = LocalUiDensity.current
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        stringResource(R.string.fork_status_details),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = density.headingSpaceAbove, bottom = density.headingSpaceBelow),
                    )
                    details.forEach { row ->
                        Column(modifier = Modifier.fillMaxWidth().padding(vertical = density.rowPadding(2))) {
                            Text(row.label, style = MaterialTheme.typography.bodyMedium)
                            Text(row.value, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun FaultCardView(card: FaultCard, onFault: (FaultAction) -> Unit) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    Icons.Outlined.ErrorOutline,
                    contentDescription = null,
                    tint = LocalStatusColors.current.error,
                )
                Text(card.title, style = MaterialTheme.typography.titleMedium)
            }
            Text(card.text, style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = { onFault(card.action) }) { Text(card.actionLabel) }
        }
    }
}
