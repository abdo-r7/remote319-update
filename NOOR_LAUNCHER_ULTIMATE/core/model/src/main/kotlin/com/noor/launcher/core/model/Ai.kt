package com.noor.launcher.core.model

/**
 * The Claude model NOOR AI's online assistant uses. [apiId] is the exact id the Claude API takes.
 * Server-side fallback (a declined request re-run on another model) is offered for Opus and Sonnet;
 * the API has none for Haiku, and rejects a list of fallback models there.
 */
enum class AiModel(val apiId: String, val serverFallback: Boolean) {
    /** The most capable: the default. */
    OPUS("claude-opus-5-5", serverFallback = true),

    /** Balanced. */
    SONNET("claude-sonnet-5-5", serverFallback = true),

    /** The fastest and least expensive. */
    HAIKU("claude-haiku-5-5", serverFallback = false),
}

/**
 * How much the model may think before it answers: the API's `effort`. NOOR defaults to [FAST]
 * because a home-screen assistant is judged by how soon it answers; thinking counts towards
 * [maxTokens], so the deeper setting gets more room.
 */
enum class AiDepth(val effort: String, val maxTokens: Int) {
    FAST("low", 16_000),
    BALANCED("medium", 16_000),
    DEEP("high", 32_000),
}

/**
 * NOOR AI. The local assistant always works and needs nothing. The online assistant (Claude, by
 * Anthropic) works only when the user turned it on, accepted what it sends ([consentVersion]) and
 * added their own API key, which is kept in the Android Keystore, never in these settings.
 */
data class AiSettings(
    val cloudEnabled: Boolean = false,
    /** The version of the "what is sent" text the user accepted; 0 = never. */
    val consentVersion: Int = 0,
    val model: AiModel = AiModel.OPUS,
    val depth: AiDepth = AiDepth.FAST,
    /** Send what was said as soon as speech ends, instead of leaving it in the box to edit. */
    val voiceAutoSend: Boolean = true,
) {
    /** On, and the current consent text accepted. Whether a key is stored is checked separately. */
    val cloudAllowed: Boolean get() = cloudEnabled && consentVersion >= CONSENT_VERSION

    companion object {
        /** Raise when what the online assistant sends changes: the user is asked again. */
        const val CONSENT_VERSION = 1
    }
}
