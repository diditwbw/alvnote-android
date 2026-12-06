package com.alvnote.app.settings

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle

/**
 * Helper untuk menyalin teks sensitif (seperti Recovery Key) ke clipboard
 * dengan tanda sensitif (Android 13+) dan pembersihan otomatis setelah jeda waktu.
 */
object SensitiveClipboard {
    const val DEFAULT_CLEAR_DELAY_MS = 30_000L

    private val handler = Handler(Looper.getMainLooper())
    private var pendingClear: Runnable? = null

    fun copyWithAutoClear(
        context: Context,
        label: String,
        sensitiveText: String,
        delayMs: Long = DEFAULT_CLEAR_DELAY_MS,
    ) {
        val appContext = context.applicationContext
        val clipboard = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText(label, sensitiveText)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            clip.description.extras = PersistableBundle().apply {
                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            }
        }
        clipboard.setPrimaryClip(clip)

        pendingClear?.let(handler::removeCallbacks)
        val clearTask = Runnable {
            val current = clipboard.primaryClip?.getItemAt(0)?.text?.toString()
            if (current == sensitiveText) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    clipboard.clearPrimaryClip()
                } else {
                    clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
                }
            }
        }
        pendingClear = clearTask
        handler.postDelayed(clearTask, delayMs)
    }
}

