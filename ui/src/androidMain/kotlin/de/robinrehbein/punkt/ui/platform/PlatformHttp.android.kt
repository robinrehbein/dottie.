package de.robinrehbein.punkt.ui.platform

import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

actual suspend fun httpRequest(
    method: String,
    url: String,
    headers: Map<String, String>,
    body: String?
): HttpResponse = withContext(Dispatchers.IO) {
    val conn = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 8_000
        readTimeout = 8_000
        useCaches = false
        // Firestore REST unterstützt X-HTTP-Method-Override: PATCH auf POST.
        if (method.equals("PATCH", ignoreCase = true)) {
            requestMethod = "POST"
            setRequestProperty("X-HTTP-Method-Override", "PATCH")
        } else {
            requestMethod = method.uppercase()
        }
        headers.forEach { (k, v) -> setRequestProperty(k, v) }
    }
    try {
        if (body != null) {
            conn.doOutput = true
            conn.outputStream.use { out -> out.write(body.toByteArray(Charsets.UTF_8)) }
        }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        HttpResponse(code, text)
    } finally {
        conn.disconnect()
    }
}
