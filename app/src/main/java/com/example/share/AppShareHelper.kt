package com.example.share

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

object AppShareHelper {

    private const val SHARED_APK_DIR = "shared_apk"
    private const val SHARED_APK_FILENAME = "Rappel.apk"
    private const val APK_MIME_TYPE = "application/vnd.android.package-archive"

    fun getInstalledApkSizeLabel(context: Context): String {
        return runCatching {
            val sourcePath = context.applicationInfo.sourceDir
            val bytes = File(sourcePath).length()
            val mb = bytes / (1024.0 * 1024.0)
            String.format(Locale.FRENCH, "%.1f Mo", mb)
        }.getOrDefault("")
    }

    fun findXenderPackage(context: Context): String? {
        val probeIntent = Intent(Intent.ACTION_SEND).apply {
            type = APK_MIME_TYPE
        }
        val pm = context.packageManager
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(
                probeIntent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(probeIntent, PackageManager.MATCH_DEFAULT_ONLY)
        }
        return resolved.firstOrNull { info ->
            val pkg = info.activityInfo?.packageName?.lowercase(Locale.ROOT).orEmpty()
            val label = info.loadLabel(pm).toString().lowercase(Locale.ROOT)
            pkg.contains("xender") || label.contains("xender")
        }?.activityInfo?.packageName
    }

    suspend fun prepareShareableApkUri(context: Context): Uri = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val sourceFile = File(appContext.applicationInfo.sourceDir)
        val shareDir = File(appContext.cacheDir, SHARED_APK_DIR).apply { mkdirs() }
        val targetFile = File(shareDir, SHARED_APK_FILENAME)

        val needsCopy = !targetFile.exists() ||
            targetFile.length() != sourceFile.length() ||
            targetFile.lastModified() < sourceFile.lastModified()

        if (needsCopy) {
            sourceFile.inputStream().use { input ->
                targetFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
        }

        FileProvider.getUriForFile(
            appContext,
            "${appContext.packageName}.fileprovider",
            targetFile
        )
    }

    suspend fun shareApplicationApk(
        context: Context,
        preferredPackage: String? = null
    ): Result<Unit> = runCatching {
        val uri = prepareShareableApkUri(context)
        val baseIntent = Intent(Intent.ACTION_SEND).apply {
            type = APK_MIME_TYPE
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Application Rappel")
            putExtra(
                Intent.EXTRA_TEXT,
                "Voici Rappel, mon application personnelle de tâches et rappels."
            )
            clipData = ClipData.newUri(context.contentResolver, SHARED_APK_FILENAME, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is android.app.Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (!preferredPackage.isNullOrBlank()) {
                setPackage(preferredPackage)
            }
        }

        if (!preferredPackage.isNullOrBlank()) {
            try {
                context.startActivity(baseIntent)
                return@runCatching
            } catch (_: Exception) {
                // Repli propre vers le sélecteur système si l'application cible n'accepte pas l'envoi direct
                baseIntent.setPackage(null)
            }
        }

        val chooser = Intent.createChooser(baseIntent, "Partager Rappel via…").apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is android.app.Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        context.startActivity(chooser)
    }
}
