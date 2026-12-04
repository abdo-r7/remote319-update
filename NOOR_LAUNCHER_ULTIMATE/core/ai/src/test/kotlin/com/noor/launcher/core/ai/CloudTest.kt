package com.noor.launcher.core.ai

import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.ai.FakeClaude.Companion.blockStart
import com.noor.launcher.core.ai.FakeClaude.Companion.blockStop
import com.noor.launcher.core.ai.FakeClaude.Companion.end
import com.noor.launcher.core.ai.FakeClaude.Companion.error
import com.noor.launcher.core.ai.FakeClaude.Companion.start
import com.noor.launcher.core.ai.FakeClaude.Companion.text
import com.noor.launcher.core.ai.FakeClaude.Companion.thinking
import com.noor.launcher.core.ai.FakeClaude.Companion.toolUse
import com.noor.launcher.core.ai.cloud.ClaudeClient
import com.noor.launcher.core.ai.cloud.CloudException
import com.noor.launcher.core.ai.cloud.CloudFailure
import com.noor.launcher.core.ai.cloud.StreamedReply
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The Claude API's wire format as NOOR speaks it, against a local stand-in. */
@RunWith(RobolectricTestRunner::class)
class CloudTest {
    private val api = FakeClaude()
    private val waits = mutableListOf<Long>()
    private val client = ClaudeClient(api.url) { waits += it }

    @After
    fun close() = api.close()

    private fun replyOf(events: List<JSONObject>) = StreamedReply().apply { events.forEach(::accept) }

    @Test
    fun `a streamed reply keeps every block as it came, thinking and its signature included`() {
        val reply = replyOf(listOf(start()) + thinking(0, "sig-a") + text(1, "السلام ", "عليكم") + end("end_turn"))
        assertThat(reply.complete).isTrue()
        assertThat(reply.stopReason).isEqualTo("end_turn")
        assertThat(reply.model).isEqualTo("claude-opus-5-5")
        assertThat(reply.text()).isEqualTo("السلام عليكم")
        val content = reply.message().getJSONArray("content")
        assertThat(content.length()).isEqualTo(2)
        assertThat(content.getJSONObject(0).toString()).isEqualTo("""{"type":"thinking","thinking":"","signature":"sig-a"}""")
        assertThat(content.getJSONObject(1).getString("text")).isEqualTo("السلام عليكم")
    }

    @Test
    fun `after a fallback the declined model's tool calls are neither run nor sent back, its text stays`() {
        val fallback = JSONObject().put("type", "fallback").put("from", JSONObject().put("model", "claude-opus-5-5"))
            .put("to", JSONObject().put("model", "claude-opus-5"))
        val reply = replyOf(
            listOf(start()) + thinking(0, "declined") + text(1, "Part ") +
                toolUse(2, "toolu_old", "tasks_list", "{}") +
                listOf(blockStart(3, fallback), blockStop(3)) + thinking(4, "served") + text(5, "two") +
                toolUse(6, "toolu_new", "tasks_list", "{}") + end("tool_use"),
        )
        val types = reply.message().getJSONArray("content").let { c -> (0 until c.length()).map { c.getJSONObject(it).getString("type") } }
        assertThat(types).containsExactly("text", "fallback", "thinking", "text", "tool_use").inOrder()
        assertThat(reply.toolCalls().map { it.id }).containsExactly("toolu_new")
        assertThat(reply.text()).isEqualTo("Part two")
    }

    @Test
    fun `a tool input that isn't JSON is kept raw for the model and sent back as an empty object`() {
        val reply = replyOf(listOf(start()) + toolUse(0, "toolu_1", "open_app", """{"name": "Wh""", """ats"App"}""") + end("tool_use"))
        val call = reply.toolCalls().single()
        assertThat(call.input).isNull()
        assertThat(call.raw).isEqualTo("""{"name": "Whats"App"}""")
        val block = reply.message().getJSONArray("content").getJSONObject(0)
        assertThat(block.getJSONObject("input").length()).isEqualTo(0)

        assertThat(StreamedReply.strictObject("""{"a": 1} trailing""")).isNull()
        assertThat(StreamedReply.strictObject("[1]")).isNull()
        assertThat(StreamedReply.strictObject("""{"surah": 2, "from_ayah": 255}""")!!.getInt("surah")).isEqualTo(2)
        assertThat(StreamedReply.strictObject("")!!.length()).isEqualTo(0)
    }

    @Test
    fun `requests carry the key, the API version and the beta, and the stream is read to its end`() = runBlocking {
        api.enqueue(FakeClaude.textReply("Hi"))
        val reply = StreamedReply()
        client.stream("sk-ant-test-key-0000000000", JSONObject().put("model", "claude-opus-5-5"), listOf("server-side-fallback-2026-07-01"), reply::accept)
        assertThat(reply.text()).isEqualTo("Hi")
        val request = api.requests.single()
        assertThat(request.method).isEqualTo("POST")
        assertThat(request.path).isEqualTo("/v1/messages")
        assertThat(request.headers["x-api-key"]).isEqualTo("sk-ant-test-key-0000000000")
        assertThat(request.headers["anthropic-version"]).isEqualTo("2026-10-21")
        assertThat(request.headers["anthropic-beta"]).isEqualTo("server-side-fallback-2026-07-01")
        assertThat(request.json().getString("model")).isEqualTo("claude-opus-5-5")
    }

    @Test
    fun `an overloaded API is tried again before the reply starts, at most twice`() = runBlocking {
        api.enqueue(
            FakeClaude.Reply.Status(529, error("overloaded_error"), mapOf("retry-after" to "3")),
            FakeClaude.Reply.Status(500, error("api_error")),
            FakeClaude.textReply("ok"),
        )
        val reply = StreamedReply()
        client.stream("sk-ant-test-key-0000000000", JSONObject(), emptyList(), reply::accept)
        assertThat(reply.text()).isEqualTo("ok")
        assertThat(api.requests).hasSize(3)
        assertThat(waits).containsExactly(3_000L, 2_000L).inOrder()

        repeat(3) { api.enqueue(FakeClaude.Reply.Status(529, error("overloaded_error"))) }
        val failure = assertThrows(CloudException::class.java) {
            runBlocking { client.stream("sk-ant-test-key-0000000000", JSONObject(), emptyList()) {} }
        }
        assertThat(failure.failure).isEqualTo(CloudFailure.OVERLOADED)
        assertThat(api.requests).hasSize(6)
    }

    @Test
    fun `a bad key, the spend limit and a long wait are not tried again`() = runBlocking {
        api.enqueue(FakeClaude.Reply.Status(401, error("authentication_error")))
        assertThat(runCatching { client.stream("k".repeat(30), JSONObject(), emptyList()) {} }.exceptionOrNull())
            .isInstanceOf(CloudException::class.java)
        api.enqueue(FakeClaude.Reply.Status(429, error("rate_limit_error", "enforced_spend_limit_reached")))
        val spend = runCatching { client.stream("k".repeat(30), JSONObject(), emptyList()) {} }.exceptionOrNull() as CloudException
        assertThat(spend.failure).isEqualTo(CloudFailure.SPEND_LIMIT)
        api.enqueue(FakeClaude.Reply.Status(429, error("rate_limit_error"), mapOf("retry-after" to "60")))
        val limited = runCatching { client.stream("k".repeat(30), JSONObject(), emptyList()) {} }.exceptionOrNull() as CloudException
        assertThat(limited.failure).isEqualTo(CloudFailure.RATE_LIMITED)
        assertThat(api.requests).hasSize(3)
        assertThat(waits).isEmpty()
    }

    @Test
    fun `an error event in the middle of a reply ends it`() = runBlocking {
        api.enqueue(
            FakeClaude.Reply.Stream(
                listOf(start()) + text(0, "Half") +
                    JSONObject().put("type", "error").put("error", error("overloaded_error")),
            ),
        )
        val reply = StreamedReply()
        val failure = runCatching { client.stream("k".repeat(30), JSONObject(), emptyList(), reply::accept) }.exceptionOrNull() as CloudException
        assertThat(failure.failure).isEqualTo(CloudFailure.OVERLOADED)
        assertThat(reply.text()).isEqualTo("Half")
        assertThat(api.requests).hasSize(1)
    }

    @Test
    fun `failures are read from the status, the type and the code, never from the message`() {
        fun f(status: Int?, type: String, code: String? = null) = ClaudeClient.failureOf(error(type, code), status)
        assertThat(f(401, "authentication_error")).isEqualTo(CloudFailure.BAD_KEY)
        assertThat(f(402, "billing_error")).isEqualTo(CloudFailure.BILLING)
        assertThat(f(403, "permission_error")).isEqualTo(CloudFailure.FORBIDDEN)
        assertThat(f(404, "not_found_error")).isEqualTo(CloudFailure.MODEL_UNAVAILABLE)
        assertThat(f(413, "request_too_large")).isEqualTo(CloudFailure.TOO_LARGE)
        assertThat(f(429, "rate_limit_error")).isEqualTo(CloudFailure.RATE_LIMITED)
        assertThat(f(429, "rate_limit_error", "enforced_spend_limit_reached")).isEqualTo(CloudFailure.SPEND_LIMIT)
        assertThat(f(529, "overloaded_error")).isEqualTo(CloudFailure.OVERLOADED)
        assertThat(f(400, "invalid_request_error")).isEqualTo(CloudFailure.BAD_REQUEST)
        assertThat(f(null, "overloaded_error")).isEqualTo(CloudFailure.OVERLOADED)
        assertThat(f(503, "something_new")).isEqualTo(CloudFailure.SERVER)
    }

    @Test
    fun `a key is checked by reading its model, which costs nothing`() = runBlocking {
        api.enqueue(FakeClaude.Reply.Json(JSONObject().put("id", "claude-haiku-5-5").put("type", "model")))
        assertThat(client.check("k".repeat(30), "claude-haiku-5-5")).isNull()
        assertThat(api.requests.single().method).isEqualTo("GET")
        assertThat(api.requests.single().path).isEqualTo("/v1/models/claude-haiku-5-5")
        api.enqueue(FakeClaude.Reply.Status(401, error("authentication_error")))
        assertThat(client.check("k".repeat(30), "claude-haiku-5-5")).isEqualTo(CloudFailure.BAD_KEY)
    }

    @Test
    fun `no server is an offline failure`() = runBlocking {
        val port = api.url.substringAfterLast(':')
        api.close()
        val offline = ClaudeClient("http://127.0.0.1:$port") { }
        assertThat(offline.check("k".repeat(30), "claude-opus-5-5")).isEqualTo(CloudFailure.OFFLINE)
    }
}
