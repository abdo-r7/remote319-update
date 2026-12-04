package com.noor.launcher.core.ai.cloud

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener

/**
 * A tool call in a reply. [input] is null when what the model sent ([raw]) isn't a JSON object:
 * with eager input streaming the API passes a tool's input on unchecked, so NOOR checks it.
 */
data class ToolCall(val id: String, val name: String, val input: JSONObject?, val raw: String)

/**
 * One streamed reply, put together from its events (fed in order by [accept], read from any
 * thread). Every content block is kept as the API sent it: the reply goes back into the
 * conversation on later requests, and thinking blocks are valid only unchanged.
 */
class StreamedReply {
    private val blocks = sortedMapOf<Int, JSONObject>()
    private val inputs = mutableMapOf<Int, StringBuilder>()
    private val raws = mutableMapOf<Int, String>()
    private val invalid = mutableSetOf<Int>()

    /** The model that wrote the reply (another one than asked for, after a fallback). */
    var model: String? = null
        @Synchronized get
        private set

    var stopReason: String? = null
        @Synchronized get
        private set

    /** Whether `message_stop` arrived: the reply is all there. */
    var complete: Boolean = false
        @Synchronized get
        private set

    @Synchronized
    fun accept(event: JSONObject) {
        when (event.optString("type")) {
            "message_start" -> model = event.optJSONObject("message")?.optString("model")?.takeIf { it.isNotEmpty() }
            "content_block_start" -> {
                val index = event.optInt("index", -1)
                val block = event.optJSONObject("content_block") ?: return
                val copy = JSONObject(block.toString())
                if (copy.optString("type") == TOOL_USE) inputs[index] = StringBuilder()
                blocks[index] = copy
            }
            "content_block_delta" -> {
                val index = event.optInt("index", -1)
                val block = blocks[index] ?: return
                val delta = event.optJSONObject("delta") ?: return
                when (delta.optString("type")) {
                    "text_delta" -> block.put("text", block.optString("text") + delta.optString("text"))
                    "input_json_delta" -> inputs.getOrPut(index, ::StringBuilder).append(delta.optString("partial_json"))
                    "thinking_delta" -> block.put("thinking", block.optString("thinking") + delta.optString("thinking"))
                    "signature_delta" -> block.put("signature", block.optString("signature") + delta.optString("signature"))
                    "citations_delta" -> delta.optJSONObject("citation")?.let {
                        block.put("citations", (block.optJSONArray("citations") ?: JSONArray()).put(it))
                    }
                }
            }
            "content_block_stop" -> finish(event.optInt("index", -1))
            "message_delta" -> event.optJSONObject("delta")?.let { delta ->
                if (delta.has("stop_reason") && !delta.isNull("stop_reason")) stopReason = delta.optString("stop_reason")
            }
            "message_stop" -> {
                inputs.keys.toList().forEach(::finish)
                complete = true
            }
        }
    }

    /** What the screen shows: the reply's text so far. */
    @Synchronized
    fun text(): String = blocks.values.filter { it.optString("type") == TEXT }.joinToString("") { it.optString("text") }

    @Synchronized
    fun hasToolUse(): Boolean = blocks.values.any { it.optString("type") == TOOL_USE }

    /**
     * The reply as an assistant message, to send back with the conversation. After a fallback in
     * the middle of the reply, the declined model's thinking, tool calls and unknown blocks before
     * the last fallback block are left out (its text stays), and every fallback block stays where
     * it was: the API checks the thinking around it by its position. Blank text blocks, which the
     * API doesn't accept back, are left out.
     */
    @Synchronized
    fun message(): JSONObject {
        inputs.keys.toList().forEach(::finish)
        val content = blocks.values.toList()
        val boundary = content.indexOfLast { it.optString("type") == FALLBACK }
        val kept = content.filterIndexed { i, block ->
            when (block.optString("type")) {
                TEXT -> block.optString("text").isNotBlank()
                FALLBACK -> true
                else -> i > boundary
            }
        }
        return JSONObject().put("role", "assistant").put("content", JSONArray().apply { kept.forEach { put(JSONObject(it.toString())) } })
    }

    /** The tool calls to run: those after the last fallback block (a declined model's calls never run). */
    @Synchronized
    fun toolCalls(): List<ToolCall> {
        inputs.keys.toList().forEach(::finish)
        val content = blocks.entries.toList()
        val boundary = content.indexOfLast { it.value.optString("type") == FALLBACK }
        return content.drop(boundary + 1).filter { it.value.optString("type") == TOOL_USE }.map { (index, block) ->
            ToolCall(
                id = block.optString("id"),
                name = block.optString("name"),
                input = if (index in invalid) null else block.optJSONObject("input"),
                raw = raws[index].orEmpty(),
            )
        }
    }

    /** A tool call's input is complete: parsed strictly, or, if it isn't JSON, sent back as `{}`. */
    private fun finish(index: Int) {
        val raw = inputs.remove(index)?.toString() ?: return
        val block = blocks[index] ?: return
        raws[index] = raw
        val input = strictObject(raw)
        if (input == null) invalid += index
        block.put("input", input ?: JSONObject())
    }

    companion object {
        private const val TEXT = "text"
        private const val TOOL_USE = "tool_use"
        private const val FALLBACK = "fallback"

        /** [text] as a JSON object, with nothing after it; null if it isn't one. An empty input is `{}`. */
        fun strictObject(text: String): JSONObject? {
            if (text.isBlank()) return JSONObject()
            return try {
                val tokener = JSONTokener(text)
                val value = tokener.nextValue() as? JSONObject ?: return null
                value.takeIf { tokener.nextClean() == '\u0000' }
            } catch (e: JSONException) {
                null
            }
        }
    }
}
