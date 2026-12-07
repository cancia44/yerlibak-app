package com.example.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore

sealed class JsonExportResult {
    data class SavedToDownloads(val displayPath: String) : JsonExportResult()
    data object RequiresDocumentPicker : JsonExportResult()
    data class Error(val message: String) : JsonExportResult()
}

object JsonExportHelper {
    const val EXPORT_FILE_NAME = "markalar.json"

    fun saveToDownloads(
        context: Context,
        jsonContent: String,
        fileName: String = EXPORT_FILE_NAME
    ): JsonExportResult {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return runCatching {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, "application/json")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return JsonExportResult.RequiresDocumentPicker
                val written = resolver.openOutputStream(uri)?.use { out ->
                    out.write(jsonContent.toByteArray(Charsets.UTF_8))
                    true
                } ?: false
                if (!written) {
                    runCatching { resolver.delete(uri, null, null) }
                    return JsonExportResult.RequiresDocumentPicker
                }
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                JsonExportResult.SavedToDownloads("İndirilenler/$fileName")
            }.getOrElse {
                JsonExportResult.RequiresDocumentPicker
            }
        }
        return JsonExportResult.RequiresDocumentPicker
    }

    fun writeToUri(context: Context, uri: Uri, jsonContent: String): Boolean {
        return runCatching {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(jsonContent.toByteArray(Charsets.UTF_8))
                true
            } ?: false
        }.getOrDefault(false)
    }
}
