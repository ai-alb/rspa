package app.rsmusa.data

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI

/** A site's answer; [body] is empty unless [code] is [Web.OK]. */
data class WebReply(val code: Int, val body: String, val retryAfter: String?)

/** One request to a lyrics site. Uses the network: not for the main thread. */
object Web {
    const val OK = HttpURLConnection.HTTP_OK
    const val TOO_MANY = 429
    private const val TIMEOUT_MS = 10_000
    private const val MAX_BYTES = 2_000_000
    /** The longest a whole answer may take; the read timeout is per read only. */
    const val MAX_ANSWER_MS = 60_000L

    /** A GET, or a POST of [form] when it is given. */
    fun ask(address: String, headers: Map<String, String>, form: String? = null): WebReply {
        val link = URI.create(address).toURL().openConnection() as HttpURLConnection
        try {
            link.connectTimeout = TIMEOUT_MS
            link.readTimeout = TIMEOUT_MS
            headers.forEach { (name, value) -> link.setRequestProperty(name, value) }
            if (form != null) {
                link.requestMethod = "POST"
                link.doOutput = true
                link.outputStream.use { it.write(form.toByteArray(Charsets.UTF_8)) }
            }
            val code = link.responseCode
            val body = if (code == OK) read(link) else ""
            return WebReply(code, body, link.getHeaderField("Retry-After"))
        } finally {
            link.disconnect()
        }
    }

    private fun read(link: HttpURLConnection): String = link.inputStream.use { input ->
        val all = ByteArrayOutputStream()
        val part = ByteArray(16 * 1024)
        val started = System.nanoTime()
        while (true) {
            if (System.nanoTime() - started > MAX_ANSWER_MS * 1_000_000) throw IOException("answer too slow")
            val n = input.read(part)
            if (n < 0) break
            if (all.size() + n > MAX_BYTES) throw IOException("answer too big")
            all.write(part, 0, n)
        }
        all.toString("UTF-8")
    }
}
