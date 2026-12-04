package com.noor.launcher.core.ai

import com.noor.launcher.core.ai.key.KeyCipher
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import org.json.JSONArray
import org.json.JSONObject
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * A stand-in for the Claude API on 127.0.0.1: answers each request with the next scripted
 * response and records what was sent. Nothing leaves the machine.
 */
class FakeClaude : AutoCloseable {
    data class Request(val method: String, val path: String, val headers: Map<String, String>, val body: String) {
        fun json(): JSONObject = JSONObject(body)
    }

    sealed interface Reply {
        /** A stream; with [hangAfter] it stops after that many events and waits until the server closes. */
        data class Stream(val events: List<JSONObject>, val hangAfter: Int? = null) : Reply
        data class Status(val code: Int, val error: JSONObject?, val headers: Map<String, String> = emptyMap()) : Reply
        data class Json(val body: JSONObject) : Reply
    }

    val requests = CopyOnWriteArrayList<Request>()
    private val script = ConcurrentLinkedQueue<Reply>()
    private val closing = CountDownLatch(1)
    private val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)

    val url: String get() = "http://127.0.0.1:${server.address.port}"

    init {
        server.createContext("/") { exchange -> handle(exchange) }
        server.start()
    }

    fun enqueue(vararg replies: Reply) {
        script.addAll(replies)
    }

    private fun handle(exchange: HttpExchange) {
        val body = exchange.requestBody.readBytes().toString(Charsets.UTF_8)
        val headers = exchange.requestHeaders.entries.associate { (k, v) -> k.lowercase() to v.joinToString(",") }
        requests += Request(exchange.requestMethod, exchange.requestURI.path, headers, body)
        when (val reply = script.poll() ?: Reply.Status(500, error("api_error"))) {
            is Reply.Stream -> {
                exchange.responseHeaders.add("content-type", "text/event-stream")
                exchange.sendResponseHeaders(200, 0)
                exchange.responseBody.use { out ->
                    reply.events.forEachIndexed { i, event ->
                        if (reply.hangAfter != null && i == reply.hangAfter) {
                            // As the API does while the model thinks: a ping now and then, until the client goes.
                            try {
                                while (!closing.await(PING_MS, TimeUnit.MILLISECONDS)) {
                                    out.write("event: ping\ndata: {\"type\": \"ping\"}\n\n".toByteArray())
                                    out.flush()
                                }
                            } catch (e: java.io.IOException) {
                                // The client closed the connection.
                            }
                            return
                        }
                        out.write("event: ${event.getString("type")}\ndata: $event\n\n".toByteArray(Charsets.UTF_8))
                        out.flush()
                    }
                }
            }
            is Reply.Status -> {
                reply.headers.forEach { (k, v) -> exchange.responseHeaders.add(k, v) }
                val bytes = (reply.error?.let { JSONObject().put("type", "error").put("error", it) } ?: JSONObject()).toString().toByteArray()
                exchange.sendResponseHeaders(reply.code, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            }
            is Reply.Json -> {
                val bytes = reply.body.toString().toByteArray()
                exchange.sendResponseHeaders(200, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            }
        }
    }

    private val closed = java.util.concurrent.atomic.AtomicBoolean(false)

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        closing.countDown()
        server.stop(0)
    }

    companion object {
        private const val PING_MS = 100L

        fun error(type: String, code: String? = null): JSONObject = JSONObject().put("type", type).put("message", "ignored by NOOR")
            .apply { if (code != null) put("details", JSONObject().put("error_code", code)) }

        fun start(model: String = "claude-opus-5-5"): JSONObject = JSONObject().put("type", "message_start").put(
            "message",
            JSONObject().put("id", "msg_test").put("type", "message").put("role", "assistant").put("model", model)
                .put("content", JSONArray()).put("stop_reason", JSONObject.NULL),
        )

        fun blockStart(index: Int, block: JSONObject): JSONObject =
            JSONObject().put("type", "content_block_start").put("index", index).put("content_block", block)

        fun delta(index: Int, delta: JSONObject): JSONObject =
            JSONObject().put("type", "content_block_delta").put("index", index).put("delta", delta)

        fun textDelta(index: Int, text: String) = delta(index, JSONObject().put("type", "text_delta").put("text", text))

        fun jsonDelta(index: Int, partial: String) = delta(index, JSONObject().put("type", "input_json_delta").put("partial_json", partial))

        fun blockStop(index: Int): JSONObject = JSONObject().put("type", "content_block_stop").put("index", index)

        fun end(stopReason: String): List<JSONObject> = listOf(
            JSONObject().put("type", "message_delta").put("delta", JSONObject().put("stop_reason", stopReason))
                .put("usage", JSONObject().put("output_tokens", 10)),
            JSONObject().put("type", "message_stop"),
        )

        fun thinking(index: Int, signature: String): List<JSONObject> = listOf(
            blockStart(index, JSONObject().put("type", "thinking").put("thinking", "").put("signature", "")),
            delta(index, JSONObject().put("type", "signature_delta").put("signature", signature)),
            blockStop(index),
        )

        fun text(index: Int, vararg parts: String): List<JSONObject> =
            listOf(blockStart(index, JSONObject().put("type", "text").put("text", ""))) +
                parts.map { textDelta(index, it) } + blockStop(index)

        fun toolUse(index: Int, id: String, name: String, vararg partialJson: String): List<JSONObject> =
            listOf(blockStart(index, JSONObject().put("type", "tool_use").put("id", id).put("name", name).put("input", JSONObject()))) +
                partialJson.map { jsonDelta(index, it) } + blockStop(index)

        /** A whole reply: thinking signed [signature], then [text]. */
        fun textReply(text: String, signature: String = "sig-1", stopReason: String = "end_turn"): Reply.Stream =
            Reply.Stream(listOf(start()) + thinking(0, signature) + text(1, *text.chunked(4).toTypedArray()) + end(stopReason))
    }
}

/** Seals by reversing and flipping bits: not plaintext, and nothing like the Keystore's real cipher. */
class FakeKeyCipher : KeyCipher {
    var forgotten = false

    override fun encrypt(plain: ByteArray): ByteArray = plain.reversedArray().map { (it.toInt() xor 0x5A).toByte() }.toByteArray()

    override fun decrypt(sealed: ByteArray): ByteArray = sealed.map { (it.toInt() xor 0x5A).toByte() }.toByteArray().reversedArray()

    override fun forget() {
        forgotten = true
    }
}
