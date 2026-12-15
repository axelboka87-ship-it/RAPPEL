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
    private val VERSION_CODE_LINE_REGEX = Regex("(?im)^.*\\bversionCode\\b.*$")
    private val VERSION_CODE_INLINE_REGEX = Regex("(?i)\\(\\s*versionCode\\s*:?\\s*\\d+\\s*\\)")
    private val HTML_COMMENT_REGEX = Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL)
    private val MARKDOWN_HEADING_REGEX = Regex("(?m)^#{1,6}\\s*")
    private val MARKDOWN_BULLET_REGEX = Regex("(?m)^\\s*[-*]\\s+")

    fun normalizeUpdateSourceUrl(rawInput: String): String? =
        resolveEndpointCandidates(rawInput).firstOrNull()

    fun normalizeDisplaySource(rawInput: String): String? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null
        if (OWNER_REPO_REGEX.matches(trimmed)) {
            return trimmed
        }
        val githubMatch = GITHUB_REPO_URL_REGEX.matchEntire(trimmed)
        if (githubMatch != null) {
            return "${githubMatch.groupValues[1]}/${githubMatch.groupValues[2]}"
        }
        return trimmed.takeIf { isValidWebUrl(it) }
    }

    internal fun resolveEndpointCandidates(rawInput: String): List<String> {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return emptyList()

        if (OWNER_REPO_REGEX.matches(trimmed)) {
            return listOf(
                "https://github.com/$trimmed/releases/latest/download/update.json",
                "https://api.github.com/repos/$trimmed/releases/latest"
            )
        }

        val githubMatch = GITHUB_REPO_URL_REGEX.matchEntire(trimmed)
        if (githubMatch != null) {
            val owner = githubMatch.groupValues[1]
            val repo = githubMatch.groupValues[2]
            return listOf(
                "https://github.com/$owner/$repo/releases/latest/download/update.json",
                "https://api.github.com/repos/$owner/$repo/releases/latest"
            )
        }

        if (isValidWebUrl(trimmed)) {
            return listOf(trimmed)
        }

        return emptyList()
    }

    suspend fun checkForUpdate(
        rawSource: String,
        currentVersionCode: Int,
        currentVersionName: String
    ): AppUpdateStatus = withContext(Dispatchers.IO) {
        val endpoints = resolveEndpointCandidates(rawSource)
        if (endpoints.isEmpty()) {
            return@withContext if (rawSource.isBlank()) {
                AppUpdateStatus.SourceNotConfigured
            } else {
                AppUpdateStatus.Error("Impossible de vérifier les mises à jour pour le moment.")
            }
        }

        var hadNetworkFailure = false
        var sawOnlyNotFound = true

        for (endpoint in endpoints) {
            val attempt = fetchAndParseEndpoint(
                endpoint = endpoint,
                currentVersionCode = currentVersionCode,
                currentVersionName = currentVersionName
            )
            when (attempt) {
                is FetchAttempt.Parsed -> return@withContext attempt.status
                FetchAttempt.NotFound -> {
                    // Si update.json n'est pas encore joint ou aucune release publiée, essayer la source suivante
                    continue
                }
                FetchAttempt.HttpFailure -> {
                    sawOnlyNotFound = false
                    continue
                }
                FetchAttempt.NetworkFailure -> {
                    sawOnlyNotFound = false
                    hadNetworkFailure = true
                    continue
                }
            }
        }

        when {
            sawOnlyNotFound -> AppUpdateStatus.UpToDate(currentVersionName)
            hadNetworkFailure -> AppUpdateStatus.Error("Connexion Internet indisponible. Réessayez dans un instant.")
            else -> AppUpdateStatus.Error("Service momentanément indisponible. Réessayez un peu plus tard.")
        }
    }

    private sealed interface FetchAttempt {
        data class Parsed(val status: AppUpdateStatus) : FetchAttempt
        data object NotFound : FetchAttempt
        data object HttpFailure : FetchAttempt
        data object NetworkFailure : FetchAttempt
    }

    private fun fetchAndParseEndpoint(
        endpoint: String,
        currentVersionCode: Int,
        currentVersionName: String
    ): FetchAttempt {
        return runCatching {
            val connection = openGetWithRedirects(endpoint, currentVersionName)
            try {
                val code = connection.responseCode
                when {
                    code in 200..299 -> {
                        val body = connection.inputStream.bufferedReader().use(BufferedReader::readText)
                        val parsed = parseUpdateManifest(
                            jsonBody = body,
                            currentVersionCode = currentVersionCode,
                            currentVersionName = currentVersionName
                        )
                        if (parsed is AppUpdateStatus.Error) {
                            FetchAttempt.HttpFailure
                        } else {
                            FetchAttempt.Parsed(parsed)
                        }
                    }
                    code == HttpURLConnection.HTTP_NOT_FOUND -> FetchAttempt.NotFound
                    else -> FetchAttempt.HttpFailure
                }
            } finally {
                connection.disconnect()
            }
        }.getOrElse {
            FetchAttempt.NetworkFailure
        }
    }

    private fun openGetWithRedirects(
        startUrl: String,
        currentVersionName: String
    ): HttpURLConnection {
        var currentUrl = startUrl
        repeat(6) { hop ->
            val connection = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                requestMethod = "GET"
                connectTimeout = 7_000
                readTimeout = 9_000
                setRequestProperty("Accept", "application/vnd.github+json, application/json")
                setRequestProperty("User-Agent", "Rappel-ByPhoenix/$currentVersionName")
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
                if (location.isEmpty() || hop >= 5) {
                    error("Invalid or excessive redirect")
                }
                val resolved = URL(URL(currentUrl), location).toString()
                if (!isValidWebUrl(resolved)) {
                    error("Unsafe redirect")
                }
                currentUrl = resolved
            } else {
                return connection
            }
        }
        error("Too many redirects")
    }

    internal fun sanitizeReleaseNotesForUser(rawNotes: String): String {
        if (rawNotes.isBlank()) return ""
        var cleaned = HTML_COMMENT_REGEX.replace(rawNotes, "")
        cleaned = VERSION_CODE_INLINE_REGEX.replace(cleaned, "")
        cleaned = cleaned
            .lines()
            .filterNot { line ->
                val trimmed = line.trim()
                trimmed.isEmpty() ||
                    VERSION_CODE_LINE_REGEX.matches(trimmed) ||
                    trimmed.startsWith("Téléchargez et installez le fichier APK", ignoreCase = true) ||
                    trimmed.startsWith("SHA256", ignoreCase = true) ||
                    trimmed == "---"
            }
            .joinToString("\n")
        cleaned = MARKDOWN_HEADING_REGEX.replace(cleaned, "")
        cleaned = MARKDOWN_BULLET_REGEX.replace(cleaned, "• ")
        cleaned = cleaned.replace("**", "").replace("`", "")
        return cleaned.trim()
    }

    internal fun parseUpdateManifest(
        jsonBody: String,
        currentVersionCode: Int,
        currentVersionName: String
    ): AppUpdateStatus {
        return runCatching {
            val root = SimpleJsonParser(jsonBody).parseObject()

            // Format 1 : Manifeste direct de release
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
                val rawNotes = root.stringValue("releaseNotes")
                    .ifBlank { root.stringValue("notes") }
                val cleanNotes = sanitizeReleaseNotesForUser(rawNotes)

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
                        releaseNotes = cleanNotes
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
            val rawBodyNotes = root.stringValue("body").trim()
            val bodyVersionCode = Regex("versionCode\\s*:?\\s*(\\d+)", RegexOption.IGNORE_CASE)
                .find(rawBodyNotes)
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
                    releaseNotes = sanitizeReleaseNotesForUser(rawBodyNotes)
                )
            } else {
                AppUpdateStatus.UpToDate(currentVersionName)
            }
        }.getOrElse {
            AppUpdateStatus.Error("Impossible de lire les informations de mise à jour.")
        }
    }

    fun isRemoteNewer(
        remoteVersionCode: Int?,
        remoteVersionName: String,
        currentVersionCode: Int,
        currentVersionName: String
    ): Boolean {
        if (remoteVersionCode != null && remoteVersionCode < currentVersionCode) {
            return false
        }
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
