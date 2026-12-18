package com.mops1k.smotrishka.tv.core.data

import java.time.Instant

/**
 * Поиск по каталогу каналов и программе передач.
 *
 * Каналы и категории ищутся по названию, передачи — только идущие сейчас по данным
 * [EpgProvider] (с учётом сдвигов гида). Прошедшие, архивные и будущие передачи в выдачу
 * не попадают. Результат-передача указывает на канал каталога, чтобы плеер открыл именно
 * его, а не канал EPG.
 *
 * @param catalogStore хранилище каталога: категории и каналы;
 * @param epgProvider провайдер текущих передач каналов.
 */
class SearchRepository(
    private val catalogStore: CatalogStore,
    private val epgProvider: EpgProvider,
) {

    /**
     * Ищет каналы, категории и текущие передачи по строке.
     *
     * @param raw строка из поля поиска;
     * @param nowMs текущее время в миллисекундах эпохи — по нему выбираются идущие передачи;
     * @return найденные результаты, не больше [MAX_RESULTS].
     */
    suspend fun search(raw: String, nowMs: Long = System.currentTimeMillis()): List<SearchHit> {
        val words = queryWords(raw)
        if (words.isEmpty()) return emptyList()

        val catalog = catalogStore.playlist()
        val categoryNames = catalog.categories.associate { it.id to it.name }
        val channelsById = catalog.channels.associateBy { it.id }
        val catalogHits = buildList {
            catalog.categories
                .filter { matches(it.name, words) }
                .forEach { category ->
                    add(
                        SearchHit(
                            kind = SearchHitKind.CATEGORY,
                            refId = category.id,
                            title = category.name,
                            subtitle = SUBTITLE_CATEGORY,
                        ),
                    )
                }
            catalog.channels
                .filter { matches(it.name, words) }
                .forEach { channel ->
                    add(
                        SearchHit(
                            kind = SearchHitKind.CHANNEL,
                            refId = channel.id.value,
                            title = channel.name,
                            subtitle = channel.categoryId?.let(categoryNames::get).orEmpty(),
                        ),
                    )
                }
        }

        val current = epgProvider.current(
            channels = catalog.channels,
            now = Instant.ofEpochMilli(nowMs),
        )
        val programmeHits = current.mapNotNull { (channelId, programme) ->
            if (!matches(programme.title, words)) return@mapNotNull null
            val channel = channelsById[channelId] ?: return@mapNotNull null
            SearchHit(
                kind = SearchHitKind.PROGRAMME,
                refId = channelId.value,
                title = programme.title,
                subtitle = channel.name,
            )
        }

        return (catalogHits + programmeHits).take(MAX_RESULTS)
    }

    /** Слова запроса: служебные символы отбрасываются, ищем каждое слово по префиксу. */
    private fun queryWords(raw: String): List<String> =
        raw.replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .trim()
            .split(' ')
            .filter { it.isNotEmpty() }

    /**
     * Совпадает ли название с запросом.
     *
     * Правило одно для каналов, категорий и передач: каждое слово запроса должно быть
     * префиксом одного из слов названия без учёта регистра.
     *
     * @param title проверяемое название;
     * @param words слова запроса.
     */
    private fun matches(title: String, words: List<String>): Boolean {
        val titleWords = title
            .split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.isNotEmpty() }
            .map { it.lowercase() }
        return words.all { word ->
            val normalized = word.lowercase()
            titleWords.any { it.startsWith(normalized) }
        }
    }

    private companion object {
        /** Сколько результатов максимум отдаём в оверлей поиска. */
        const val MAX_RESULTS = 60

        /** Подпись категории в выдаче. */
        const val SUBTITLE_CATEGORY = "Категория"
    }
}
