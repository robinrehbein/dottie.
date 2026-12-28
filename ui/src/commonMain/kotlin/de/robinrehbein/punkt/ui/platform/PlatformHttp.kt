package de.robinrehbein.punkt.ui.platform

data class HttpResponse(val statusCode: Int, val body: String)

expect suspend fun httpRequest(
    method: String,
    url: String,
    headers: Map<String, String> = emptyMap(),
    body: String? = null
): HttpResponse
