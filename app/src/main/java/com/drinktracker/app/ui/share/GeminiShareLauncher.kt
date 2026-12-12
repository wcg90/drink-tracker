package com.drinktracker.app.ui.share

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import com.drinktracker.app.domain.GeminiAnalysisSummary

object GeminiShareLauncher {

    const val GEMINI_PACKAGE = "com.google.android.apps.bard"
    const val CHOOSER_TITLE = "Analyze with AI"

    fun launch(context: Context, payload: String): Boolean {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, payload)
            setPackage(GEMINI_PACKAGE)
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }

        return try {
            context.startActivity(sendIntent)
            true
        } catch (_: ActivityNotFoundException) {
            sendIntent.setPackage(null)
            val chooser = Intent.createChooser(sendIntent, CHOOSER_TITLE).apply {
                if (context !is Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            try {
                context.startActivity(chooser)
                true
            } catch (_: ActivityNotFoundException) {
                false
            }
        }
    }

    fun launchOrToast(context: Context, summary: GeminiAnalysisSummary) {
        val payload = summary.payload
        if (payload == null) {
            Toast.makeText(context, summary.range.emptyMessage, Toast.LENGTH_SHORT).show()
            return
        }
        if (!launch(context, payload)) {
            Toast.makeText(context, "No app available to share text.", Toast.LENGTH_SHORT).show()
        }
    }

    fun copyToClipboard(context: Context, payload: String): Boolean {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return false
        clipboard.setPrimaryClip(ClipData.newPlainText("Drink Tracker Gemini Prompt", payload))
        return true
    }

    fun copyOrToast(context: Context, summary: GeminiAnalysisSummary) {
        val payload = summary.payload
        if (payload == null) {
            Toast.makeText(context, summary.range.emptyMessage, Toast.LENGTH_SHORT).show()
            return
        }
        val copied = copyToClipboard(context, payload)
        if (!copied) {
            Toast.makeText(context, "Unable to copy to clipboard.", Toast.LENGTH_SHORT).show()
        } else if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.S_V2) {
            Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
        }
    }
}
