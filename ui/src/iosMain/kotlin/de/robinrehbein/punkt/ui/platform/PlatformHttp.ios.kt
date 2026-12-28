@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package de.robinrehbein.punkt.ui.platform

import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.NSData
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSURLSession
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.dataTaskWithRequest
import platform.Foundation.setHTTPBody
import platform.Foundation.setHTTPMethod
import platform.Foundation.setValue

actual suspend fun httpRequest(
    method: String,
    url: String,
    headers: Map<String, String>,
    body: String?
): HttpResponse = suspendCancellableCoroutine { cont ->
    val nsUrl = NSURL.URLWithString(url) ?: run {
        cont.resumeWithException(IllegalArgumentException("Invalid URL: $url"))
        return@suspendCancellableCoroutine
    }
    val request = NSMutableURLRequest.requestWithURL(nsUrl).apply {
        setTimeoutInterval(8.0)
        if (method.equals("PATCH", ignoreCase = true)) {
            setHTTPMethod("POST")
            setValue("PATCH", forHTTPHeaderField = "X-HTTP-Method-Override")
        } else {
            setHTTPMethod(method.uppercase())
        }
        headers.forEach { (k, v) -> setValue(v, forHTTPHeaderField = k) }
        if (body != null) {
            val bytes = body.encodeToByteArray()
            val nsData = bytes.usePinned { pinned ->
                NSData.create(bytes = pinned.addressOf(0), length = bytes.size.toULong())
            }
            setHTTPBody(nsData)
        }
    }
    val task = NSURLSession.sharedSession.dataTaskWithRequest(request) { data, response, error ->
        if (error != null) {
            if (cont.isActive) cont.resumeWithException(RuntimeException(error.localizedDescription))
            return@dataTaskWithRequest
        }
        val code = (response as? NSHTTPURLResponse)?.statusCode?.toInt() ?: 0
        val text = if (data != null && data.length > 0uL) {
            NSString.create(data = data, encoding = NSUTF8StringEncoding)?.toString().orEmpty()
        } else {
            ""
        }
        if (cont.isActive) cont.resume(HttpResponse(code, text))
    }
    cont.invokeOnCancellation { task.cancel() }
    task.resume()
}
