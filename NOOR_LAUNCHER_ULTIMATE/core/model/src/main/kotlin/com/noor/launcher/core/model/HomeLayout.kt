package com.noor.launcher.core.model

/** Where an item lives on the launcher surface. */
sealed interface ItemContainer {
    /** The bottom dock. */
    data object Dock : ItemContainer

    /** A home page; [page] is 0-based among the *app* pages (the main page is not a grid). */
    data class Page(val page: Int) : ItemContainer

    /** Inside a folder. */
    data class Folder(val folderId: Long) : ItemContainer
}

/** One persisted item on the launcher surface. */
sealed interface HomeItem {
    val id: Long
    val container: ItemContainer
    val position: Int

    data class App(
        override val id: Long,
        override val container: ItemContainer,
        override val position: Int,
        val appKey: AppKey,
    ) : HomeItem

    data class Folder(
        override val id: Long,
        override val container: ItemContainer,
        override val position: Int,
        val title: String,
        val apps: List<AppKey>,
    ) : HomeItem
}
