package com.mops1k.smotrishka.tv.ui.programme

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mops1k.smotrishka.tv.core.data.CatalogStore
import com.mops1k.smotrishka.tv.core.data.EpgProvider
import com.mops1k.smotrishka.tv.core.data.PlayerSettingsStore
import com.mops1k.smotrishka.tv.core.model.ChannelId
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import com.mops1k.smotrishka.tv.core.data.runCatchingCancellable

/**
 * Экран программы канала: что было, что идёт и что будет.
 *
 * @param catalogStore каталог каналов;
 * @param epgProvider единственный вход к телепрограмме;
 * @param clock текущее время (подменяется в тестах);
 * @param savedStateHandle аргументы навигации (id канала).
 */
@HiltViewModel
class ProgrammeViewModel @Inject constructor(
    private val catalogStore: CatalogStore,
    private val settingsStore: PlayerSettingsStore,
    private val clock: Clock,
    private val epgProvider: EpgProvider,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val channelId = savedStateHandle.get<String>(ARG_CHANNEL_ID).orEmpty()

    private val _state = MutableStateFlow<ProgrammeUiState>(ProgrammeUiState.Loading)

    /** Состояние экрана. */
    val state: StateFlow<ProgrammeUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch { _state.value = buildState() }
    }

    /**
     * Пересобирает состояние.
     *
     * Экран зовёт его по таймеру: передача сменяется по ходу эфира, и «сейчас» должно
     * переехать на новую строку (замечание Александра 09.11.2026).
     */
    fun refresh() {
        viewModelScope.launch { _state.value = buildState() }
    }

    private suspend fun buildState(): ProgrammeUiState = runCatchingCancellable {
        val channel = catalogStore.playlist().channels.firstOrNull { it.id == ChannelId(channelId) }
            ?: return@runCatchingCancellable ProgrammeUiState.Error("Канал не найден в плейлисте")

        val now = clock.instant()
        val depthHours = settingsStore.archiveDepthHours.first()
        // Список программы показывает передачи на всю глубину архива, а не только сутки назад.
        val backHours = maxOf(EpgProvider.SCHEDULE_BACK_HOURS, depthHours.toLong())
        // Гид, сдвиг и окно — один вход провайдера: экран не считает их сам.
        val programmes = epgProvider.schedule(
            channel = channel,
            from = now.minus(backHours, ChronoUnit.HOURS),
            to = now.plus(EpgProvider.SCHEDULE_FORWARD_HOURS, ChronoUnit.HOURS),
            now = now,
        )
        // Связь канала с гидом и его передачи разрешает один вход провайдера: отдельный
        // предварительный epgId не нужен, пустой список и есть отсутствие программы.
        if (programmes.isEmpty()) {
            return@runCatchingCancellable ProgrammeUiState.Error("Для этого канала нет программы передач")
        }

        ProgrammeUiState.Content(
            channelId = channel.id,
            channelName = channel.name,
            logoUrl = channel.logoUrl,
            items = programmes.map { programme ->
                ProgrammeUi(
                    title = programme.title,
                    description = programme.description,
                    start = programme.start,
                    end = programme.end,
                    isCurrent = !programme.start.isAfter(now) && programme.end.isAfter(now),
                    isPast = !programme.end.isAfter(now),
                    inArchive = ArchiveAvailability.available(
                        end = programme.end,
                        now = now,
                        depthHours = if (channel.archive != null) depthHours else 0,
                    ),
                )
            },
        )
    }.getOrElse { error ->
        ProgrammeUiState.Error("Не удалось прочитать программу: ${error.message ?: "неизвестная ошибка"}")
    }

    companion object {
        /** Имя аргумента навигации с id канала. */
        const val ARG_CHANNEL_ID = "channelId"
    }
}
