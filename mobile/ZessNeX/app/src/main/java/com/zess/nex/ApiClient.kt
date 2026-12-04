package com.zess.nex

import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/** HTTPS-only API client. Redirects are rejected to prevent accidental downgrade. */
object ApiClient {
    fun normalizeBaseUrl(raw: String): String {
        val value = raw.trim().trimEnd('/')
        val uri = Uri.parse(value)
        require(uri.scheme.equals("https", ignoreCase = true)) {
            "Adresa API trebuie să înceapă cu https://"
        }
        require(!uri.host.isNullOrBlank() && uri.userInfo == null && uri.fragment == null) {
            "Adresa API nu este validă."
        }
        return value
    }

    fun mobileLogin(baseUrl: String, firebaseIdToken: String): JSONObject {
        val body = JSONObject().put("id_token", firebaseIdToken)
        return request(baseUrl, "/api/auth/mobile/login", "POST", null, body)
    }

    fun logout(baseUrl: String, token: String) {
        request(baseUrl, "/api/auth/mobile/logout", "POST", token, JSONObject())
    }

    fun getHomes(baseUrl: String, token: String): JSONArray =
        JSONArray(requestText(baseUrl, "/api/homes", "GET", token, null))

    fun getDevices(baseUrl: String, token: String, homeId: String): JSONArray =
        JSONArray(requestText(baseUrl, "/api/devices/home/${segment(homeId)}", "GET", token, null))

    fun configureController(
        baseUrl: String,
        token: String,
        homeId: String,
        deviceId: String,
        channel: Int = 1,
    ): JSONObject = request(
        baseUrl,
        "/api/power/${segment(homeId)}/controller",
        "POST",
        token,
        JSONObject().put("device_id", deviceId).put("channel", channel),
    )

    fun getPowerState(baseUrl: String, token: String, homeId: String): JSONObject = request(
        baseUrl,
        "/api/power/${segment(homeId)}/controller",
        "GET",
        token,
        null,
    )

    fun setPowerState(baseUrl: String, token: String, homeId: String, state: Boolean): JSONObject =
        request(
            baseUrl,
            "/api/power/${segment(homeId)}/state",
            "POST",
            token,
            JSONObject().put("state", state),
        )

    private fun segment(value: String): String =
        Uri.encode(value)

    private fun request(
        baseUrl: String,
        path: String,
        method: String,
        bearerToken: String?,
        body: JSONObject?,
    ): JSONObject = JSONObject(requestText(baseUrl, path, method, bearerToken, body))

    private fun requestText(
        rawBaseUrl: String,
        path: String,
        method: String,
        bearerToken: String?,
        body: JSONObject?,
    ): String {
        val base = normalizeBaseUrl(rawBaseUrl)
        val url = URL(base + path)
        val connection = url.openConnection() as? HttpsURLConnection
            ?: error("Conexiunea HTTPS nu este disponibilă.")

        try {
            connection.requestMethod = method
            connection.connectTimeout = 8_000
            connection.readTimeout = 10_000
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Cache-Control", "no-store")
            if (!bearerToken.isNullOrBlank()) {
                connection.setRequestProperty("Authorization", "Bearer $bearerToken")
            }
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.outputStream.use { stream ->
                    stream.write(body.toString().toByteArray(Charsets.UTF_8))
                }
            }

            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val detail = runCatching { JSONObject(response).optString("detail") }.getOrNull()
                throw ApiException(code, detail?.takeIf { it.isNotBlank() } ?: "API a răspuns cu HTTP $code.")
            }
            return response
        } finally {
            connection.disconnect()
        }
    }
}

class ApiException(val statusCode: Int, message: String) : IllegalStateException(message)
