package com.zess.nex

import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.net.URL
import java.util.Locale
import javax.net.ssl.HttpsURLConnection

/** Blynk Cloud HTTPS API client. Tokens are never written to logs or source files. */
object BlynkApiClient {
    data class Config(
        val baseUrl: String,
        val commandPin: String = "V0",
        val outputPin: String = "V1",
        val contactorPin: String = "V2",
        val heartbeatPin: String = "V3",
    )

    data class Snapshot(
        val online: Boolean,
        val relayOutput: Boolean?,
        val contactorState: Boolean?,
        val heartbeatEpochSeconds: Long?,
    ) {
        fun heartbeatFresh(nowEpochSeconds: Long = System.currentTimeMillis() / 1000L): Boolean {
            val heartbeat = heartbeatEpochSeconds ?: return false
            val age = nowEpochSeconds - heartbeat
            return age in -20L..30L
        }

        fun feedbackReady(nowEpochSeconds: Long = System.currentTimeMillis() / 1000L): Boolean =
            online && relayOutput != null && contactorState != null &&
                relayOutput == contactorState && heartbeatFresh(nowEpochSeconds)

        fun actualState(nowEpochSeconds: Long = System.currentTimeMillis() / 1000L): Boolean? =
            contactorState.takeIf { feedbackReady(nowEpochSeconds) }
    }

    fun normalizeBaseUrl(raw: String): String {
        val uri = Uri.parse(raw.trim().trimEnd('/'))
        val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
        require(uri.scheme.equals("https", ignoreCase = true)) {
            "Serverul Blynk trebuie să folosească HTTPS."
        }
        require(host == "blynk.cloud" || host.endsWith(".blynk.cloud")) {
            "Folosește adresa oficială a regiunii Blynk, de exemplu https://fra1.blynk.cloud."
        }
        require(uri.userInfo == null && uri.query == null && uri.fragment == null &&
            (uri.path.isNullOrEmpty() || uri.path == "/") && (uri.port == -1 || uri.port == 443)
        ) { "Adresa Blynk nu este validă. Introdu doar domeniul HTTPS al regiunii." }
        return "https://$host"
    }

    fun normalizePin(raw: String): String {
        val pin = raw.trim().uppercase(Locale.ROOT)
        require(Regex("^V([0-9]|[1-9][0-9]|1[01][0-9]|12[0-7])$").matches(pin)) {
            "Pin invalid: folosește un Virtual Pin între V0 și V127."
        }
        return pin
    }

    fun validateConfig(config: Config): Config {
        val normalized = Config(
            baseUrl = normalizeBaseUrl(config.baseUrl),
            commandPin = normalizePin(config.commandPin),
            outputPin = normalizePin(config.outputPin),
            contactorPin = normalizePin(config.contactorPin),
            heartbeatPin = normalizePin(config.heartbeatPin),
        )
        require(setOf(normalized.commandPin, normalized.outputPin, normalized.contactorPin, normalized.heartbeatPin).size == 4) {
            "Fiecare rol trebuie să folosească un Virtual Pin diferit."
        }
        return normalized
    }

    fun checkConnection(baseUrl: String, token: String): Boolean {
        validateToken(token)
        val url = normalizeBaseUrl(baseUrl) + "/external/api/isHardwareConnected?token=${Uri.encode(token)}"
        val body = request(url)
        return when (body.trim().lowercase(Locale.ROOT)) {
            "true", "1" -> true
            "false", "0" -> false
            else -> error("Blynk a returnat un răspuns neașteptat pentru starea dispozitivului.")
        }
    }

    fun readSnapshot(config: Config, token: String): Snapshot {
        val valid = validateConfig(config)
        validateToken(token)
        val online = checkConnection(valid.baseUrl, token)
        if (!online) return Snapshot(false, null, null, null)
        val output = readInt(valid.baseUrl, token, valid.outputPin)?.toBooleanState()
        val contactor = readInt(valid.baseUrl, token, valid.contactorPin)?.toBooleanState()
        val heartbeat = readInt(valid.baseUrl, token, valid.heartbeatPin)?.toLong()
        return Snapshot(true, output, contactor, heartbeat)
    }

    fun sendTarget(config: Config, token: String, on: Boolean) {
        val valid = validateConfig(config)
        validateToken(token)
        val encoded = Uri.encode(token)
        val pin = valid.commandPin.lowercase(Locale.ROOT)
        val value = if (on) 1 else 0
        request("${valid.baseUrl}/external/api/update?token=$encoded&$pin=$value")
    }

    private fun readInt(baseUrl: String, token: String, pin: String): Int? {
        val encoded = Uri.encode(token)
        val wirePin = pin.lowercase(Locale.ROOT)
        val body = request("${normalizeBaseUrl(baseUrl)}/external/api/get?token=$encoded&$wirePin")
        return parseIntValue(body, wirePin)
    }

    private fun parseIntValue(raw: String, pin: String): Int? {
        val value = raw.trim()
        if (value.isEmpty()) return null
        val scalar = try {
            when {
                value.startsWith("{") -> {
                    val json = JSONObject(value)
                    sequenceOf(pin, pin.uppercase(Locale.ROOT), "value").mapNotNull { key ->
                        if (json.has(key)) json.opt(key)?.toString() else null
                    }.firstOrNull().orEmpty()
                }
                value.startsWith("[") -> JSONArray(value).opt(0)?.toString().orEmpty()
                else -> value.trim('"')
            }
        } catch (_: Exception) {
            value.trim('"')
        }
        return scalar.trim().toIntOrNull()
    }

    private fun Int.toBooleanState(): Boolean? = when (this) {
        0 -> false
        1 -> true
        else -> null
    }

    private fun validateToken(token: String) {
        require(token.length in 12..128 && token.none { it.isWhitespace() }) {
            "Tokenul Blynk lipsește sau nu are un format valid."
        }
    }

    /** Strict HTTPS, redirects disabled, no caching, bounded response size. */
    private fun request(urlValue: String): String {
        val connection = URL(urlValue).openConnection() as? HttpsURLConnection
            ?: error("Conexiunea HTTPS Blynk nu este disponibilă.")
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = 8_000
            connection.readTimeout = 8_000
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.setRequestProperty("Accept", "text/plain, application/json")
            connection.setRequestProperty("Cache-Control", "no-store")
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                val result = StringBuilder()
                val buffer = CharArray(512)
                while (true) {
                    val count = reader.read(buffer)
                    if (count < 0) break
                    if (result.length + count > 4_096) error("Răspuns Blynk prea mare.")
                    result.append(buffer, 0, count)
                }
                result.toString()
            }.orEmpty()
            if (code == 308 || code in 300..399) {
                error("Regiunea Blynk nu corespunde serverului configurat. Verifică domeniul din Blynk Console.")
            }
            if (code !in 200..299) {
                val detail = runCatching { JSONObject(body).optJSONObject("error")?.optString("message") }.getOrNull()
                error(detail?.takeIf { it.isNotBlank() } ?: "Blynk a răspuns cu HTTP $code.")
            }
            return body
        } finally {
            connection.disconnect()
        }
    }
}
