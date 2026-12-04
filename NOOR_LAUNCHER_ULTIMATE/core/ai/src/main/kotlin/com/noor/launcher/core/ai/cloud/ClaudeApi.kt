package com.noor.launcher.core.ai.cloud

/**
 * The Claude API, as NOOR AI calls it: HTTPS through the platform's HttpURLConnection and org.json.
 * The official Java SDK would add about 2.6 MB to the APK for three endpoints (measured; see
 * docs/PROJECT_AUDIT.md), so NOOR speaks the documented wire format itself.
 */
object ClaudeApi {
    const val BASE_URL = "https://api.anthropic.com"
    const val VERSION = "2026-10-21"

    /** A request the model declines is answered by the model Anthropic recommends (Opus and Sonnet only). */
    const val FALLBACK_BETA = "server-side-fallback-2026-07-01"

    const val MESSAGES_PATH = "/v1/messages"

    fun modelPath(modelId: String) = "/v1/models/$modelId"
}

/** Why the online assistant gave no answer, in the terms NOOR explains it to the user. */
enum class CloudFailure {
    /** No connection, or it dropped. */
    OFFLINE,

    /** The API took too long to answer. */
    TIMEOUT,

    /** 401: the key is wrong or was revoked. */
    BAD_KEY,

    /** 402: the account has a billing problem (no credit left). */
    BILLING,

    /** 403: the key isn't allowed to do this. */
    FORBIDDEN,

    /** 404: the chosen model isn't available to this key. */
    MODEL_UNAVAILABLE,

    /** 413: the conversation and its files are too large to send. */
    TOO_LARGE,

    /** 429: too many requests for now. */
    RATE_LIMITED,

    /** 429 `enforced_spend_limit_reached`: the account's monthly spend limit, until it resets. */
    SPEND_LIMIT,

    /** 529: the API is overloaded for now. */
    OVERLOADED,

    /** 5xx, or an error event in the middle of a reply. */
    SERVER,

    /** 400: the API didn't accept the request. */
    BAD_REQUEST,

    /** The reply stopped before it was complete (its length limit in the middle of a tool call, or too many tool rounds). */
    INCOMPLETE,

    /** The key can't be read (the Keystore lost it, for example after a security reset); add it again. */
    KEY_UNREADABLE,

    /** Something went wrong in NOOR itself. */
    UNEXPECTED,
    ;

    /** Worth trying again by itself before anything was shown: a passing state of the API. */
    val passing: Boolean get() = this == RATE_LIMITED || this == OVERLOADED || this == SERVER
}

class CloudException(val failure: CloudFailure, cause: Throwable? = null) : Exception(failure.name, cause)
