package com.noor.launcher.core.testing

import app.cash.turbine.ReceiveTurbine

/** Skips emissions until one matches [predicate] (state flows emit intermediate states). */
suspend fun <T> ReceiveTurbine<T>.awaitUntil(predicate: (T) -> Boolean): T {
    while (true) {
        val item = awaitItem()
        if (predicate(item)) return item
    }
}
