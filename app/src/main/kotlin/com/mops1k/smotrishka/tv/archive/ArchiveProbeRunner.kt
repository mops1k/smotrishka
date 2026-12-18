package com.mops1k.smotrishka.tv.archive

import android.util.Log
import com.mops1k.smotrishka.tv.core.data.CatalogStore
import com.mops1k.smotrishka.tv.core.data.PlayerSettingsStore
import com.mops1k.smotrishka.tv.core.model.Channel
import com.mops1k.smotrishka.tv.core.playlist.ArchiveRequest
import com.mops1k.smotrishka.tv.core.playlist.ArchiveUrlBuilder
import com.mops1k.smotrishka.tv.core.playlist.ArchiveUrlResult
import com.mops1k.smotrishka.tv.ui.player.PlayerHttp
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.time.Instant

/**
 * Проверяет, отдаёт ли провайдер архив по каждому каналу.
 *
 * Значок архива в списке опирается на этот результат: тег `tvg-rec` в плейлисте бывает
 * недостоверным (провайдер заявляет глубину, но отдаёт пустой плейлист). Проверка дешёвая —
 * качается только текст плейлиста, сегменты не запрашиваются. Адрес строится общим
 * [ArchiveUrlBuilder] с учётом режима catchup, а запрос уходит с заголовками канала.
 *
 * @param catalogStore каталог каналов;
 * @param settingsStore хранилище результата проверки.
 */
@Singleton
class ArchiveProbeRunner @Inject constructor(
    private val catalogStore: CatalogStore,
    private val settingsStore: PlayerSettingsStore,
) {

    private val archiveUrlBuilder = ArchiveUrlBuilder()

    /**
     * Запускает проверку, если она не выполнялась сутки.
     *
     * @param nowMillis текущее время, миллисекунды эпохи.
     */
    suspend fun runIfStale(nowMillis: Long = System.currentTimeMillis()) {
        val lastAt = settingsStore.archiveVerifiedAt.first()
        if (lastAt != 0L && nowMillis - lastAt < STALE_MILLIS) return
        run()
    }

    /** Проверяет архив по всем каналам с заявленной глубиной. */
    suspend fun run() = withContext(Dispatchers.IO) {
        val channels = catalogStore.playlist().channels
            .filter { it.archive != null }
        if (channels.isEmpty()) return@withContext

        val now = Instant.ofEpochSecond(System.currentTimeMillis() / 1000)
        val start = now.minusSeconds(PROBE_OFFSET_SECONDS)
        val verified = mutableSetOf<String>()

        channels.chunked(PARALLEL).forEach { chunk ->
            coroutineScope {
                chunk.map { channel ->
                    async { channel.id.value.takeIf { hasArchive(channel, start, now) } }
                }.awaitAll().filterNotNull().let { verified += it }
            }
        }

        settingsStore.saveArchiveVerified(verified, System.currentTimeMillis())
        Log.d(
            "SmotrishkaSync",
            "archive probe: проверено=${channels.size} подтверждено=${verified.size}",
        )
    }

    /** Есть ли архив у канала: первый сегмент ответа должен быть в запрошенном окне. */
    private fun hasArchive(channel: Channel, start: Instant, now: Instant): Boolean = runCatching {
        val archiveUrl = (
            archiveUrlBuilder.build(
                ArchiveRequest(
                    streamUrl = channel.streamUrl,
                    archive = channel.archive,
                    programmeStart = start,
                    programmeEnd = now,
                    now = now,
                ),
            ) as? ArchiveUrlResult.Available
        )?.url ?: return false
        val request = PlayerHttp.request(archiveUrl, channel.headers).build()
        val body = PlayerHttp.client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) "" else response.body?.string().orEmpty()
        }
        val first = FIRST_SEGMENT.find(body)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: return false
        // Метка времени сегмента в миллисекундах: сравниваем с запрошенной секундой.
        kotlin.math.abs(first / 1000 - start.epochSecond) <= TOLERANCE_SECONDS
    }.getOrDefault(false)

    private companion object {
        /** Сколько каналов проверяем одновременно. */
        const val PARALLEL = 8

        /** Насколько назад запрашиваем архив при проверке. */
        const val PROBE_OFFSET_SECONDS = 1800L

        /** Допустимое расхождение первой метки с запрошенным временем. */
        const val TOLERANCE_SECONDS = 600L

        /** Через сколько повторяем проверку. */
        const val STALE_MILLIS = 24L * 60L * 60L * 1000L

        /** Метка времени в имени архивного сегмента (`/<epochMillis>.ts`). */
        val FIRST_SEGMENT = Regex("""/(\d{13})\.ts""")
    }
}
