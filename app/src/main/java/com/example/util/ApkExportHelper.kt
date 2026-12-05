package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object ApkExportHelper {

    suspend fun saveInstalledApkToUri(
        context: Context,
        destinationUri: Uri
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val sourcePath = context.applicationInfo.publicSourceDir
                ?.takeIf { it.isNotBlank() }
                ?: context.applicationInfo.sourceDir
            require(!sourcePath.isNullOrBlank()) { "Lokasi paket APK tidak ditemukan di perangkat." }

            val sourceFile = File(sourcePath)
            require(sourceFile.exists() && sourceFile.canRead()) {
                "File APK terpasang tidak dapat dibaca."
            }

            context.contentResolver.openOutputStream(destinationUri)?.use { output ->
                sourceFile.inputStream().use { input ->
                    input.copyTo(output)
                }
            } ?: error("Gagal membuka folder tujuan penyimpanan.")
            Unit
        }
    }

    suspend fun buildShareApkIntent(context: Context): Result<Intent> = withContext(Dispatchers.IO) {
        runCatching {
            val sourcePath = context.applicationInfo.publicSourceDir
                ?.takeIf { it.isNotBlank() }
                ?: context.applicationInfo.sourceDir
            require(!sourcePath.isNullOrBlank()) { "Lokasi paket APK tidak ditemukan di perangkat." }

            val sourceFile = File(sourcePath)
            require(sourceFile.exists() && sourceFile.canRead()) {
                "File APK terpasang tidak dapat dibaca."
            }

            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val exportedApk = File(exportDir, "GateShield.apk")
            sourceFile.inputStream().use { input ->
                exportedApk.outputStream().use { output ->
                    input.copyTo(output)
                }
            }

            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                exportedApk
            )

            Intent(Intent.ACTION_SEND).apply {
                type = "application/vnd.android.package-archive"
                putExtra(Intent.EXTRA_STREAM, contentUri)
                putExtra(Intent.EXTRA_SUBJECT, "GateShield Android APK")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }
}
