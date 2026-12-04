package com.noor.launcher.core.data.apps

import com.noor.launcher.core.database.dao.AppOverrideDao
import com.noor.launcher.core.database.entity.AppOverrideEntity
import com.noor.launcher.core.model.AppCategory
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * The user's corrections to NOOR's automatic categories, one per package. A choice applies to
 * every activity of the package, in every profile, and survives updates of the app.
 */
interface AppCategoryOverrides {
    /** Package name → the category the user chose. */
    val overrides: Flow<Map<String, AppCategory>>

    /** Sets the app's category; `null` returns it to NOOR's automatic choice. */
    suspend fun set(packageName: String, category: AppCategory?)
}

@Singleton
class RoomAppCategoryOverrides @Inject constructor(
    private val dao: AppOverrideDao,
) : AppCategoryOverrides {

    override val overrides: Flow<Map<String, AppCategory>> = dao.observeAll().map { rows ->
        // A row naming a category this version doesn't know (or none) is ignored, not guessed.
        rows.mapNotNull { row -> AppCategory.entries.firstOrNull { it.name == row.category }?.let { row.packageName to it } }.toMap()
    }

    override suspend fun set(packageName: String, category: AppCategory?) {
        if (category == null) dao.delete(packageName) else dao.upsert(AppOverrideEntity(packageName, category.name))
    }
}
