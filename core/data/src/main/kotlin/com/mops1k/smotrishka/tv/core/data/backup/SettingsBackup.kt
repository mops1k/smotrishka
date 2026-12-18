package com.mops1k.smotrishka.tv.core.data.backup

import com.google.gson.annotations.SerializedName
import com.mops1k.smotrishka.tv.core.data.AspectMode
import com.mops1k.smotrishka.tv.core.data.AudioLanguage
import com.mops1k.smotrishka.tv.core.data.PlayerSettingsStore
import com.mops1k.smotrishka.tv.core.data.VideoQuality

/**
 * Переносимые настройки приложения: то, что жалко потерять при переустановке.
 *
 * Файл содержит источник в открытом виде (ссылку, код или логин-пароль): после удаления
 * приложения ключ Android Keystore исчезает, и зашифровать секреты нечем.
 *
 * @param schema версия схемы файла;
 * @param exportedAtMillis когда файл сохранён;
 * @param source активный источник каналов;
 * @param player настройки плеера;
 * @param guides гиды XMLTV;
 * @param favorites избранные каналы;
 * @param vod медиатека: портал и её избранное;
 * @param update настройки обновления приложения.
 */
data class SettingsBackup(
    @SerializedName("schema") val schema: Int = SCHEMA_VERSION,
    @SerializedName("exportedAtMillis") val exportedAtMillis: Long = 0L,
    @SerializedName("source") val source: Source? = null,
    @SerializedName("player") val player: Player = Player(),
    @SerializedName("guides") val guides: List<Guide> = emptyList(),
    @SerializedName("favorites") val favorites: List<String> = emptyList(),
    @SerializedName("vod") val vod: Vod? = null,
    @SerializedName("update") val update: Update = Update(),
) {

    /**
     * Источник каналов в плоском виде.
     *
     * @param kind тип: `m3u`, `file`, `iedem` или `xtream`;
     * @param url адрес плейлиста или файла;
     * @param name имя источника;
     * @param code короткий код провайдера;
     * @param server сервер Xtream;
     * @param username логин Xtream;
     * @param password пароль Xtream.
     */
    data class Source(
        @SerializedName("kind") val kind: String,
        @SerializedName("url") val url: String? = null,
        @SerializedName("name") val name: String? = null,
        @SerializedName("code") val code: String? = null,
        @SerializedName("server") val server: String? = null,
        @SerializedName("username") val username: String? = null,
        @SerializedName("password") val password: String? = null,
    )

    /**
     * Настройки плеера и программы передач.
     *
     * @param bufferSeconds буфер вперёд;
     * @param osdHideSeconds сколько секунд меню плеера видно без действий;
     * @param videoQuality потолок качества;
     * @param recoveryDelaySeconds потолок паузы между попытками восстановления потока;
     * @param audioLanguage язык звука;
     * @param dataSaver экономия трафика;
     * @param watchNextEnabled лента «Сейчас идёт»;
     * @param watchNextLimit сколько карточек в ленте;
     * @param epgWindowHours окно программы передач;
     * @param archiveDepthHours глубина архива;
     * @param aspectMode режим кадра;
     * @param directStream прямой поток или собственный буфер.
     */
    data class Player(
        @SerializedName("bufferSeconds") val bufferSeconds: Int = PlayerSettingsStore.DEFAULT_BUFFER_SECONDS,
        @SerializedName("osdHideSeconds") val osdHideSeconds: Int = PlayerSettingsStore.DEFAULT_OSD_HIDE_SECONDS,
        @SerializedName("videoQuality") val videoQuality: String = VideoQuality.AUTO.name,
        @SerializedName("recoveryDelaySeconds") val recoveryDelaySeconds: Int = PlayerSettingsStore.DEFAULT_RECOVERY_DELAY_SECONDS,
        @SerializedName("audioLanguage") val audioLanguage: String = AudioLanguage.RUSSIAN.name,
        @SerializedName("dataSaver") val dataSaver: Boolean = false,
        @SerializedName("watchNextEnabled") val watchNextEnabled: Boolean = PlayerSettingsStore.DEFAULT_WATCH_NEXT_ENABLED,
        @SerializedName("watchNextLimit") val watchNextLimit: Int = PlayerSettingsStore.DEFAULT_WATCH_NEXT_LIMIT,
        @SerializedName("epgWindowHours") val epgWindowHours: Int = PlayerSettingsStore.DEFAULT_EPG_WINDOW_HOURS,
        @SerializedName("archiveDepthHours") val archiveDepthHours: Int = PlayerSettingsStore.DEFAULT_ARCHIVE_DEPTH_HOURS,
        @SerializedName("aspectMode") val aspectMode: String = AspectMode.FIT.name,
        @SerializedName("directStream") val directStream: Boolean = true,
    )

    /**
     * Гид XMLTV.
     *
     * @param url адрес гида;
     * @param name имя для настроек.
     */
    data class Guide(
        @SerializedName("url") val url: String,
        @SerializedName("name") val name: String = "",
    )

    /**
     * Медиатека в файле настроек.
     *
     * Ключ портала лежит в файле открыто — по тем же причинам, что и код провайдера:
     * после удаления приложения ключ Android Keystore исчезает, и зашифровать его нечем.
     * Файл бэкапа считается секретом.
     *
     * @param url адрес портала;
     * @param key ключ портала;
     * @param favorites избранные карточки.
     */
    data class Vod(
        @SerializedName("url") val url: String? = null,
        @SerializedName("key") val key: String? = null,
        @SerializedName("favorites") val favorites: List<Favorite> = emptyList(),
    )

    /**
     * Избранная карточка медиатеки в плоском виде.
     *
     * @param titleId идентификатор карточки на портале;
     * @param title название;
     * @param year год выпуска;
     * @param posterUrl большой постер;
     * @param previewPosterUrl превью для сетки;
     * @param description описание;
     * @param kind вид карточки (`STREAM`/`MULTISTREAM`);
     * @param durationSeconds длительность;
     * @param isFhd признак Full HD;
     * @param is4k признак 4K;
     * @param isHdr признак HDR;
     * @param ageLimit возрастное ограничение;
     * @param addedAtMillis когда добавили в избранное.
     */
    data class Favorite(
        @SerializedName("titleId") val titleId: Int,
        @SerializedName("title") val title: String,
        @SerializedName("year") val year: Int? = null,
        @SerializedName("posterUrl") val posterUrl: String? = null,
        @SerializedName("previewPosterUrl") val previewPosterUrl: String? = null,
        @SerializedName("description") val description: String? = null,
        @SerializedName("kind") val kind: String = "STREAM",
        @SerializedName("durationSeconds") val durationSeconds: Long? = null,
        @SerializedName("isFhd") val isFhd: Boolean = false,
        @SerializedName("is4k") val is4k: Boolean = false,
        @SerializedName("isHdr") val isHdr: Boolean = false,
        @SerializedName("ageLimit") val ageLimit: Int? = null,
        @SerializedName("addedAtMillis") val addedAtMillis: Long = 0L,
    )

    /**
     * Настройки обновления приложения.
     *
     * @param includePrereleases предлагать пререлизы;
     * @param wifiOnly проверять и скачивать автоматически только по Wi-Fi.
     */
    data class Update(
        @SerializedName("includePrereleases") val includePrereleases: Boolean = false,
        @SerializedName("wifiOnly") val wifiOnly: Boolean = true,
    )

    companion object {
        /**
         * Текущая версия схемы файла.
         *
         * Секция медиатеки (`vod`) добавлена аддитивно и версию не поднимает: кодек требует
         * точного совпадения версии, и подъём отверг бы уже сохранённые файлы.
         */
        const val SCHEMA_VERSION = 1

        /** Префикс имени файла настроек. */
        const val FILE_PREFIX = "smotrishka-settings"
    }
}
