package id.ransapos.pos

import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

data class ApiResult(
    val ok: Boolean,
    val statusCode: Int,
    val json: JSONObject?,
    val errorMessage: String?
) {
    val data: JSONObject? get() = json?.optJSONObject("data")
    val message: String? get() = json?.stringOrNull("message")
    val code: String? get() = json?.stringOrNull("code")
}

class PosApiClient(private val storage: PrinterStorage) {
    fun get(path: String): ApiResult = request("GET", path, null)

    fun post(path: String, body: JSONObject? = null): ApiResult = request("POST", path, body)

    fun put(path: String, body: JSONObject? = null): ApiResult = request("PUT", path, body)

    private fun request(method: String, path: String, body: JSONObject?): ApiResult {
        val baseUrl = storage.getServerUrl().trimEnd('/')
        val fullUrl = "$baseUrl/pos/native-api$path"
        var conn: HttpURLConnection? = null
        return try {
            val url = URL(fullUrl)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 15_000
                readTimeout = 25_000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "RansaPOS-Android/${BuildConfig.VERSION_NAME}")

                storage.getAuthToken()?.takeIf { it.isNotBlank() }?.let { token ->
                    setRequestProperty("Authorization", "Bearer $token")
                }
                storage.getDeviceToken()?.takeIf { it.isNotBlank() }?.let { devToken ->
                    setRequestProperty("X-Pos-Device-Token", devToken)
                }

                if (body != null && (method == "POST" || method == "PUT")) {
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    doOutput = true
                    OutputStreamWriter(outputStream, Charsets.UTF_8).use { writer ->
                        writer.write(body.toString())
                        writer.flush()
                    }
                } else if (method == "POST" || method == "PUT") {
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    doOutput = true
                    OutputStreamWriter(outputStream, Charsets.UTF_8).use { writer ->
                        writer.write("{}")
                        writer.flush()
                    }
                }
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val rawText = if (stream != null) {
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            } else {
                ""
            }

            val parsedJson = try {
                if (rawText.trimStart().startsWith("{")) JSONObject(rawText) else null
            } catch (_: Exception) {
                null
            }

            val ok = code in 200..299 && (parsedJson?.optBoolean("success", true) ?: true)
            val errMsg = if (!ok) extractErrorMessage(parsedJson, code, rawText) else null

            ApiResult(ok = ok, statusCode = code, json = parsedJson, errorMessage = errMsg)
        } catch (e: Exception) {
            ApiResult(
                ok = false,
                statusCode = 0,
                json = null,
                errorMessage = "Tidak bisa terhubung ke server. Periksa internet, lalu coba lagi."
            )
        } finally {
            conn?.disconnect()
        }
    }

    private fun extractErrorMessage(json: JSONObject?, code: Int, rawText: String): String {
        if (json != null) {
            val errorsObj = json.optJSONObject("errors")
            if (errorsObj != null) {
                val keys = errorsObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val firstMsg = errorsObj.optJSONArray(key)?.optString(0)
                    if (!firstMsg.isNullOrBlank()) return firstMsg
                }
            }
            val msg = json.optString("message", "").ifBlank { json.optString("error", "") }
            if (msg.isNotBlank()) return msg
        }
        return when (code) {
            401 -> "Sesi login habis. Silakan login ulang."
            403 -> "Anda tidak memiliki izin untuk aksi ini."
            404 -> "Endpoint atau data tidak ditemukan (404)."
            419 -> "Sesi kadaluarsa (419). Silakan muat ulang."
            500 -> "Terjadi kesalahan di server (500)."
            else -> if (rawText.isNotBlank() && rawText.length < 180) rawText else "Request gagal (HTTP $code)"
        }
    }
}
