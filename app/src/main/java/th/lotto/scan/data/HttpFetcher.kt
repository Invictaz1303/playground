package th.lotto.scan.data

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/** Non-2xx HTTP answer. */
class HttpStatusException(val statusCode: Int, val url: String) : IOException("HTTP $statusCode for $url")

/**
 * Minimal blocking HTTP client abstraction so the repository can be unit-tested with a fake.
 * Implementations block the calling thread: call from Dispatchers.IO only.
 */
interface HttpFetcher {
    /** GET [url] and return the body as UTF-8 text. @throws IOException on failure, [HttpStatusException] on non-2xx. */
    @Throws(IOException::class)
    fun get(url: String): String

    /** POST [jsonBody] (Content-Type: application/json) and return the body as UTF-8 text. Same errors as [get]. */
    @Throws(IOException::class)
    fun postJson(url: String, jsonBody: String): String
}

/** [HttpFetcher] on java.net.HttpURLConnection (no third-party HTTP library). */
class UrlConnectionHttpFetcher(
    private val connectTimeoutMillis: Int = 10_000,
    private val readTimeoutMillis: Int = 15_000,
) : HttpFetcher {

    override fun get(url: String): String = request(url, null)

    override fun postJson(url: String, jsonBody: String): String = request(url, jsonBody)

    private fun request(url: String, jsonBody: String?): String {
        val connection = URL(url).openConnection() as? HttpURLConnection
            ?: throw IOException("Not an HTTP URL: $url")
        try {
            connection.connectTimeout = connectTimeoutMillis
            connection.readTimeout = readTimeoutMillis
            connection.instanceFollowRedirects = true
            connection.useCaches = false
            connection.setRequestProperty("Accept", "application/json, text/plain, */*")
            connection.setRequestProperty("User-Agent", USER_AGENT)
            if (jsonBody != null) {
                val bytes = jsonBody.toByteArray(Charsets.UTF_8)
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.setFixedLengthStreamingMode(bytes.size)
                connection.outputStream.use { it.write(bytes) }
            } else {
                connection.requestMethod = "GET"
            }
            val status = connection.responseCode
            if (status !in 200..299) {
                try {
                    connection.errorStream?.close()
                } catch (ignored: IOException) {
                    // Nothing useful to do: the status code is what matters.
                }
                throw HttpStatusException(status, url)
            }
            return connection.inputStream.use { readCapped(it) }
        } catch (e: IOException) {
            throw e
        } catch (e: RuntimeException) {
            // e.g. SecurityException (no INTERNET permission) or a platform bug: surface as an I/O failure.
            throw IOException("Request failed for $url", e)
        } finally {
            connection.disconnect()
        }
    }

    private fun readCapped(input: InputStream): String {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            out.write(buffer, 0, read)
            if (out.size() > MAX_BODY_BYTES) throw IOException("Response body too large")
        }
        val text = String(out.toByteArray(), Charsets.UTF_8)
        return if (text.startsWith("\uFEFF")) text.substring(1) else text
    }

    private companion object {
        const val MAX_BODY_BYTES: Int = 4 * 1024 * 1024
        const val USER_AGENT: String = "Mozilla/5.0 (Linux; Android) LottoScan/1.0"
    }
}
