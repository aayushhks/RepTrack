package edu.bu.reptrack.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent

/** Opens the share sheet with [text], so the user can send it to any app. */
fun shareText(context: Context, subject: String, text: String, chooserTitle: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    try {
        context.startActivity(Intent.createChooser(send, chooserTitle).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (noApp: ActivityNotFoundException) {
        // A phone with nothing to share to: there is nothing else to do.
    }
}
