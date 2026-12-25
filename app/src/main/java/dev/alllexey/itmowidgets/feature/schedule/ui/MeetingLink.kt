package dev.alllexey.itmowidgets.feature.schedule.ui

import android.content.Context
import dev.alllexey.itmowidgets.R
import dev.alllexey.itmowidgets.core.ui.copyToClipboard

/**
 * Puts a lesson's meeting link on the clipboard. Android 13 and newer confirm a copy themselves; before them [onCopied]
 * gets the message to show. The Compose shell's lesson sheet entry calls it.
 */
fun Context.copyMeetingLink(url: String, onCopied: (message: String) -> Unit) {
    copyToClipboard(getString(R.string.schedule_sheet_copy_link), url) {
        onCopied(getString(R.string.schedule_sheet_link_copied))
    }
}
