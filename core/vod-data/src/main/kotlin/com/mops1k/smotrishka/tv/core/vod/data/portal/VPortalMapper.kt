package com.mops1k.smotrishka.tv.core.vod.data.portal

import com.google.gson.JsonObject
import com.mops1k.smotrishka.tv.core.vod.domain.VodCatalogPage
import com.mops1k.smotrishka.tv.core.vod.domain.VodTitleDetails
import com.mops1k.smotrishka.tv.core.vod.domain.model.VodCategory
import com.mops1k.smotrishka.tv.core.vod.domain.model.VodCategoryId
import com.mops1k.smotrishka.tv.core.vod.domain.model.VodEpisode
import com.mops1k.smotrishka.tv.core.vod.domain.model.VodEpisodeNumber
import com.mops1k.smotrishka.tv.core.vod.domain.model.VodQuality
import com.mops1k.smotrishka.tv.core.vod.domain.model.VodStream
import com.mops1k.smotrishka.tv.core.vod.domain.model.VodTitle
import com.mops1k.smotrishka.tv.core.vod.domain.model.VodTitleId
import com.mops1k.smotrishka.tv.core.vod.domain.model.VodTitleKind

/**
 * Разбор ответов портала в доменные модели.
 *
 * Разбор намеренно терпимый: API приватное и недокументированное, поэтому отсутствующее поле
 * даёт значение по умолчанию, а не исключение. Элемент без `fid` или без названия
 * пропускается — показать его всё равно нечем. Поле неверного типа, наоборот, даёт
 * [VodMappingException], которую адаптеры переводят в `VodFailure.BadFormat`.
 */

/** Элементы каталога или поиска, кроме служебного маркера страницы. */
internal fun JsonObject.toTitles(): List<VodTitle> =
    itemsObjects()
        .filterNot { it.itemType() == TYPE_NEXT }
        .mapNotNull { it.toTitle() }

/** Признак продолжения списка: маркер `next` с полем `request.offset`. */
internal fun JsonObject.toNextOffset(): Int? =
    itemsObjects()
        .firstOrNull { it.itemType() == TYPE_NEXT }
        ?.objectField(FIELD_REQUEST)
        ?.intField(FIELD_OFFSET)

/** Категории из корневого ответа. */
internal fun JsonObject.toCategories(): List<VodCategory> =
    itemsObjects()
        .filter { it.itemType() == TYPE_CATEGORY }
        .mapNotNull { item ->
            // В корневом ответе идентификатор категории лежит внутри request, а не рядом с title.
            val id = item.objectField(FIELD_REQUEST)?.intField(FIELD_FID)
                ?: item.intField(FIELD_FID)
                ?: return@mapNotNull null
            val title = item.stringField(FIELD_TITLE) ?: return@mapNotNull null
            VodCategory(id = VodCategoryId(id), title = title, total = null)
        }

/** Страница каталога вместе с курсором и общим числом карточек. */
internal fun JsonObject.toCatalogPage(): VodCatalogPage = VodCatalogPage(
    titles = toTitles(),
    nextOffset = toNextOffset(),
    total = intField(FIELD_COUNT),
)

/**
 * Детали карточки: поток фильма либо серии сезона.
 *
 * Портал отдаёт либо один элемент (вариант качества того же фильма), либо список серий
 * с названиями «Серия N». Сезоны вкладываются отдельными карточками, поэтому других
 * вложенных уровней не бывает.
 *
 * @param fallback карточка из списка — источник названия, постера и года, если портал их не повторил;
 * @param listTitleId идентификатор, по которому карточку запросили.
 */
internal fun JsonObject.toTitleDetails(
    fallback: VodTitle,
    listTitleId: VodTitleId,
): VodTitleDetails {
    val elements = itemsObjects()
    val episodeLike = elements.firstOrNull()?.stringField(FIELD_TITLE)
        ?.startsWith(EPISODE_PREFIX, ignoreCase = true) == true

    val episodes = if (episodeLike || elements.size > 1) {
        elements.mapIndexedNotNull { index, item ->
            item.toEpisode(fallbackId = listTitleId, fallbackNumber = index + 1)
        }
    } else {
        emptyList()
    }

    // Одиночный фильм отдаёт поток полями самого ответа (`url`, `variants`, `duration`),
    // а сезон — сериями внутри `items`. Поэтому сначала серии, потом поток ответа.
    val stream = if (episodes.isEmpty()) {
        elements.firstOrNull()?.toStream() ?: toStream()
    } else {
        null
    }

    return VodTitleDetails(
        title = fallback.copy(kind = if (episodes.isNotEmpty()) VodTitleKind.MULTISTREAM else fallback.kind),
        stream = stream,
        episodes = episodes,
    )
}

/** Поля одного элемента списка в доменную карточку. */
internal fun JsonObject.toTitle(): VodTitle? {
    val id = intField(FIELD_FID) ?: return null
    val title = stringField(FIELD_TITLE) ?: return null
    return VodTitle(
        id = VodTitleId(id),
        title = title,
        year = intField(FIELD_YEAR)?.takeIf { it > 0 },
        posterUrl = stringField(FIELD_IMAGE),
        previewPosterUrl = stringField(FIELD_IMAGE_SMALL),
        description = stringField(FIELD_DESCRIPTION),
        kind = if (itemType() == TYPE_MULTISTREAM) VodTitleKind.MULTISTREAM else VodTitleKind.STREAM,
        durationSeconds = longField(FIELD_DURATION)?.takeIf { it > 0L },
        isFhd = flag(FIELD_FHD),
        is4k = flag(FIELD_4K),
        isHdr = flag(FIELD_HDR),
        ageLimit = intField(FIELD_AGE_LIMIT)?.takeIf { it > 0 },
    )
}

/** Поток из элемента: адрес, варианты качества и длительность. */
internal fun JsonObject.toStream(): VodStream? {
    val url = stringField(FIELD_URL) ?: return null
    return VodStream(
        url = url,
        qualities = objectField(FIELD_VARIANTS)?.toQualityMap().orEmpty(),
        durationSeconds = longField(FIELD_DURATION)?.takeIf { it > 0L },
    )
}

/** Серия сезона из элемента `multistream`. */
private fun JsonObject.toEpisode(fallbackId: VodTitleId, fallbackNumber: Int): VodEpisode? {
    val id = intField(FIELD_FID) ?: return null
    val title = stringField(FIELD_TITLE) ?: return null
    val number = EPISODE_NUMBER.find(title)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: fallbackNumber
    return VodEpisode(
        number = VodEpisodeNumber(number),
        id = VodTitleId(id),
        title = title,
        streamUrl = stringField(FIELD_URL),
        qualities = objectField(FIELD_VARIANTS)?.toQualityMap().orEmpty(),
    )
}

/** Варианты качества: незнакомые ключи отбрасываются. */
internal fun JsonObject.toQualityMap(): Map<VodQuality, String> =
    entrySet().mapNotNull { (key, value) ->
        val quality = VodQuality.fromKey(key) ?: return@mapNotNull null
        val url = value.stringOrNull("variants.$key") ?: return@mapNotNull null
        quality to url
    }.toMap()

/** Поле `type` элемента. */
private fun JsonObject.itemType(): String? = stringField(FIELD_TYPE)

/** Булев флаг портала; отсутствие — `false`. */
private fun JsonObject.flag(name: String): Boolean = booleanField(name) ?: false

private const val FIELD_TYPE = "type"
private const val FIELD_FID = "fid"
private const val FIELD_TITLE = "title"
private const val FIELD_YEAR = "year"
private const val FIELD_IMAGE = "img"
private const val FIELD_IMAGE_SMALL = "imglr"
private const val FIELD_DESCRIPTION = "description"
private const val FIELD_DURATION = "duration"
private const val FIELD_URL = "url"
private const val FIELD_VARIANTS = "variants"
private const val FIELD_FHD = "fhd"
private const val FIELD_4K = "4k"
private const val FIELD_HDR = "hdr"
private const val FIELD_AGE_LIMIT = "agelimit"
private const val FIELD_COUNT = "count"
private const val FIELD_REQUEST = "request"
private const val FIELD_OFFSET = "offset"

private const val TYPE_CATEGORY = "category"
private const val TYPE_MULTISTREAM = "multistream"
private const val TYPE_NEXT = "next"
private const val EPISODE_PREFIX = "Серия"

private val EPISODE_NUMBER = Regex("(\\d+)")
