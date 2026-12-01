package com.gaorfan.gplayerpromax

import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * GPlayer 电脑端服务的轻量客户端。
 *
 * 目录使用 JSON 接口，视频使用服务返回的 Range URL，缩略图使用独立的 thumb URL。
 */
class PcMediaServerClient(serverUrl: String) {
    private val baseUrl = normalizeBaseUrl(serverUrl)

    data class RemoteEntry(
        val name: String,
        val path: String,
        val isFolder: Boolean,
        val listUrl: String,
        val mediaUrl: String,
        val thumbnailUrl: String,
        val sizeBytes: Long,
        val dateModifiedSeconds: Long,
        val location: String = ""
    )

    fun fetchRoots(): List<RemoteEntry> {
        val json = requestJson(resolveUrl("/api/roots"))
        return parseEntries(json.optJSONArray("roots") ?: throw IOException("该地址没有返回 GPlayer 共享目录"))
    }

    internal fun identifyComputer(expectedId: String): PcConnection {
        val json = requestJson(resolveUrl("/health"), healthCheck = true)
        if (!json.optBoolean("running") || json.optString("service") != "gplayer-pc" ||
            json.optString("computerId") != expectedId
        ) {
            throw IOException("该地址不是上次连接的电脑")
        }
        return PcConnection(expectedId, json.optString("computerName").ifBlank { "GPlayer 电脑" }, baseUrl)
    }

    fun fetchEntries(listUrl: String): List<RemoteEntry> {
        val json = requestJson(listUrl)
        return parseEntries(json.optJSONArray("entries"))
    }

    fun searchEntries(query: String, limit: Int = 500): List<RemoteEntry> {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return emptyList()
        val encodedQuery = try {
            URLEncoder.encode(trimmed, "UTF-8")
        } catch (error: Throwable) {
            throw IOException("搜索关键词编码失败", error)
        }
        val safeLimit = limit.coerceIn(1, 500)
        val json = requestJson(resolveUrl("/api/search?q=$encodedQuery&limit=$safeLimit"))
        return parseEntries(json.optJSONArray("entries"))
    }

    private fun parseEntries(array: JSONArray?): List<RemoteEntry> {
        if (array == null) return emptyList()
        val result = ArrayList<RemoteEntry>(array.length())
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val path = item.optString("path").trim()
            val listUrl = item.optString("list").trim().let { if (it.isBlank()) "" else resolveUrl(it) }
            val mediaUrl = item.optString("media").trim().let { if (it.isBlank()) "" else resolveUrl(it) }
            val thumbnailUrl = item.optString("thumb").trim().let { if (it.isBlank()) "" else resolveUrl(it) }
            val location = item.optString("location").trim()
            val kind = item.optString("kind").lowercase()
            val isFolder = kind == "folder" || listUrl.isNotBlank()
            if (path.isBlank() || item.optString("name").isBlank()) continue
            result += RemoteEntry(
                name = item.optString("name"),
                path = path,
                isFolder = isFolder,
                listUrl = listUrl,
                mediaUrl = mediaUrl,
                thumbnailUrl = thumbnailUrl,
                sizeBytes = item.optLong("size", 0L),
                dateModifiedSeconds = item.optLong("modified", 0L),
                location = location
            )
        }
        return result
    }

    private fun requestJson(url: String, healthCheck: Boolean = false): JSONObject {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            // A stale Wi-Fi address should fail over quickly; LAN requests normally connect
            // well below this while the read timeout still allows a large directory response.
            connectTimeout = if (healthCheck) 900 else 2500
            readTimeout = if (healthCheck) 900 else 15000
            instanceFollowRedirects = !healthCheck
            useCaches = false
            requestMethod = "GET"
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "GPlayerProMax/3.0.4 Android")
        }
        try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val message = runCatching { JSONObject(body).optString("error") }.getOrNull()
                    ?.takeIf { it.isNotBlank() }
                    ?: "电脑视频服务返回 HTTP $code"
                throw IOException(message)
            }
            return JSONObject(body)
        } finally {
            connection.disconnect()
        }
    }

    private fun resolveUrl(pathOrUrl: String): String {
        if (pathOrUrl.startsWith("http://", true) || pathOrUrl.startsWith("https://", true)) {
            return pathOrUrl
        }
        return try {
            URL(URL(baseUrl), if (pathOrUrl.startsWith("/")) pathOrUrl else "/$pathOrUrl").toString()
        } catch (error: Throwable) {
            throw IOException("电脑视频服务地址无效", error)
        }
    }

    companion object {
        private fun normalizeBaseUrl(input: String): String {
            var value = input.trim()
            if (value.isBlank()) value = AppSettings.DEFAULT_NETWORK_SERVER_URL
            if (!value.startsWith("http://", true) && !value.startsWith("https://", true)) {
                value = "http://$value"
            }
            return if (value.endsWith('/')) value else "$value/"
        }

        fun normalizeServerUrl(input: String): String {
            return normalizeBaseUrl(input)
        }

        /**
         * Keeps the path and query of a service URL while replacing only its computer
         * address. This lets a folder/media/thumbnail URL fail over to another Wi-Fi IP.
         */
        fun rebaseUrl(url: String, serverUrl: String): String {
            val original = Uri.parse(url)
            val base = Uri.parse(normalizeBaseUrl(serverUrl))
            if (original.authority.isNullOrBlank() || base.authority.isNullOrBlank()) return url
            return original.buildUpon()
                .scheme(base.scheme)
                .authority(base.authority)
                .build()
                .toString()
        }

        fun serverBaseUrlFor(url: String): String? {
            val parsed = Uri.parse(url)
            val scheme = parsed.scheme?.lowercase()
            val authority = parsed.authority?.takeIf { it.isNotBlank() }
            if ((scheme != "http" && scheme != "https") || authority == null) return null
            return runCatching { normalizeBaseUrl("$scheme://$authority") }.getOrNull()
        }

        /** Returns the original URL followed by the same endpoint on every configured IP. */
        fun candidateUrls(url: String, serverUrls: List<String>): List<String> {
            val candidates = ArrayList<String>(serverUrls.size + 1)
            candidates += url
            serverUrls.forEach { serverUrl ->
                val rebased = runCatching { rebaseUrl(url, serverUrl) }.getOrNull()
                if (!rebased.isNullOrBlank()) candidates += rebased
            }
            return candidates.distinct()
        }

        fun listUrlFor(serverUrl: String, path: String): String {
            return endpointUrlFor(serverUrl, "/api/list", path)
        }

        fun mediaUrlFor(serverUrl: String, path: String): String {
            return endpointUrlFor(serverUrl, "/media", path)
        }

        fun thumbnailUrlFor(serverUrl: String, path: String): String {
            return endpointUrlFor(serverUrl, "/thumb", path)
        }

        /** Reads the canonical path from a server list URL without trusting its host. */
        fun pathFromListUrl(url: String): String? {
            return runCatching {
                Uri.parse(url).getQueryParameter("path")?.trim()?.takeIf { it.isNotBlank() }
            }.getOrNull()
        }

        private fun endpointUrlFor(serverUrl: String, endpoint: String, path: String): String {
            val base = normalizeBaseUrl(serverUrl)
            val encodedPath = try {
                URLEncoder.encode(path, "UTF-8")
            } catch (_: Throwable) {
                path
            }
            return try {
                URL(URL(base), "$endpoint?path=$encodedPath").toString()
            } catch (error: Throwable) {
                throw IOException("电脑视频服务地址无效", error)
            }
        }
    }
}
