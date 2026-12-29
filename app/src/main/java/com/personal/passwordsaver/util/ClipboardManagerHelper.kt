package com.personal.passwordsaver.util

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object ClipboardManagerHelper {
    private var clearJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.Main)

    fun copyToClipboard(
        context: Context,
        label: String,
        text: String,
        isSensitive: Boolean,
        onCopied: () -> Unit,
    ) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText(label, text)

        if (isSensitive && (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)) {
            clip.description.extras = PersistableBundle().apply {
                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            }
        }

        clipboard.setPrimaryClip(clip)
        onCopied()

        if (isSensitive) {
            scheduleClipboardClear(context, text)
        }
    }

    private fun scheduleClipboardClear(context: Context, sensitiveText: String) {
        clearJob?.cancel()
        clearJob = scope.launch {
            delay(30_000L) // 30 seconds
            try {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val currentClip = clipboard.primaryClip
                if (currentClip != null && currentClip.itemCount > 0) {
                    val currentText = currentClip.getItemAt(0)?.text?.toString()
                    // Only clear if clipboard still holds our sensitive password to avoid erasing subsequent user copies
                    if (currentText == sensitiveText) {
                        clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
                    }
                }
            } catch (_: Exception) {
                // Ignore clearing failures if clipboard access is restricted
            }
        }
    }
}
