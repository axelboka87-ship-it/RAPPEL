package com.example.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext

sealed interface UpdateDownloadState {
    data object Idle : UpdateDownloadState

    data class Downloading(
        val versionName: String,
        val progressPercent: Int?
    ) : UpdateDownloadState

    data class ReadyToInstall(
        val versionName: String,
        val apkFilePath: String
    ) : UpdateDownloadState

    data class NeedsInstallPermission(
        val versionName: String,
        val apkFilePath: String
    ) : UpdateDownloadState

    data class Error(
        val versionName: String,
        val message: String,
        val fallbackUrl: String
    ) : UpdateDownloadState
}

object AppUpdateInstaller {

    private const val SHARED_APK_DIR = "shared_apk"
    private const val UPDATE_APK_FILENAME = "Rappel-update.apk"
    private const val MAX_REDIRECTS = 5
    private const val MIN_VALID_APK_BYTES = 100_000L

    fun isLikelyDirectApkUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (!isHttpUrl(trimmed)) return false
        val withoutFragment = trimmed.substringBefore('#')
        val withoutQuery = withoutFragment.substringBefore('?')
        return withoutQuery.endsWith(".apk", ignoreCase = true)
    }

    fun canInstallPackages(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun createManageUnknownSourcesIntent(context: Context): Intent {
        val appPackageUri = Uri.fromParts("package", context.packageName, null)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, appPackageUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, appPackageUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }

    suspend fun downloadApk(
        context: Context,
        downloadUrl: String,
        userAgentVersion: String = "1.0",
        onProgress: (Int?) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val startUrl = downloadUrl.trim()
        if (!isHttpUrl(startUrl)) {
            return@withContext Result.failure(
                IllegalArgumentException("Lien de téléchargement invalide.")
            )
        }

        val targetDir = File(appContext.cacheDir, SHARED_APK_DIR).apply { mkdirs() }
        val partFile = File(targetDir, "$UPDATE_APK_FILENAME.part")
        val finalFile = File(targetDir, UPDATE_APK_FILENAME)

        runCatching {
            val connection = openWithRedirects(startUrl, userAgentVersion)
            try {
                val contentType = connection.contentType?.lowercase().orEmpty()
                if (contentType.contains("text/html")) {
                    error("Ce lien ouvre une page web plutôt qu'un fichier APK direct.")
                }

                val totalBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    connection.contentLengthLong
                } else {
                    connection.contentLength.toLong()
                }
                onProgress(if (totalBytes > 0L) 0 else null)

                if (partFile.exists()) {
                    partFile.delete()
                }

                var downloadedBytes = 0L
                var lastReportedPercent = -1
                connection.inputStream.use { input ->
                    FileOutputStream(partFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloadedBytes += read
                            if (totalBytes > 0L) {
                                val percent = ((downloadedBytes * 100L) / totalBytes)
                                    .toInt()
                                    .coerceIn(0, 100)
                                if (percent != lastReportedPercent) {
                                    lastReportedPercent = percent
                                    onProgress(percent)
                                }
                            }
                        }
                        output.flush()
                    }
                }

                if (!isValidApkFile(partFile)) {
                    partFile.delete()
                    error("Le fichier téléchargé n'est pas un installateur APK valide.")
                }

                if (finalFile.exists()) {
                    finalFile.delete()
                }
                if (!partFile.renameTo(finalFile)) {
                    partFile.copyTo(finalFile, overwrite = true)
                    partFile.delete()
                }
                onProgress(100)
                finalFile
            } finally {
                connection.disconnect()
            }
        }.onFailure {
            if (partFile.exists()) {
                partFile.delete()
            }
        }
    }

    fun launchApkInstall(context: Context, apkFile: File): Result<Unit> {
        val appContext = context.applicationContext
        if (!apkFile.exists() || !apkFile.isFile) {
            return Result.failure(IllegalStateException("Fichier de mise à jour introuvable."))
        }
        return runCatching {
            val authority = "${appContext.packageName}.fileprovider"
            val apkUri = FileProvider.getUriForFile(appContext, authority, apkFile)
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            appContext.startActivity(installIntent)
        }
    }

    private fun openWithRedirects(
        startUrl: String,
        userAgentVersion: String
    ): HttpURLConnection {
        var currentUrl = startUrl
        repeat(MAX_REDIRECTS + 1) { hop ->
            val connection = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                requestMethod = "GET"
                connectTimeout = 12_000
                readTimeout = 30_000
                setRequestProperty("Accept", "application/vnd.android.package-archive, application/octet-stream, */*")
                setRequestProperty("User-Agent", "Rappel-ByPhoenix/$userAgentVersion")
            }
            val code = connection.responseCode
            if (code in listOf(
                    HttpURLConnection.HTTP_MOVED_PERM,
                    HttpURLConnection.HTTP_MOVED_TEMP,
                    HttpURLConnection.HTTP_SEE_OTHER,
                    307,
                    308
                )
            ) {
                val location = connection.getHeaderField("Location").orEmpty().trim()
                connection.disconnect()
                if (location.isEmpty() || hop >= MAX_REDIRECTS) {
                    error("Trop de redirections lors du téléchargement.")
                }
                val resolved = URL(URL(currentUrl), location).toString()
                if (!isHttpUrl(resolved)) {
                    error("Redirection vers une adresse non sécurisée.")
                }
                currentUrl = resolved
            } else if (code in 200..299) {
                return connection
            } else {
                connection.disconnect()
                error("Le serveur a répondu avec le code $code.")
            }
        }
        error("Impossible de suivre le lien de téléchargement.")
    }

    private fun isValidApkFile(file: File): Boolean {
        if (!file.exists() || file.length() < MIN_VALID_APK_BYTES) return false
        return runCatching {
            FileInputStream(file).use { stream ->
                val header = ByteArray(2)
                val read = stream.read(header)
                read == 2 && header[0] == 0x50.toByte() && header[1] == 0x4B.toByte()
            }
        }.getOrDefault(false)
    }

    private fun isHttpUrl(url: String): Boolean {
        return url.startsWith("https://", ignoreCase = true) ||
            url.startsWith("http://", ignoreCase = true)
    }
}
