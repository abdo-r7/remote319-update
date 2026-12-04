package com.noor.launcher.core.model

/** A to-do item. NOOR AI adds, lists and completes them; Phase 11 gives them a page and a widget. */
data class NoorTask(
    val id: Long,
    val title: String,
    val done: Boolean,
    /** Epoch milliseconds. */
    val createdAt: Long,
)
