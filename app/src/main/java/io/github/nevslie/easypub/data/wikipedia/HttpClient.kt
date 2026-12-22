package io.github.nevslie.easypub.data.wikipedia

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import java.net.HttpURLConnection
import java.net.URL

class HttpResponse(val code: Int, val body: ByteArray) {
    val text: String get() = body.decodeToString()
}

/** Als Interface, damit sich die Abfragelogik ohne Netz testen lässt. */
fun interface HttpClient {
    /** Wirft eine [java.io.IOException], wenn keine Antwort ankommt. */
    suspend fun get(url: String): HttpResponse
}

/** Für die wenigen kleinen Anfragen reicht [HttpURLConnection], eine HTTP-Bibliothek ist nicht nötig. */
class UrlConnectionHttpClient(private val userAgent: String) : HttpClient {

    override suspend fun get(url: String): HttpResponse = runInterruptible(Dispatchers.IO) {
        require(url.startsWith("https://")) { "Nur HTTPS ist erlaubt" }
        // Weiterleitungen folgt HttpURLConnection selbst, aber nie von HTTPS auf HTTP.
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("User-Agent", userAgent)
            val code = connection.responseCode
            // Bei Fehlern interessiert nur der Code.
            val body = if (code == 200) connection.inputStream.use { it.readBytes() } else ByteArray(0)
            HttpResponse(code, body)
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val TIMEOUT_MS = 10_000
    }
}
