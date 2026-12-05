package com.noor.launcher.core.datastore

/** The type of a stored setting, under the short [tag] a backup file names it by. */
enum class StoredType(val tag: String) {
    BOOLEAN("b"),
    INT("i"),
    LONG("l"),
    DOUBLE("d"),
    STRING("s"),
    STRING_SET("ss"),
    ;

    companion object {
        fun fromTag(tag: String): StoredType? = entries.firstOrNull { it.tag == tag }
    }
}

/**
 * One setting in a backup file: its [key], its [type] and its [value], a Boolean, Int, Long, Double,
 * String or Set of Strings.
 */
data class StoredSetting(val key: String, val type: StoredType, val value: Any) {
    /**
     * The value is of [type] and of a size a setting holds. An alarm's sound must be one of the
     * phone's sounds (a `content:` address), never a file path.
     */
    internal fun isAcceptable(): Boolean = when (type) {
        StoredType.BOOLEAN -> value is Boolean
        StoredType.INT -> value is Int
        StoredType.LONG -> value is Long
        StoredType.DOUBLE -> value is Double && value.isFinite()
        StoredType.STRING -> value is String && value.length <= MAX_TEXT &&
            (!key.endsWith(SOUND_SUFFIX) || value.startsWith("content://"))
        StoredType.STRING_SET -> value is Set<*> && value.size <= MAX_SET_SIZE &&
            value.all { it is String && it.length <= MAX_TEXT }
    }

    companion object {
        const val MAX_TEXT = 2_000
        const val MAX_SET_SIZE = 64
        private const val SOUND_SUFFIX = ".sound_uri"
    }
}
