package com.example.core.export

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

object ApkExportHelper {

    fun copyUriToTempFile(context: Context, uri: Uri, subDirName: String = "apk_adv_work"): Pair<File, String> {
        val displayName = resolveDisplayName(context, uri)
        val safeName = sanitizeFileName(displayName)
        val dir = File(context.cacheDir, subDirName).apply { mkdirs() }
        val target = File(dir, "${System.currentTimeMillis()}_$safeName")
        val dirCanonical = dir.canonicalPath + File.separator
        if (!target.canonicalPath.startsWith(dirCanonical)) {
            throw SecurityException("Caminho de arquivo inválido.")
        }
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(target).use { output ->
                input.copyTo(output)
            }
        } ?: error("Não foi possível abrir o arquivo selecionado.")
        return target to displayName
    }

    fun exportFileToUri(context: Context, sourceFile: File, destUri: Uri): Result<Long> = runCatching {
        if (!sourceFile.exists()) error("Arquivo de origem não encontrado.")
        var bytesCopied = 0L
        context.contentResolver.openOutputStream(destUri)?.use { output ->
            FileInputStream(sourceFile).use { input ->
                bytesCopied = input.copyTo(output)
            }
        } ?: error("Não foi possível abrir o destino para gravação.")
        bytesCopied
    }

    fun shareApkFile(context: Context, apkFile: File): Result<Unit> = runCatching {
        val uri = fileProviderUri(context, apkFile)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/vnd.android.package-archive"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newRawUri(apkFile.name, uri)
        }
        val chooser = Intent.createChooser(intent, "Compartilhar APK assinado").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    fun shareTextReport(context: Context, title: String, reportText: String): Result<Unit> = runCatching {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, reportText)
        }
        context.startActivity(Intent.createChooser(intent, "Compartilhar relatório").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }

    fun openAndroidInstaller(context: Context, apkFile: File): Result<Unit> = runCatching {
        if (!apkFile.exists()) error("O arquivo APK não está mais disponível.")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(settingsIntent)
            error("Permissão \"Instalar apps desconhecidos\" necessária. Autorize o APK ADV nas configurações e tente novamente.")
        }
        val uri = fileProviderUri(context, apkFile)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun copyToClipboard(context: Context, label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    fun resolveDisplayName(context: Context, uri: Uri): String {
        val cursor = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        }.getOrNull()
        cursor?.use {
            if (it.moveToFirst()) {
                val idx = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val name = it.getString(idx)
                    if (!name.isNullOrBlank()) return name
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "arquivo.apk" } ?: "arquivo.apk"
    }

    fun sanitizeFileName(raw: String): String =
        raw.replace("..", "")
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .trimStart('.')
            .take(100)
            .ifBlank { "arquivo.apk" }

    private fun fileProviderUri(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}
