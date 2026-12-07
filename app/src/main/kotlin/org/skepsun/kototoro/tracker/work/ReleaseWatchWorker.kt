package org.skepsun.kototoro.tracker.work

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.work.*
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.skepsun.kototoro.R
import org.skepsun.kototoro.core.model.getTitle
import org.skepsun.kototoro.core.nav.AppRouter
import org.skepsun.kototoro.core.parser.ContentDataRepository
import org.skepsun.kototoro.core.parser.ContentRepository
import org.skepsun.kototoro.details.ui.model.DetailsOrigin
import org.skepsun.kototoro.parsers.model.Content
import org.skepsun.kototoro.parsers.util.runCatchingCancellable
import org.skepsun.kototoro.video.domain.resolveVideoCandidates

internal data class ReleaseWatch(val number: Float, val volume: Int?, val voice: String) {
    fun key(content: Content): String {
        val name = listOf(content.id, content.source.name, number, volume, voice.lowercase()).joinToString("|")
        return "release-watch-" + UUID.nameUUIDFromBytes(name.toByteArray())
    }
}

class ReleaseWatchWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    @EntryPoint @InstallIn(SingletonComponent::class)
    interface Dependencies {
        fun watchContent(): ContentDataRepository
        fun watchSources(): ContentRepository.Factory
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val key = inputData.getString("key") ?: return@withContext Result.failure()
        val prefs = applicationContext.getSharedPreferences(STORE, Context.MODE_PRIVATE)
        if (!prefs.contains(key)) return@withContext Result.success()
        val dep = EntryPointAccessors.fromApplication(applicationContext, Dependencies::class.java)
        val id = inputData.getLong("content", 0)
        val number = inputData.getFloat("number", -1f)
        val volume = inputData.getInt("volume", -1)
        val voice = inputData.getString("voice").orEmpty()
        val hit = withTimeoutOrNull(35_000) { runCatchingCancellable {
            val work = dep.watchContent().findContentById(id, withChapters = false) ?: return@runCatchingCancellable null
            val repo = dep.watchSources().create(work.source)
            val matches = repo.getDetails(work).chapters.orEmpty().filter { it.number == number && (volume < 0 || it.volume == volume) }
            val chapter = matches.firstOrNull { chapter ->
                voice.isEmpty() || listOfNotNull(chapter.scanlator, chapter.branch).any { it.equals(voice, true) } ||
                    repo.resolveVideoCandidates(chapter).any { candidate ->
                        candidate.audioTracks.any { it.lang.equals(voice, true) }
                    }
            }
            chapter?.let { work to it }
        }.getOrNull() } ?: return@withContext Result.success()
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(STORE, applicationContext.getString(R.string.release_watches),
            NotificationManager.IMPORTANCE_DEFAULT))
        if (!manager.areNotificationsEnabled() || manager.getNotificationChannel(STORE)?.importance == NotificationManager.IMPORTANCE_NONE)
            return@withContext Result.success()
        if (!prefs.contains(key) || isStopped) return@withContext Result.success()
        val (work, chapter) = hit
        val intent = AppRouter.detailsIntent(applicationContext, DetailsOrigin.LocalMangaId(id))
        val pending = PendingIntent.getActivity(applicationContext, key.hashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val label = listOfNotNull(chapter.volumeString(), chapter.numberString(), voice.ifBlank { null },
            work.source.getTitle(applicationContext)).joinToString(" · ")
        manager.notify(key, 1, NotificationCompat.Builder(applicationContext, STORE).setSmallIcon(R.drawable.ic_stat_book_plus)
            .setContentTitle(work.title).setContentText(label).setContentIntent(pending).setAutoCancel(true).build())
        prefs.edit().remove(key).apply()
        WorkManager.getInstance(applicationContext).cancelUniqueWork(key)
        Result.success()
    }

    companion object {
        internal const val STORE = "amuratsu_release_watches"
        internal suspend fun toggle(context: Context, content: Content, watch: ReleaseWatch): Boolean = withContext(Dispatchers.IO) {
            val deps = EntryPointAccessors.fromApplication(context.applicationContext, Dependencies::class.java)
            val work = deps.watchContent().storeContentAndReturn(content, replaceExisting = false)
            val key = watch.key(content)
            val prefs = context.getSharedPreferences(STORE, Context.MODE_PRIVATE)
            val manager = WorkManager.getInstance(context)
            if (prefs.contains(key)) {
                manager.cancelUniqueWork(key).await()
                prefs.edit().remove(key).commit()
                return@withContext false
            }
            val request = PeriodicWorkRequestBuilder<ReleaseWatchWorker>(6, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setInputData(workDataOf("key" to key, "content" to work.id, "number" to watch.number,
                    "volume" to (watch.volume ?: -1), "voice" to watch.voice)).build()
            prefs.edit().putBoolean(key, true).commit()
            try { manager.enqueueUniquePeriodicWork(key, ExistingPeriodicWorkPolicy.KEEP, request).await() }
            catch (e: Exception) { prefs.edit().remove(key).apply(); throw e }
            true
        }
    }
}
