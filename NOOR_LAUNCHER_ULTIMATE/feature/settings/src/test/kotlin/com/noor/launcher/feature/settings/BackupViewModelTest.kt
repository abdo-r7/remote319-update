package com.noor.launcher.feature.settings

import android.net.Uri
import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.data.backup.BackupProblem
import com.noor.launcher.core.data.backup.BackupRead
import com.noor.launcher.core.data.backup.ImportResult
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.model.NumeralStyle
import com.noor.launcher.core.testing.FakeBackupRepository
import com.noor.launcher.core.testing.FakeSettingsRepository
import com.noor.launcher.core.testing.MainDispatcherRule
import com.noor.launcher.core.testing.awaitUntil
import com.noor.launcher.core.testing.sampleBackupSummary
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackupViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val file: Uri = Uri.parse("content://com.android.externalstorage.documents/document/primary%3ANOOR-backup.json")
    private val backups = FakeBackupRepository()
    private val settings = FakeSettingsRepository(NoorSettings().let { it.copy(appearance = it.appearance.copy(numerals = NumeralStyle.EASTERN_ARABIC)) })

    private fun viewModel() = BackupViewModel(backups, settings)

    @Test
    fun `a backup written says so, and one Android cannot write says why`() = runTest {
        val vm = viewModel()
        vm.uiState.test {
            vm.export(file)
            assertThat(awaitUntil { it.status != null }.status).isEqualTo(BackupStatus.Exported)
            assertThat(backups.exported).containsExactly(file)

            backups.exportProblem = BackupProblem.UNWRITABLE
            vm.export(file)
            val failed = awaitUntil { it.status is BackupStatus.Failed && it.work == null }
            assertThat(failed.status).isEqualTo(BackupStatus.Failed(BackupProblem.UNWRITABLE))
        }
    }

    @Test
    fun `a backup read is shown first, and restored only when the user agrees`() = runTest {
        val vm = viewModel()
        vm.uiState.test {
            vm.read(file)
            val shown = awaitUntil { it.preview != null }
            assertThat(shown.preview).isEqualTo(sampleBackupSummary())
            assertThat(shown.numerals).isEqualTo(NumeralStyle.EASTERN_ARABIC)
            assertThat(backups.imported).isEmpty()

            backups.result = ImportResult(settings = 118, apps = 22, skippedApps = 2)
            vm.restore()
            val done = awaitUntil { it.status != null }
            assertThat(done.status).isEqualTo(BackupStatus.Imported(skippedApps = 2))
            assertThat(done.preview).isNull()
            assertThat(backups.imported).hasSize(1)
        }
    }

    @Test
    fun `cancelling the preview changes nothing`() = runTest {
        val vm = viewModel()
        vm.uiState.test {
            vm.read(file)
            awaitUntil { it.preview != null }
            vm.dismissPreview()
            assertThat(awaitUntil { it.preview == null }.status).isNull()
            vm.restore()
            assertThat(backups.imported).isEmpty()
        }
    }

    @Test
    fun `a file NOOR cannot use is refused with its reason and no preview`() = runTest {
        backups.read = BackupRead.Failed(BackupProblem.NEWER_VERSION)
        val vm = viewModel()
        vm.uiState.test {
            vm.read(file)
            val refused = awaitUntil { it.status != null }
            assertThat(refused.status).isEqualTo(BackupStatus.Failed(BackupProblem.NEWER_VERSION))
            assertThat(refused.preview).isNull()
        }
    }

    @Test
    fun `an import Android cannot store ends as nothing changed`() = runTest {
        backups.importFails = true
        val vm = viewModel()
        vm.uiState.test {
            vm.read(file)
            awaitUntil { it.preview != null }
            vm.restore()
            val failed = awaitUntil { it.status != null && it.work == null }
            assertThat(failed.status).isEqualTo(BackupStatus.ImportFailed)
            assertThat(failed.preview).isNull()
        }
    }

    @Test
    fun `a phone without a file picker says so`() = runTest {
        val vm = viewModel()
        vm.uiState.test {
            vm.noFilePicker()
            assertThat(awaitUntil { it.status != null }.status).isEqualTo(BackupStatus.NoFilePicker)
        }
    }
}
