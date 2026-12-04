package com.noor.launcher.catalog

import android.content.ComponentName
import android.view.ViewGroup
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The debug catalog is declared in the debug manifest and opens. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CatalogActivityTest {

    @Test
    fun `is declared in debug builds`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val info = context.packageManager.getActivityInfo(ComponentName(context, CatalogActivity::class.java), 0)
        assertThat(info.exported).isTrue()
    }

    @Test
    fun `opens and shows the catalog`() {
        ActivityScenario.launch(CatalogActivity::class.java).use { scenario ->
            assertThat(scenario.state).isEqualTo(Lifecycle.State.RESUMED)
            scenario.onActivity { activity ->
                val content = activity.findViewById<ViewGroup>(android.R.id.content)
                assertThat(content.childCount).isEqualTo(1)
            }
        }
    }
}
