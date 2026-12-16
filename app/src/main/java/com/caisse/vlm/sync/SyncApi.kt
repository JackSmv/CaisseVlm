package com.caisse.vlm.sync

import com.caisse.vlm.i18n.L10n
import com.caisse.vlm.R
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

/** Exchange with the Google Apps Script (one request = upload + download). */
fun interface SyncApi {
    fun exchange(url: String, body: JSONObject): JSONObject
}

/** [offline]: the server is unreachable (no internet); changes stay queued. */
class SyncException(message: String, val offline: Boolean = false) : Exception(message)

private val OFFLINE get() = L10n.string(R.string.sync_offline)

class HttpSyncApi : SyncApi {
    override fun exchange(url: String, body: JSONObject): JSONObject {
        val conn = try {
            URL(url).openConnection() as HttpURLConnection
        } catch (e: Exception) {
            throw SyncException(L10n.string(R.string.sync_bad_url))
        }
        try {
            conn.requestMethod = "POST"
            conn.doOutput = true
            // Apps Script answers with a redirect to googleusercontent.com: follow it.
            conn.instanceFollowRedirects = true
            conn.connectTimeout = 20_000
            conn.readTimeout = 60_000
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw SyncException(L10n.string(R.string.sync_http_error, code))
            return try {
                JSONObject(text)
            } catch (e: JSONException) {
                throw SyncException(L10n.string(R.string.sync_unexpected))
            }
        } catch (e: SyncException) {
            throw e
        } catch (e: UnknownHostException) {
            throw SyncException(OFFLINE, offline = true)
        } catch (e: ConnectException) {
            throw SyncException(OFFLINE, offline = true)
        } catch (e: NoRouteToHostException) {
            throw SyncException(OFFLINE, offline = true)
        } catch (e: SocketTimeoutException) {
            throw SyncException(L10n.string(R.string.sync_timeout), offline = true)
        } catch (e: IOException) {
            throw SyncException(L10n.string(R.string.sync_network_error, e.message ?: e.javaClass.simpleName))
        } finally {
            conn.disconnect()
        }
    }
}
