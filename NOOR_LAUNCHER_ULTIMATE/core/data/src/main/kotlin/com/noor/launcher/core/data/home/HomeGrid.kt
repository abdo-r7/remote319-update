package com.noor.launcher.core.data.home

import javax.inject.Inject
import javax.inject.Singleton

/**
 * Grid capacity of one home page as last measured by the home screen (columns × rows that fit
 * the current window). Shared so that "Add to Home" from the App Library fills pages exactly
 * like the home screen does.
 */
@Singleton
class HomeGrid @Inject constructor() {
    @Volatile
    var pageCapacity: Int = DEFAULT_PAGE_CAPACITY
        set(value) {
            field = value.coerceAtLeast(1)
        }

    companion object {
        /** 4 columns × 6 rows, used until the home screen has measured itself. */
        const val DEFAULT_PAGE_CAPACITY = 24
    }
}
