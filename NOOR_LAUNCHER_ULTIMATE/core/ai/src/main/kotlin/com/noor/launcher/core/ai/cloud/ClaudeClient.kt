package com.noor.launcher.core.ai.cloud

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URI

/**
 * Talks to the Claude API over HTTPS: one instance for the app. [baseUrl] is the API's, or a local
 * server's in tests; [pause] waits between attempts.
 */
class ClaudeClient(
    private val baseUrl: String = ClaudeApi.BASE_URL,
    private val pause: suspend (Long) -> Unit = { delay(it) },
) {

    /**
     * Sends the streaming Messages request [body] and gives each server-sent event to [onEvent],
     * on a background thread, as it arrives, until `message_stop`. A passing failure (a 429 that
     * isn't the spend limit, a 5xx, a 529) is tried again up to [MAX_RETRIES] times before the
     * reply starts, after the wait the API asks for when that is short; once events have arrived
     * nothing is sent again, so no reply is shown twice.
     *
     * @throws CloudException when there is no answer, or an error event ends the reply.
     * Cancelling closes the connection at once.
     */
    suspend fun stream(apiKey: String, body: JSONObject, betas: List<String>, onEvent: (JSONObject) -> Unit) {
        val bytes = body.toString().toByteArray(Charsets.UTF_8)
        call(apiKey, "POST", ClaudeApi.MESSAGES_PATH, bytes, betas) { connection ->
            val events = SseReader(connection.inputStream)
            while (true) {
                currentCoroutineContext().ensureActive()
                val data = events.next() ?: break
                val event = runCatching { JSONObject(data) }.getOrNull() ?: continue
                if (event.optString("type") == "error") throw CloudException(failureOf(event.optJSONObject("error"), status = null))
                onEvent(event)
                if (event.optString("type") == "message_stop") break
            }
        }
    }

    /**
     * Whether [apiKey] can use [modelId]: null if it can, otherwise why not. Reads the model's
     * description, which costs nothing.
     */
    suspend fun check(apiKey: String, modelId: String): CloudFailure? = try {
        call(apiKey, "GET", ClaudeApi.modelPath(modelId), body = null, betas = emptyList()) { connection ->
            connection.inputStream.use { it.readBytes() }
        }
        null
    } catch (e: CloudException) {
        e.failure
    }

    private suspend fun <T> call(
        apiKey: String,
        method: String,
        path: String,
        body: ByteArray?,
        betas: List<String>,
        read: suspend (HttpURLConnection) -> T,
    ): T {
        var attempt = 0
        while (true) {
            val connection = open(apiKey, method, path, betas)
            val outcome = coroutineScope {
                // A blocking read only stops when its connection closes: close it when cancelled.
                val closer = launch {
                    try {
                        awaitCancellation()
                    } finally {
                        connection.disconnect()
                    }
                }
                try {
                    withContext(Dispatchers.IO) { exchange(connection, body, attempt, read) }
                } finally {
                    closer.cancel()
                }
            }
            when (outcome) {
                is Attempt.Done -> return outcome.value
                is Attempt.Retry -> {
                    pause(outcome.waitMs)
                    attempt++
                }
            }
        }
    }

    private suspend fun <T> exchange(
        connection: HttpURLConnection,
        body: ByteArray?,
        attempt: Int,
        read: suspend (HttpURLConnection) -> T,
    ): Attempt<T> = try {
        if (body != null) {
            connection.doOutput = true
            connection.setFixedLengthStreamingMode(body.size)
            connection.outputStream.use { it.write(body) }
        }
        val status = connection.responseCode
        if (status in 200..299) {
            Attempt.Done(read(connection))
        } else {
            val failure = failureOf(errorOf(connection), status)
            val wait = retryWait(connection, attempt)
            if (failure.passing && attempt < MAX_RETRIES && wait != null) Attempt.Retry(wait) else throw CloudException(failure)
        }
    } catch (e: CloudException) {
        throw e
    } catch (e: SocketTimeoutException) {
        currentCoroutineContext().ensureActive()
        throw CloudException(CloudFailure.TIMEOUT, e)
    } catch (e: IOException) {
        currentCoroutineContext().ensureActive()
        throw CloudException(CloudFailure.OFFLINE, e)
    }

    private fun open(apiKey: String, method: String, path: String, betas: List<String>): HttpURLConnection =
        (URI(baseUrl + path).toURL().openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            useCaches = false
            setRequestProperty("x-api-key", apiKey)
            setRequestProperty("anthropic-version", ClaudeApi.VERSION)
            if (betas.isNotEmpty()) setRequestProperty("anthropic-beta", betas.joinToString(","))
            setRequestProperty("content-type", "application/json")
            setRequestProperty("accept", if (method == "POST") "text/event-stream" else "application/json")
            setRequestProperty("user-agent", USER_AGENT)
        }

    private fun errorOf(connection: HttpURLConnection): JSONObject? = runCatching {
        connection.errorStream?.use { JSONObject(it.readBytes().toString(Charsets.UTF_8)).optJSONObject("error") }
    }.getOrNull()

    /** The API's `retry-after` when it is short enough to wait for; otherwise 1 s, then 2 s. */
    private fun retryWait(connection: HttpURLConnection, attempt: Int): Long? {
        val asked = connection.getHeaderField("retry-after")?.trim()?.toDoubleOrNull()
            ?: return BACKOFF_MS shl attempt
        val ms = (asked * 1000).toLong().coerceAtLeast(0)
        return ms.takeIf { it <= MAX_RETRY_WAIT_MS }
    }

    private sealed interface Attempt<out T> {
        data class Done<T>(val value: T) : Attempt<T>
        data class Retry(val waitMs: Long) : Attempt<Nothing>
    }

    companion object {
        const val MAX_RETRIES = 2
        private const val BACKOFF_MS = 1_000L
        private const val MAX_RETRY_WAIT_MS = 10_000L
        private const val CONNECT_TIMEOUT_MS = 15_000

        /** Between two bytes of a reply; the API sends pings while the model thinks. */
        private const val READ_TIMEOUT_MS = 120_000
        private const val USER_AGENT = "NOOR-Launcher (Android)"

        /** From the HTTP status, the error's `type` and its `details.error_code`; never its message. */
        fun failureOf(error: JSONObject?, status: Int?): CloudFailure {
            val type = error?.optString("type").orEmpty()
            val code = error?.optJSONObject("details")?.optString("error_code").orEmpty()
            return when {
                code == "enforced_spend_limit_reached" -> CloudFailure.SPEND_LIMIT
                status == 401 || type == "authentication_error" -> CloudFailure.BAD_KEY
                status == 402 || type == "billing_error" -> CloudFailure.BILLING
                status == 403 || type == "permission_error" -> CloudFailure.FORBIDDEN
                status == 404 || type == "not_found_error" -> CloudFailure.MODEL_UNAVAILABLE
                status == 413 || type == "request_too_large" -> CloudFailure.TOO_LARGE
                status == 429 || type == "rate_limit_error" -> CloudFailure.RATE_LIMITED
                status == 529 || type == "overloaded_error" -> CloudFailure.OVERLOADED
                status == 504 || type == "timeout_error" -> CloudFailure.TIMEOUT
                status == 400 || type == "invalid_request_error" -> CloudFailure.BAD_REQUEST
                else -> CloudFailure.SERVER
            }
        }
    }
}

/** Server-sent events: each call returns the next event's data (its JSON), or null at the end. */
internal class SseReader(input: InputStream) {
    private val reader = BufferedReader(InputStreamReader(input, Charsets.UTF_8))

    fun next(): String? {
        val data = StringBuilder()
        var hasData = false
        while (true) {
            val line = reader.readLine() ?: return if (hasData) data.toString() else null
            when {
                line.isEmpty() -> if (hasData) return data.toString()
                line.startsWith("data:") -> {
                    if (hasData) data.append('\n')
                    data.append(line.substring(DATA.length).removePrefix(" "))
                    hasData = true
                }
                // "event:", "id:", "retry:" and ":" comments: an event's type is in its data too.
                else -> Unit
            }
        }
    }

    private companion object {
        const val DATA = "data:"
    }
}
