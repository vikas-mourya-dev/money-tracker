package com.vbm.money.tracker.core.designsystem.util

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

/**
 * Writes [content] to the app's cache and opens the share sheet for it. Only the latest export
 * is kept on the phone; the file is shared read-only through the app's FileProvider.
 */
fun shareTextFile(context: Context, fileName: String, content: String, mimeType: String, chooserTitle: String) =
    shareBytes(context, fileName, content.toByteArray(), mimeType, chooserTitle)

fun shareBytes(context: Context, fileName: String, bytes: ByteArray, mimeType: String, chooserTitle: String) {
    val dir = File(context.cacheDir, "exports").apply { mkdirs() }
    dir.listFiles()?.forEach { it.delete() }
    val file = File(dir, fileName).apply { writeBytes(bytes) }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.exports", file)
    val send = Intent(Intent.ACTION_SEND)
        .setType(mimeType)
        .putExtra(Intent.EXTRA_STREAM, uri)
        .putExtra(Intent.EXTRA_SUBJECT, fileName)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, chooserTitle))
}
