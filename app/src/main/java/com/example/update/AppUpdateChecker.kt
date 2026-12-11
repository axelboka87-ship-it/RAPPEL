package com.example.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL

sealed interface AppUpdateStatus {
    data object Idle : AppUpdateStatus
    data object SourceNotConfigured : AppUpdateStatus
    data object Checking : AppUpdateStatus
    data class UpToDate(val currentVersionName: String) : AppUpdateStatus
    data class UpdateAvailable(
        val latestVersionName: String,
        val latestVersionCode: Int?,
        val downloadUrl: String,
        val releaseNotes: String
    ) : AppUpdateStatus

    data class Error(val message: String) : AppUpdateStatus
}

object AppUpdateChecker {

    private val OWNER_REPO_REGEX = Regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$")
    private val GITHUB_REPO_URL_REGEX =
        Regex("^https?://(?:www\\.)?github\\.com/([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+?)(?:/releases.*|/tree.*|/blob.*|\\.git)?/?$")

    fun normalizeUpdateSourceUrl(rawInput: String): String? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null

        if (OWNER_REPO_REGEX.matches(trimmed)) {
            return "https://api.github.com/repos/$trimmed/releases/latest"
        }

        val githubMatch = GITHUB_REPO_URL_REGEX.matchEntire(trimmed)
        if (githubMatch != null) {
            val owner = githubMatch.groupValues[1]
            val repo = githubMatch.groupValues[2]
            return "https://api.github.com/repos/$owner/$repo/releases/latest"
        }

        if (trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("http://", ignoreCase = true)
        ) {
            return trimmed
        }

        return null
    }

    suspend fun checkForUpdate(
        rawSource: String,
        currentVersionCode: Int,
        currentVersionName: String
    ): AppUpdateStatus = withContext(Dispatchers.IO) {
        val endpoint = normalizeUpdateSourceUrl(rawSource)
            ?: return@withContext if (rawSource.isBlank()) {
                AppUpdateStatus.SourceNotConfigured
            } else {
                AppUpdateStatus.Error("Adresse invalide. Utilisez « utilisateur/depot » GitHub ou un lien HTTPS JSON.")
            }

        runCatching {
            val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json, application/json")
                setRequestProperty("User-Agent", "Rappel-ByPhoenix/$currentVersionName")
            }

            try {
                val code = connection.responseCode
                if (code !in 200..299) {
                    return@withContext AppUpdateStatus.Error(
                        when (code) {
                            404 -> "Aucune version publiée trouvée à cette adresse (404)."
                            403 -> "Accès temporairement limité par le serveur (403)."
                            else -> "Le serveur a répondu avec le code $code."
                        }
                    )
                }
                val body = connection.inputStream.bufferedReader().use(BufferedReader::readText)
                parseUpdateManifest(
                    jsonBody = body,
                    currentVersionCode = currentVersionCode,
                    currentVersionName = currentVersionName
                )
            } finally {
                connection.disconnect()
            }
        }.getOrElse {
            AppUpdateStatus.Error("Impossible de vérifier en ligne. Vérifiez votre connexion Internet.")
        }
    }

    internal fun parseUpdateManifest(
        jsonBody: String,
        currentVersionCode: Int,
        currentVersionName: String
    ): AppUpdateStatus {
        return runCatching {
            val root = SimpleJsonParser(jsonBody).parseObject()

            // Format 1 : Manifeste JSON personnalisé
            if (root.containsKey("versionCode") || root.containsKey("downloadUrl") || root.containsKey("apkUrl")) {
                val remoteCode = root.intValue("versionCode")?.takeIf { it > 0 }
                val remoteName = root.stringValue("versionName")
                    .ifBlank { root.stringValue("version") }
                    .ifBlank { remoteCode?.let { "v$it" } ?: currentVersionName }
                val downloadUrl = root.stringValue("downloadUrl")
                    .ifBlank { root.stringValue("apkUrl") }
                    .ifBlank { root.stringValue("url") }
                    .takeIf { isValidWebUrl(it) }
                    .orEmpty()
                val notes = root.stringValue("releaseNotes")
                    .ifBlank { root.stringValue("notes") }

                return@runCatching if (isRemoteNewer(
                        remoteVersionCode = remoteCode,
                        remoteVersionName = remoteName,
                        currentVersionCode = currentVersionCode,
                        currentVersionName = currentVersionName
                    ) && downloadUrl.isNotBlank()
                ) {
                    AppUpdateStatus.UpdateAvailable(
                        latestVersionName = remoteName,
                        latestVersionCode = remoteCode,
                        downloadUrl = downloadUrl,
                        releaseNotes = notes.trim()
                    )
                } else {
                    AppUpdateStatus.UpToDate(currentVersionName)
                }
            }

            // Format 2 : GitHub Releases API (/releases/latest)
            val isDraft = root["draft"] as? Boolean ?: false
            if (isDraft) {
                return@runCatching AppUpdateStatus.UpToDate(currentVersionName)
            }

            val tagName = root.stringValue("tag_name").ifBlank { root.stringValue("name") }
            val htmlUrl = root.stringValue("html_url")
            val bodyNotes = root.stringValue("body").trim()
            val bodyVersionCode = Regex("versionCode\\s*:?\\s*(\\d+)", RegexOption.IGNORE_CASE)
                .find(bodyNotes)
                ?.groupValues
                ?.getOrNull(1)
                ?.toIntOrNull()
                ?.takeIf { it > 0 }

            var apkDownloadUrl = ""
            val assets = root["assets"] as? List<*>
            if (assets != null) {
                for (item in assets) {
                    val asset = item as? Map<*, *> ?: continue
                    val assetName = asset["name"] as? String ?: ""
                    val browserUrl = asset["browser_download_url"] as? String ?: ""
                    if (assetName.endsWith(".apk", ignoreCase = true) && isValidWebUrl(browserUrl)) {
                        apkDownloadUrl = browserUrl
                        break
                    }
                }
            }
            val finalUrl = apkDownloadUrl.ifBlank {
                htmlUrl.takeIf { isValidWebUrl(it) }.orEmpty()
            }
            val cleanRemoteVersion = tagName.ifBlank { return@runCatching AppUpdateStatus.UpToDate(currentVersionName) }

            if (isRemoteNewer(
                    remoteVersionCode = bodyVersionCode,
                    remoteVersionName = cleanRemoteVersion,
                    currentVersionCode = currentVersionCode,
                    currentVersionName = currentVersionName
                ) && finalUrl.isNotBlank()
            ) {
                AppUpdateStatus.UpdateAvailable(
                    latestVersionName = cleanRemoteVersion,
                    latestVersionCode = bodyVersionCode,
                    downloadUrl = finalUrl,
                    releaseNotes = bodyNotes
                )
            } else {
                AppUpdateStatus.UpToDate(currentVersionName)
            }
        }.getOrElse {
            AppUpdateStatus.Error("Format de mise à jour non reconnu.")
        }
    }

    fun isRemoteNewer(
        remoteVersionCode: Int?,
        remoteVersionName: String,
        currentVersionCode: Int,
        currentVersionName: String
    ): Boolean {
        val hasNewerCode = remoteVersionCode != null && remoteVersionCode > currentVersionCode
        val hasNewerName = compareVersionStrings(remoteVersionName, currentVersionName) > 0
        return hasNewerCode || hasNewerName
    }

    private fun isValidWebUrl(url: String): Boolean {
        val trimmed = url.trim()
        return trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("http://", ignoreCase = true)
    }

    internal fun compareVersionStrings(remote: String, current: String): Int {
        val remoteParts = extractVersionParts(remote)
        val currentParts = extractVersionParts(current)
        if (remoteParts.isEmpty() || currentParts.isEmpty()) return 0

        val maxLen = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (r != c) return r.compareTo(c)
        }
        return 0
    }

    private fun extractVersionParts(raw: String): List<Int> {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V")
        return Regex("\\d+").findAll(cleaned).mapNotNull { it.value.toIntOrNull() }.toList()
    }

    private fun Map<String, Any?>.stringValue(key: String): String =
        (this[key] as? String).orEmpty()

    private fun Map<String, Any?>.intValue(key: String): Int? = when (val value = this[key]) {
        is Number -> value.toInt()
        is String -> value.toIntOrNull()
        else -> null
    }
}

private class SimpleJsonParser(private val input: String) {
    private var pos = 0

    fun parseObject(): Map<String, Any?> {
        skipWhitespace()
        val obj = readObject()
        skipWhitespace()
        return obj
    }

    private fun readValue(): Any? {
        skipWhitespace()
        if (pos >= input.length) error("Unexpected end of JSON")
        return when (val ch = input[pos]) {
            '{' -> readObject()
            '[' -> readArray()
            '"' -> readString()
            't' -> readLiteral("true", true)
            'f' -> readLiteral("false", false)
            'n' -> readLiteral("null", null)
            '-', in '0'..'9' -> readNumber()
            else -> error("Unexpected character '$ch' at $pos")
        }
    }

    private fun readObject(): Map<String, Any?> {
        expect('{')
        skipWhitespace()
        val map = linkedMapOf<String, Any?>()
        if (peek() == '}') {
            pos++
            return map
        }
        while (true) {
            skipWhitespace()
            val key = readString()
            skipWhitespace()
            expect(':')
            val value = readValue()
            map[key] = value
            skipWhitespace()
            when (peek()) {
                ',' -> pos++
                '}' -> {
                    pos++
                    return map
                }
                else -> error("Expected ',' or '}' at $pos")
            }
        }
    }

    private fun readArray(): List<Any?> {
        expect('[')
        skipWhitespace()
        val list = mutableListOf<Any?>()
        if (peek() == ']') {
            pos++
            return list
        }
        while (true) {
            list += readValue()
            skipWhitespace()
            when (peek()) {
                ',' -> pos++
                ']' -> {
                    pos++
                    return list
                }
                else -> error("Expected ',' or ']' at $pos")
            }
        }
    }

    private fun readString(): String {
        expect('"')
        val sb = StringBuilder()
        while (pos < input.length) {
            val ch = input[pos++]
            when (ch) {
                '"' -> return sb.toString()
                '\\' -> {
                    if (pos >= input.length) error("Unterminated escape at $pos")
                    when (val esc = input[pos++]) {
                        '"', '\\', '/' -> sb.append(esc)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (pos + 4 > input.length) error("Invalid unicode escape at $pos")
                            val hex = input.substring(pos, pos + 4)
                            sb.append(hex.toInt(16).toChar())
                            pos += 4
                        }
                        else -> error("Invalid escape '\\$esc' at $pos")
                    }
                }
                else -> sb.append(ch)
            }
        }
        error("Unterminated string")
    }

    private fun readNumber(): Number {
        val start = pos
        if (input[pos] == '-') pos++
        while (pos < input.length && input[pos] in '0'..'9') pos++
        var isDecimal = false
        if (pos < input.length && input[pos] == '.') {
            isDecimal = true
            pos++
            while (pos < input.length && input[pos] in '0'..'9') pos++
        }
        if (pos < input.length && (input[pos] == 'e' || input[pos] == 'E')) {
            isDecimal = true
            pos++
            if (pos < input.length && (input[pos] == '+' || input[pos] == '-')) pos++
            while (pos < input.length && input[pos] in '0'..'9') pos++
        }
        val raw = input.substring(start, pos)
        return if (isDecimal) raw.toDouble() else raw.toLong()
    }

    private fun <T> readLiteral(literal: String, value: T): T {
        if (!input.startsWith(literal, pos)) error("Expected '$literal' at $pos")
        pos += literal.length
        return value
    }

    private fun skipWhitespace() {
        while (pos < input.length && input[pos].isWhitespace()) {
            pos++
        }
    }

    private fun expect(expected: Char) {
        if (pos >= input.length || input[pos] != expected) {
            error("Expected '$expected' at $pos")
        }
        pos++
    }

    private fun peek(): Char = if (pos < input.length) input[pos] else '\u0000'
}
