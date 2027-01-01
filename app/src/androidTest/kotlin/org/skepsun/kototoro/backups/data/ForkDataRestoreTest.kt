package org.skepsun.kototoro.backups.data

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject

/** Everything the app keeps in its own stores has to come back from a backup on a clean install. */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class ForkDataRestoreTest {

	@get:Rule
	var hiltRule = HiltAndroidRule(this)

	@Inject
	lateinit var backupRepository: BackupRepository

	private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

	@Before
	fun setUp() = hiltRule.inject()

	@Test
	fun forkStoresSurviveBackupAndRestore() = runBlocking {
		val stores = FORK_BACKUP_STORES.associateWith { context.getSharedPreferences(it, Context.MODE_PRIVATE) }
		stores.forEach { (name, prefs) ->
			prefs.edit().clear().putString("note", name).putStringSet("set", setOf("ru")).putLong("at", 5L).commit()
		}
		val expected = stores.mapValues { it.value.all }
		val file = File(context.cacheDir, "fork-data.zip")
		ZipOutputStream(file.outputStream()).use { backupRepository.createBackup(it, null) }
		stores.values.forEach { it.edit().clear().commit() }

		ZipInputStream(file.inputStream()).use {
			backupRepository.restoreBackup(
				input = it,
				sections = setOf(org.skepsun.kototoro.backups.domain.BackupSection.AMURATSU),
				progress = null,
				restoreMode = BackupRepository.RestoreMode.SNAPSHOT_REPLACE,
			)
		}

		assertEquals(expected, stores.mapValues { it.value.all })
		file.delete()
		Unit
	}
}
