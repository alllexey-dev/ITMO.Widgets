package dev.alllexey.itmowidgets.designsystem.host

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle

/**
 * Puts [text] on the clipboard; a [secret] is marked sensitive, so the keyboard and the system preview hide it.
 * Returns whether the app should confirm the copy itself: Android 13 and newer show their own overlay.
 */
fun Context.copyToClipboard(label: String, text: String, secret: Boolean): Boolean {
    val clip = ClipData.newPlainText(label, text)
    if (secret) {
        clip.description.extras = PersistableBundle().apply { putBoolean(EXTRA_IS_SENSITIVE, true) }
    }
    getSystemService(ClipboardManager::class.java)?.setPrimaryClip(clip) ?: return false
    return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
}

/** `ClipDescription.EXTRA_IS_SENSITIVE` (API 33); older systems ignore the extra. */
private val EXTRA_IS_SENSITIVE =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) ClipDescription.EXTRA_IS_SENSITIVE else "android.content.extra.IS_SENSITIVE"
