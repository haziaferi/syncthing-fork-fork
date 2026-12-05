package com.nutomic.syncthingandroid.fragments

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.nutomic.syncthingandroid.R

private val ButtonGap = 12.dp
private val StackGap = 8.dp

/**
 * True when every button, at its one-line width, fits in an equal half of [available] with [gap]
 * between the halves. Checking the sum instead is not enough: two buttons that fit together can
 * still leave the longer label less than its half (SPEC:ui-design:R36).
 */
internal fun fitsSideBySide(naturalWidths: List<Int>, available: Int, gap: Int): Boolean =
    naturalWidths.all { it <= (available - gap) / 2 }

/**
 * The Device ID dialog's Copy and Share: side by side in equal halves when each label fits there
 * on one line, otherwise one above the other at full width, so no label breaks mid-word (Italian
 * "Condividi", large text). The icons are decorative, so TalkBack reads each label once.
 * Fork file, called from upstream's DeviceIdDialogFragment.
 */
@Composable
internal fun CopyShareButtons(onCopy: () -> Unit, onShare: () -> Unit) {
    Layout(
        content = {
            FilledTonalButton(onCopy) {
                Icon(imageVector = Icons.Outlined.ContentCopy, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.copy))
            }
            FilledTonalButton(onShare) {
                Icon(imageVector = Icons.Outlined.Share, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.share_title))
            }
        },
    ) { measurables, constraints ->
        val gap = ButtonGap.roundToPx()
        val natural = measurables.map { it.maxIntrinsicWidth(Constraints.Infinity) }
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else 2 * natural.max() + gap
        if (fitsSideBySide(natural, width, gap)) {
            val half = (width - gap) / 2
            val first = measurables[0].measure(Constraints.fixedWidth(half))
            val second = measurables[1].measure(Constraints.fixedWidth(width - half - gap))
            val height = maxOf(first.height, second.height)
            layout(width, height) {
                first.placeRelative(0, (height - first.height) / 2)
                second.placeRelative(half + gap, (height - second.height) / 2)
            }
        } else {
            val stackGap = StackGap.roundToPx()
            val first = measurables[0].measure(Constraints.fixedWidth(width))
            val second = measurables[1].measure(Constraints.fixedWidth(width))
            layout(width, first.height + stackGap + second.height) {
                first.placeRelative(0, 0)
                second.placeRelative(0, first.height + stackGap)
            }
        }
    }
}
