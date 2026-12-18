package com.mops1k.smotrishka.tv.ui.player

import android.graphics.Matrix
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import com.mops1k.smotrishka.tv.core.designsystem.component.LocalReduceMotion
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.Lifecycle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.util.EventLogger
import androidx.media3.ui.PlayerView
import com.mops1k.smotrishka.tv.SessionLog
import com.mops1k.smotrishka.tv.core.data.AspectMode
import com.mops1k.smotrishka.tv.core.data.AudioLanguage
import com.mops1k.smotrishka.tv.core.data.RedactedUrl
import com.mops1k.smotrishka.tv.core.data.VideoQuality
import com.mops1k.smotrishka.tv.ui.common.OverlaySurface
import com.mops1k.smotrishka.tv.ui.common.WithoutFontScale
import com.mops1k.smotrishka.tv.core.model.ChannelId
import com.mops1k.smotrishka.tv.core.model.StreamHeaders
import com.mops1k.smotrishka.tv.ui.home.ProgrammeProgress
import com.mops1k.smotrishka.tv.ui.home.ProgrammeRowUi
import com.mops1k.smotrishka.tv.ui.home.ProgrammeStatus
import com.mops1k.smotrishka.tv.ui.player.osd.ChannelListOverlay
import com.mops1k.smotrishka.tv.ui.player.osd.OsdCircleButton
import com.mops1k.smotrishka.tv.ui.player.osd.PlayerOsdButtons
import com.mops1k.smotrishka.tv.ui.player.osd.PlayerSeekBar
import com.mops1k.smotrishka.tv.ui.player.osd.rememberPlayerOsdFocus
import com.mops1k.smotrishka.tv.ui.player.osd.rememberPlayerClockText
import com.mops1k.smotrishka.tv.ui.player.osd.PlayerOsdTop
import com.mops1k.smotrishka.tv.ui.player.osd.RecentsOverlay
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import com.mops1k.smotrishka.tv.R
import androidx.compose.ui.focus.onFocusChanged
import com.mops1k.smotrishka.tv.core.designsystem.theme.TvColors
import com.mops1k.smotrishka.tv.core.data.runCatchingCancellable

/**
 * Полноэкранный плеер канала.
 *
 * Поведение рассчитано на слабый интернет: поток идёт через OkHttp с увеличенными таймаутами
 * и повторами, буфер впереди берётся из настроек. Картинка стартует сама — пауза ставится
 * только по просьбе пользователя.
 *
 * OSD (название канала, текущая передача и обычные кнопки плеера с иконками) показывается
 * по касанию или кнопке пульта и сам гаснет через несколько секунд. Системные панели скрыты.
 *
 * @param onBack возврат на главный экран;
 * @param viewModel экранная модель.
 */
@Composable
fun PlayerScreen(
    onBack: () -> Unit,
    onGoLive: (ChannelId) -> Unit = {},
    onOpenRecent: (String) -> Unit = {},
    onOpenProgramme: (ChannelId) -> Unit = {},
    onOpenArchive: (ChannelId, Instant) -> Unit = { _, _ -> },
    viewModel: PlayerViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val bufferSeconds by viewModel.bufferSeconds.collectAsStateWithLifecycle()
    val quality by viewModel.videoQuality.collectAsStateWithLifecycle()
    val direct by viewModel.directStream.collectAsStateWithLifecycle(initialValue = true)
    val aspectMode by viewModel.aspectMode.collectAsStateWithLifecycle(initialValue = AspectMode.FIT)
    val recents by viewModel.recents.collectAsStateWithLifecycle(initialValue = emptyList<RecentChannelRef>())
    val favorites by viewModel.favorites.collectAsStateWithLifecycle(initialValue = emptySet<String>())
    val bufferPreferred by viewModel.bufferPreferred.collectAsStateWithLifecycle(initialValue = false)
    val unstable by viewModel.unstable.collectAsStateWithLifecycle(initialValue = false)
    val neighbours by viewModel.neighbours.collectAsStateWithLifecycle(initialValue = null to null)
    val channelsInScope by viewModel.channelsInScope
        .collectAsStateWithLifecycle(initialValue = emptyList<ChannelRef>())
    val schedule by viewModel.schedule
        .collectAsStateWithLifecycle(initialValue = emptyList<ProgrammeRowUi>())
    val osdHideSeconds by viewModel.osdHideSeconds.collectAsStateWithLifecycle()

    // Передача в OSD перепроверяется, пока плеер открыт: иначе к концу передачи остаётся
    // «Программа закончилась» и заполненная полоса.
    LaunchedEffect(Unit) {
        while (true) {
            delay(OSD_PROGRAMME_TICK_MS)
            viewModel.refreshProgramme()
        }
    }
    val recoveryDelaySeconds by viewModel.recoveryDelaySeconds.collectAsStateWithLifecycle()
    val audioLanguage by viewModel.audioLanguage.collectAsStateWithLifecycle()

    // «Назад» обрабатывается одним обработчиком внутри содержимого плеера: он знает,
    // открыт ли оверлей, и сначала закрывает его (замечание Александра 09.11.2026).
    ImmersiveMode()

    Surface(modifier = Modifier.fillMaxSize(), color = Color.Black) {
        when (val current = state) {
            PlayerUiState.Loading -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }

            is PlayerUiState.Error -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(32.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = current.reason,
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                )
                Spacer(Modifier.height(16.dp))
                Button(onClick = onBack) { Text("Назад к каналам") }
            }

            is PlayerUiState.Content -> PlayerContent(
                channel = current,
                bufferSeconds = bufferSeconds,
                quality = quality,
                recoveryDelaySeconds = recoveryDelaySeconds,
                audioLanguage = audioLanguage,
                direct = direct,
                onBack = onBack,
                onOpenProgramme = onOpenProgramme,
                aspectMode = aspectMode,
                onCycleAspect = { viewModel.cycleAspectMode(aspectMode) },
                recents = recents,
                onOpenRecent = onOpenRecent,
                channels = channelsInScope,
                favorites = favorites,
                onToggleFavorite = viewModel::toggleFavorite,
                bufferPreferred = bufferPreferred,
                onRememberBuffered = viewModel::rememberBuffered,
                unstable = unstable,
                onMarkUnstable = viewModel::markUnstable,
                neighbours = neighbours,
                onSwitchChannel = onOpenRecent,
                onGoLive = { onGoLive(current.channelId) },
                onOpenArchive = onOpenArchive,
                schedule = schedule,
                // Момент, который играет: в архиве — начало выбранной передачи.
                playingMoment = viewModel::playingMoment,
                osdHideSeconds = osdHideSeconds,
            )
        }
    }
}

/**
 * Экран канала: видео и OSD поверх него.
 *
 * @param channel данные канала;
 * @param bufferSeconds сколько секунд держать в буфере;
 * @param onBack возврат к списку каналов.
 */
@Composable
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
private fun PlayerContent(
    channel: PlayerUiState.Content,
    bufferSeconds: Int,
    quality: VideoQuality,
    recoveryDelaySeconds: Int,
    audioLanguage: AudioLanguage,
    direct: Boolean,
    onBack: () -> Unit,
    onOpenProgramme: (ChannelId) -> Unit,
    aspectMode: AspectMode,
    onCycleAspect: () -> Unit,
    recents: List<RecentChannelRef>,
    onOpenRecent: (String) -> Unit,
    channels: List<ChannelRef>,
    favorites: Set<String>,
    onToggleFavorite: () -> Unit,
    bufferPreferred: Boolean,
    onRememberBuffered: () -> Unit,
    unstable: Boolean,
    onMarkUnstable: () -> Unit,
    neighbours: Pair<String?, String?>,
    onSwitchChannel: (String) -> Unit,
    onGoLive: () -> Unit,
    onOpenArchive: (ChannelId, Instant) -> Unit,
    schedule: List<ProgrammeRowUi>,
    // Момент, который играет у зрителя: в архиве — начало выбранной передачи.
    playingMoment: () -> Instant,
    // Сколько секунд меню плеера остаётся на экране (значение из настроек).
    osdHideSeconds: Int,
) {
    val context = LocalContext.current
    var recentsVisible by remember { mutableStateOf(false) }
    var channelsVisible by remember { mutableStateOf(false) }
    // Фокус внутри OSD: пока он там, влево/вправо принадлежат кнопкам и полосе программы,
    // иначе корневой обработчик перехватывал их и открывал список каналов.
    var osdFocused by remember { mutableStateOf(false) }
    // Телепрограмма открывается панелью поверх видео, как список каналов и «Недавние»,
    // а не отдельным экраном (указание Александра 06.11.2026).
    var programmeVisible by remember { mutableStateOf(false) }
    // Таймер удержания «назад»: короткое нажатие выходит, удержание открывает недавние.
    var backHeld by remember { mutableStateOf(false) }
    var backPressJob by remember { mutableStateOf<Job?>(null) }
    // Нажата ли клавиша «назад» прямо сейчас: по этому таймер понимает, что её держат.
    var backKeyDown by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    var lifecycleActive by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    val retry = remember(channel.channelId, channel.streamUrl) { PlayerRetryController(scope) }
    DisposableEffect(retry) { onDispose { retry.cancel() } }
    val controls = rememberPlayerControls(hideSeconds = osdHideSeconds)
    val controlsState by controls.state.collectAsStateWithLifecycle()

    /** Закрывает открытый оверлей, а если открывать нечего — выходит из плеера. */
    fun closeOverlayOrExit() {
        val action = when {
            channelsVisible -> "закрываю каналы"
            recentsVisible -> "закрываю недавние"
            programmeVisible -> "закрываю телепрограмму"
            controlsState.osdVisible -> "прячу меню"
            else -> "выход из плеера"
        }
        android.util.Log.d(
            "SmotrishkaBack",
            "назад: действие=$action каналы=$channelsVisible недавние=$recentsVisible " +
                "программа=$programmeVisible осд=${controlsState.osdVisible} " +
                "клавиша=$backKeyDown удержание=$backHeld",
        )
        when {
            channelsVisible -> channelsVisible = false
            recentsVisible -> recentsVisible = false
            programmeVisible -> programmeVisible = false
            controlsState.osdVisible -> controls.hideOsd()
            else -> onBack()
        }
    }

    // «Назад» клавишей пульта целиком обрабатывает обработчик клавиш (он же потребляет
    // событие, иначе ColorOS закрывает приложение на удержании). BackHandler остаётся для
    // системного жеста «назад» на телефоне: там клавишных событий нет.
    BackHandler(enabled = true) {
        android.util.Log.d("SmotrishkaBack", "BackHandler: жест назад")
        backPressJob?.cancel()
        backPressJob = null
        // Отпускание, которым закончилось удержание: «Недавние» уже открыты, выходить нельзя.
        if (backHeld) {
            backHeld = false
            return@BackHandler
        }
        closeOverlayOrExit()
    }

    // Одновременно открыт только один оверлей: список каналов, недавние, программа или меню.
    LaunchedEffect(channelsVisible, recentsVisible, programmeVisible) {
        if (channelsVisible || recentsVisible || programmeVisible) controls.hideOsd()
    }
    // Фокус меню плеера — общий компонент с медиатекой: одно правило для обоих плееров.
    val osdFocus = rememberPlayerOsdFocus(controlsState.osdVisible)
    val buffer = remember(bufferSeconds) { PlayerBuffer(bufferSeconds) }

    // Восстановление потока не заканчивается само: счётчик нужен для паузы и для счётчика
    // на крутилке, поколение — чтобы каждую третью попытку пересоздать плеер целиком.
    var recoveryAttempts by remember(channel.streamUrl) { mutableStateOf(0) }
    var playerGeneration by remember(channel.streamUrl) { mutableStateOf(0) }
    // Сколько ждать до следующей попытки: дедлайн и длина паузы — из них считается
    // прогресс и обратный отсчёт на экране.
    var retryDeadlineMillis by remember(channel.streamUrl) { mutableStateOf<Long?>(null) }
    var retryDelayMillis by remember(channel.streamUrl) { mutableLongStateOf(0L) }
    // Размер кадра нужен масштабу TextureView: у SurfaceView это делал PlayerView сам.
    var videoSize by remember(channel.streamUrl) { mutableStateOf(VideoSize.UNKNOWN) }

    // Эфир пишется в растущий файл, а файл отдаётся плееру как непрерывный локальный поток:
    // так нет ни «стены» длительности, ни перепривязки к окну провайдера.
    var streamUrl by remember(channel.streamUrl) { mutableStateOf<String?>(null) }
    var bufferedSeconds by remember(channel.streamUrl) { mutableStateOf(0L) }
    var liveReady by remember(channel.streamUrl) { mutableStateOf(false) }
    // Архивная передача: адрес окна и позиция внутри него считаются в контроллере.
    // Он не зависит от OSD и не даёт плееру дважды готовиться на один и тот же переход.
    val archiveController = remember(
        channel.channelId,
        channel.streamUrl,
        channel.archive,
        channel.programmeStart,
    ) {
        PlayerArchiveController(
            archive = channel.archive,
            streamUrl = channel.streamUrl,
            programmeStart = channel.programmeStart,
            programmeEnd = channel.programmeEnd,
        )
    }
    val archiveState by archiveController.state.collectAsStateWithLifecycle()
    val playbackUrl = if (channel.isArchive) archiveState.url else streamUrl
    // Позиция, которую пользователь тянет по полосе: показываем её сразу, применяем на отпускании.
    var seekPreviewFraction by remember { mutableStateOf<Float?>(null) }
    var firstFrame by remember(channel.streamUrl) { mutableStateOf(false) }
    // Поверхность перепривязывается, когда поток дошёл до READY: без этого на части устройств
    // кадр не показывается, пока пользователь не тронет экран (загрузка висит, звук идёт).
    var playerReady by remember(channel.streamUrl) { mutableStateOf(false) }
    var playerCreatedAt by remember(channel.streamUrl) { mutableStateOf(0L) }
    var server by remember(channel.streamUrl) { mutableStateOf<LocalHlsServer?>(null) }
    // Прокси не смог отдать ни одного сегмента — возвращаемся к прямому потоку.
    var bufferFailed by remember(channel.streamUrl) { mutableStateOf(false) }
    var autoBuffer by remember(channel.streamUrl) { mutableStateOf(bufferPreferred) }
    var playerRef by remember(channel.streamUrl) { mutableStateOf<ExoPlayer?>(null) }
    val useBuffer = (!direct || autoBuffer) && !bufferFailed
    // Связь пропала: показываем плашку поверх видео, но экран не блокируем —
    // поток догонит сам, как только сеть вернётся.
    var streamProblem by remember(channel.streamUrl) { mutableStateOf(false) }

    // Наблюдение за откатами и затяжными остановками прямого потока.
    // Режим эфира выбирает только настройка: раньше здесь канал автоматически уводился
    // на локальный буфер, и на приставке это давало обратный эффект — плеер создавался
    // заново, стартовал почти без запаса и постоянно переключался «буферизация ↔ играет»,
    // что и выглядело как микрофризы. ott-play на этой же приставке играет напрямую и плавно.
    LaunchedEffect(playerRef, useBuffer) {
        val active = playerRef ?: return@LaunchedEffect
        if (useBuffer) return@LaunchedEffect
        val events = mutableListOf<Long>()
        var lastPosition = 0L
        while (true) {
            delay(ANOMALY_POLL_MS)
            val now = System.currentTimeMillis()
            val position = active.currentPosition
            if (!firstFrame && now - playerCreatedAt >= StreamAnomaly.STALL_MILLIS * 2) events += now
            if (StreamAnomaly.isRewind(lastPosition, position)) {
                events += now
                android.util.Log.d("SmotrishkaBuffer", "anomaly: откат позиции $lastPosition → $position")
            }
            lastPosition = position
            if (StreamAnomaly.shouldSwitch(events, now)) {
                android.util.Log.w("SmotrishkaBuffer", "поток нестабилен: признаков ${events.size}")
                events.clear()
            }
        }
    }

    LaunchedEffect(channel.streamUrl, channel.headers, direct, useBuffer, lifecycleActive) {
        // В фоне поток не качаем и локальный сервер не держим: возврат запускает его заново.
        if (!lifecycleActive) return@LaunchedEffect
        val loaderContext = coroutineContext
        // Архив наполняет тот же локальный сервер своими сегментами: живой загрузчик здесь
        // не должен подменять адрес потоком провайдера, иначе экран висит на «Готовим архив».
        if (channel.isArchive) return@LaunchedEffect
        liveReady = false
        bufferedSeconds = 0L
        if (!useBuffer) {
            // Прямой поток провайдера: самый простой путь, на здоровых каналах без нареканий.
            server?.stop()
            server = null
            streamUrl = channel.streamUrl
            liveReady = true
            return@LaunchedEffect
        }
        streamUrl = null
        // Свой HLS: плеер получает плейлист с сегментами и пометками разрывов, поэтому
        // не спотыкается ни на конце файла, ни на скачке меток времени.
        server?.stop()
        server = null
        val hls = LocalHlsServer().apply { directory = context.cacheDir }
        server = hls
        streamUrl = hls.start()
        android.util.Log.d("SmotrishkaBuffer", "hls server url=${RedactedUrl.of(streamUrl)}")
        val loader = LiveBufferLoader(
            client = PlayerHttp.client,
            cacheDir = context.cacheDir,
            headers = channel.headers,
        )
        // Второй рубеж: даже неожиданная ошибка загрузчика не должна ронять экран
        // (непойманное исключение в корутине LaunchedEffect закрывает приложение).
        try {
            runCatchingCancellable {
                loader.load(
                    streamUrl = channel.streamUrl,
                    onSegment = { file, discontinuity ->
                        hls.add(file, discontinuity)
                        bufferedSeconds += SEGMENT_SECONDS
                        android.util.Log.d("SmotrishkaBuffer", "screen got segment, buffered=$bufferedSeconds liveReady=$liveReady")
                        if (!liveReady && bufferedSeconds >= START_BUFFER_SECONDS) liveReady = true
                    },
                    onGap = onMarkUnstable,
                    isActive = { loaderContext.isActive && lifecycleActive },
                    onConnectivity = { available -> streamProblem = !available },
                    onHopeless = {
                        // Прокси не отдал ни одного сегмента: переключаем канал на прямой поток.
                        bufferFailed = true
                        autoBuffer = false
                    },
                )
            }.onFailure {
                android.util.Log.e(
                    "SmotrishkaBuffer",
                    "buffer loader stopped: ${it::class.simpleName}: ${RedactedUrl.text(it.message)}",
                )
            }
        } finally {
            // Отмена эффекта (фон, смена канала, отказ прокси) не должна оставлять сокет и файлы.
            hls.stop()
            if (server === hls) server = null
        }
    }

    DisposableEffect(server) {
        onDispose { server?.stop() }
    }

    // Не ждём запас бесконечно: на медленном канале стартуем с тем, что успели накопить.
    LaunchedEffect(channel.streamUrl, useBuffer) {
        if (!useBuffer) return@LaunchedEffect
        // Проверяем не один раз: если к моменту первого таймаута буфера ещё нет, ждём дальше,
        // иначе чёрный экран с «Загрузкой» висит вечно.
        while (true) {
            delay(START_TIMEOUT_MS)
            if (!liveReady && streamUrl != null && bufferedSeconds >= MIN_BUFFER_SECONDS) {
                liveReady = true
                return@LaunchedEffect
            }
        }
    }

    val player = remember(
        channel.streamUrl,
        channel.headers,
        liveReady,
        playbackUrl,
        archiveState.seekInsideWindowMs,
        buffer,
        quality,
        playerGeneration,
    ) {
        // Архив играем напрямую и без live-конфигурации: у окна провайдера есть конец.
        if (channel.isArchive) {
            val archiveUrl = playbackUrl ?: return@remember null
            playerCreatedAt = System.currentTimeMillis()
            return@remember runCatchingCancellable {
                buildPlayer(
                    context = context,
                    url = archiveUrl,
                    buffer = buffer,
                    quality = quality,
                    live = false,
                    startPositionMs = archiveState.seekInsideWindowMs,
                    headers = channel.headers,
                )
            }.onFailure { error ->
                android.util.Log.e(
                    "SmotrishkaPlayer",
                    "не удалось создать плеер архива: ${error::class.simpleName}: " +
                        RedactedUrl.text(error.message),
                )
            }.getOrNull().also { playerRef = it }
        }
        val url = playbackUrl
        android.util.Log.d(
            "SmotrishkaBuffer",
            "remember player: liveReady=$liveReady url=${RedactedUrl.of(url)} useBuffer=$useBuffer",
        )
        if (!liveReady || url == null) return@remember null
        playerCreatedAt = System.currentTimeMillis()
        android.util.Log.d("SmotrishkaBuffer", "creating player for ${RedactedUrl.of(url)}")
        runCatchingCancellable {
            buildPlayer(
                context = context,
                url = url,
                buffer = buffer,
                quality = quality,
                headers = channel.headers,
            )
        }
            .onFailure { error ->
                android.util.Log.e(
                    "SmotrishkaPlayer",
                    "не удалось создать плеер: ${error::class.simpleName}: ${RedactedUrl.text(error.message)}",
                )
            }
            .getOrNull()
            .also { playerRef = it }
    }

    // Язык звука: русская дорожка по умолчанию, но выбор пользователя важнее.
    LaunchedEffect(player, audioLanguage) {
        if (player == null) return@LaunchedEffect
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setPreferredAudioLanguage(audioLanguage.code)
            .build()
    }

    // Индикатор качества: видно, хватает ли сети и сколько буфера в запасе.
    var stats by remember { mutableStateOf("") }

    // Текущее время в правом верхнем углу OSD, без секунд — из общего для плееров источника.
    val clock = rememberPlayerClockText()
    LaunchedEffect(player, controlsState.osdVisible) {
        if (player == null) return@LaunchedEffect
        while (controlsState.osdVisible) {
            val bufferMs = (player.bufferedPosition - player.currentPosition).coerceAtLeast(0L)
            // Единственный честный запас — сколько уже готово впереди позиции воспроизведения;
            // «всего скачано» с позицией HLS-окна не сравнимо и давало растущую цифру.
            android.util.Log.d(
                "SmotrishkaArchive",
                "tick pos=${player.currentPosition} dur=${player.duration} state=${player.playbackState} buffered=${player.bufferedPosition} ready=$liveReady",
            )
            stats = PlayerStats.describe(
                height = player.videoFormat?.height,
                bitrate = player.videoFormat?.bitrate,
                bufferMs = bufferMs,
            ) + if (useBuffer && direct) " · буфер (авто)" else "" +
                if (unstable) " · нестабильный поток" else ""
            delay(STATS_REFRESH_MS)
        }
    }

    // Долгий сеанс разбирается по журналу: раз в минуту память, запас буфера и число сегментов.
    // Пятичасовой просмотр по заказу не воспроизвести, а по журналу видно рост после обычного.
    LaunchedEffect(player, server) {
        val active = player ?: return@LaunchedEffect
        val appContext = context.applicationContext
        while (true) {
            delay(SESSION_LOG_INTERVAL_MS)
            val runtime = Runtime.getRuntime()
            val usedMb = (runtime.totalMemory() - runtime.freeMemory()) / MEGABYTE
            val aheadSeconds = (active.bufferedPosition - active.currentPosition).coerceAtLeast(0L) / 1000
            SessionLog.append(
                appContext,
                "память=${usedMb}МБ буфер=${aheadSeconds}с сегментов=${server?.entryCount ?: 0}",
            )
        }
    }

    // Свёрнутое приложение не должно продолжать звук и качать поток: уход в фон останавливает
    // плеер, загрузчик и отложенные попытки; возврат запускает плеер заново.
    val activePlayer by rememberUpdatedState(player)
    DisposableEffect(lifecycleOwner, retry) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    lifecycleActive = false
                    retry.cancel()
                    retryDeadlineMillis = null
                    retryDelayMillis = 0L
                    activePlayer?.let { active ->
                        active.pause()
                        active.stop()
                    }
                }

                Lifecycle.Event.ON_START -> {
                    lifecycleActive = true
                    activePlayer?.let { active ->
                        if (active.playbackState == Player.STATE_IDLE) {
                            active.prepare()
                            active.play()
                        }
                    }
                }

                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Плеер вообще не создался: пробуем снова с той же растущей паузой, без сообщений.
    LaunchedEffect(playbackUrl, liveReady, player, playerGeneration, lifecycleActive, retry) {
        if (!lifecycleActive) return@LaunchedEffect
        if (playbackUrl == null || player != null) return@LaunchedEffect
        if (!liveReady && !channel.isArchive) return@LaunchedEffect
        val attempt = recoveryAttempts + 1
        recoveryAttempts = attempt
        val pausedFor = PlayerRecovery.delayBefore(attempt, recoveryDelaySeconds.seconds)
        android.util.Log.w("SmotrishkaPlayer", "плеер не создан, попытка $attempt через $pausedFor")
        retryDelayMillis = pausedFor.inWholeMilliseconds
        retryDeadlineMillis = System.currentTimeMillis() + pausedFor.inWholeMilliseconds
        retry.schedule(pausedFor.inWholeMilliseconds) {
            // Пока ждали, плеер мог создаться сам: лишнее поколение не нужно.
            if (activePlayer != null) return@schedule
            retryDeadlineMillis = null
            playerGeneration++
        }
    }

    // Архив не отдаётся: показываем причину и выход в эфир, а не «Готовим архив» заново.
    if (channel.isArchive && archiveState.error != null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = archiveState.error!!,
                color = Color.White,
                style = MaterialTheme.typography.bodyLarge,
            )
            Spacer(Modifier.height(16.dp))
            Button(onClick = onGoLive) { Text("Перейти к прямому эфиру") }
        }
        return
    }

    if (player == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = when {
                    channel.isArchive && archiveState.error != null -> archiveState.error!!
                    channel.isArchive -> "Готовим архив…"
                    direct -> "Загрузка…"
                    else -> "Готовим буфер… $bufferedSeconds с"
                },
                color = Color.White,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        return
    }

    DisposableEffect(player) {
        onDispose { player.release() }
    }

    // Поток на слабом канале может оборваться: плеер сам повторяет попытку,
    // пользователю не нужно вручную нажимать «играть».
    // Адрес, который играет сейчас: повтор должен идти туда же, а не в поток провайдера —
    // в режиме буфера и архива это разные адреса.
    val currentStreamUrl by rememberUpdatedState(playbackUrl)
    val foreground by rememberUpdatedState(lifecycleActive)

    DisposableEffect(player, archiveController, lifecycleActive, retry) {
        // Одно окно архива продвигается ровно один раз: STATE_ENDED может прийти повторно.
        var windowAdvanced = false
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                // В фоне не повторяем: уход в фон уже отменил ожидающую попытку.
                if (!foreground) return
                // Плеер не сдаётся: человек мог уснуть перед телевизором, а поток вернётся сам.
                // Пауза растёт до потолка из настроек, попытки не заканчиваются.
                val attempt = recoveryAttempts + 1
                recoveryAttempts = attempt
                val pausedFor = PlayerRecovery.delayBefore(attempt, recoveryDelaySeconds.seconds)
                android.util.Log.w(
                    "SmotrishkaPlayer",
                    "ошибка потока ${error.errorCodeName}, попытка $attempt через $pausedFor",
                )
                retryDelayMillis = pausedFor.inWholeMilliseconds
                retryDeadlineMillis = System.currentTimeMillis() + pausedFor.inWholeMilliseconds
                retry.schedule(pausedFor.inWholeMilliseconds) {
                    if (!foreground) return@schedule
                    retryDeadlineMillis = null
                    if (PlayerRecovery.shouldRecreate(attempt)) {
                        playerGeneration++
                    } else {
                        val retryUrl = currentStreamUrl ?: channel.streamUrl
                        player.setMediaItem(
                            if (channel.isArchive) {
                                MediaItem.fromUri(retryUrl)
                            } else {
                                PlayerLive.mediaItem(retryUrl)
                            },
                        )
                        player.prepare()
                        player.playWhenReady = true
                    }
                }
            }

            override fun onVideoSizeChanged(size: VideoSize) {
                videoSize = size
            }

            override fun onRenderedFirstFrame() {
                firstFrame = true
                android.util.Log.d(
                    "SmotrishkaBuffer",
                    "first frame after ${(System.currentTimeMillis() - playerCreatedAt) / 1000}s buffered=${bufferedSeconds}s",
                )
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                playerReady = playbackState == androidx.media3.common.Player.STATE_READY
                android.util.Log.d(
                    "SmotrishkaBuffer",
                    "player state=$playbackState position=${player.currentPosition} duration=${player.duration}",
                )
                if (playbackState == Player.STATE_READY) {
                    if (recoveryAttempts > 0) {
                        android.util.Log.i(
                            "SmotrishkaPlayer",
                            "поток восстановлен после $recoveryAttempts попыток",
                        )
                    }
                    recoveryAttempts = 0
                    retryDeadlineMillis = null
                    retry.cancel()
                }
                // Окно провайдера закончилось: архив берёт следующее окно, не дожидаясь OSD.
                // Для эфира файл ещё растёт — продолжаем с той же позиции, когда данных станет больше.
                if (playbackState == Player.STATE_ENDED) {
                    if (channel.isArchive) {
                        if (!windowAdvanced) {
                            windowAdvanced = true
                            archiveController.onWindowEnded(player.duration)
                        }
                    } else if (foreground) {
                        val position = player.currentPosition
                        retry.schedule(END_OF_BUFFER_WAIT_MS) {
                            if (!foreground) return@schedule
                            player.prepare()
                            player.seekTo(position)
                            player.playWhenReady = true
                        }
                    }
                }
            }
        }
        player.addListener(listener)
        onDispose {
            retry.cancel()
            player.removeListener(listener)
        }
    }

    // Плеер создан, но так и не дошёл до READY: пересоздаём, иначе экран застынет на крутилке.
    LaunchedEffect(player, playerGeneration, lifecycleActive) {
        if (!lifecycleActive) return@LaunchedEffect
        val active = player ?: return@LaunchedEffect
        delay(PlayerRecovery.FIRST_FRAME_TIMEOUT.inWholeMilliseconds)
        if (active.playbackState != Player.STATE_READY) {
            android.util.Log.w(
                "SmotrishkaPlayer",
                "плеер не дошёл до READY за ${PlayerRecovery.FIRST_FRAME_TIMEOUT}, пересоздаём",
            )
            recoveryAttempts += 1
            playerGeneration++
        }
    }

    // Сторож зависания: эфир играется из растущего файла, поэтому нельзя перескакивать
    // в начало (`seekToDefaultPosition`) — это и давало повтор куска. Продолжаем с той же позиции,
    // когда загрузчик допишет данные.
    LaunchedEffect(player, lifecycleActive) {
        if (!lifecycleActive) return@LaunchedEffect
        var buffering = Duration.ZERO
        while (true) {
            delay(PlayerRecovery.WATCHDOG_INTERVAL)
            if (player.playbackState == Player.STATE_BUFFERING) {
                buffering += PlayerRecovery.WATCHDOG_INTERVAL
                if (PlayerRecovery.shouldRestart(buffering)) {
                    buffering = Duration.ZERO
                    val position = player.currentPosition
                    player.prepare()
                    player.seekTo(position)
                    player.playWhenReady = true
                }
            } else {
                buffering = Duration.ZERO
            }
        }
    }

    // Пульт: Compose рассылает клавиши только по цепочке фокуса. Пока на экране нет ни
    // одного сфокусированного элемента, onPreviewKeyEvent ниже не вызывается вовсе —
    // отсюда были «мёртвые» ОК и стрелки при работающей кнопке «назад» (её ловит навигация).
    val rootFocus = osdFocus.surface

    // Фокус живёт на корне, пока не открыт OSD или панели: иначе пульт перестаёт
    // доходить до обработчика клавиш (например, после закрытия списка каналов).
    // «Телепрограмма» в списке ключей не забыта: после закрытия её крестиком фокус тоже
    // должен вернуться на корень, иначе пульт остаётся без фокуса.
    LaunchedEffect(controlsState.osdVisible, channelsVisible, recentsVisible, programmeVisible) {
        if (
            !controlsState.osdVisible &&
            !channelsVisible &&
            !recentsVisible &&
            !programmeVisible
        ) {
            withFrameNanos { }
            runCatchingCancellable { rootFocus.requestFocus() }
        }
    }

    // Плеер стартует сам: пауза возможна только по действию пользователя.
    LaunchedEffect(controlsState.muted) {
        player.volume = if (controlsState.muted) 0f else 1f
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .focusRequester(rootFocus)
            .focusable()
            // Касание пустого места переключает OSD. Именно касание, а не clickable:
            // clickable на ТВ ловит и нажатие OK с пульта (фокус на этом же Box), из-за чего
            // OSD показывался обработчиком клавиши и тут же прятался кликом.
            // Оверлеи взаимоисключающие: пока открыт любой из них, касание видео не открывает
            // OSD, а закрывает открытый оверлей (замечание Александра 10.11.2026).
            .pointerInput(controlsState.osdVisible, channelsVisible, recentsVisible, programmeVisible) {
                detectTapGestures {
                    when {
                        programmeVisible -> programmeVisible = false
                        recentsVisible -> recentsVisible = false
                        channelsVisible -> Unit
                        controlsState.osdVisible -> controls.hideOsd()
                        else -> controls.onInteraction()
                    }
                }
            }
            // Свайп по видео: вверх — следующий канал, вниз — предыдущий. Для пульта остаются
            // Up/Down; жест нужен тачу, где крестовины нет. При открытом OSD жесты принадлежат
            // его элементам (полоса программы, кнопки), иначе свайп случайно уводил в архив.
            .pointerInput(neighbours, controlsState.osdVisible) {
                if (controlsState.osdVisible) return@pointerInput
                var totalDy = 0f
                val thresholdPx = SWIPE_THRESHOLD.toPx()
                detectVerticalDragGestures(
                    onDragStart = { totalDy = 0f },
                    onDragEnd = {
                        when (ChannelSwipe.decide(totalDyPx = totalDy, thresholdPx = thresholdPx)) {
                            SwipeChannel.Next -> neighbours.second?.let(onSwitchChannel)
                            SwipeChannel.Previous -> neighbours.first?.let(onSwitchChannel)
                            SwipeChannel.None -> Unit
                        }
                        totalDy = 0f
                    },
                    onDragCancel = { totalDy = 0f },
                ) { change, dragAmount ->
                    totalDy += dragAmount
                    // Жест принадлежит нам: иначе он же прокрутит что-нибудь под видео.
                    change.consume()
                }
            }
            .onPreviewKeyEvent { event ->
                // «Назад»: короткое нажатие — выход из плеера, долгое удержание — панель
                // недавних каналов. Из плеера при удержании не выходим.
                // OSD открыт, но фокус остался на плеере: переводим его внутрь OSD,
                // иначе крестовина и OK «не отзываются».
                if (controlsState.osdVisible && !osdFocused && !channelsVisible && !recentsVisible) {
                    runCatchingCancellable { osdFocus.play.requestFocus() }
                }
                // Любое действие пультом при открытом OSD сбрасывает таймер автоскрытия:
                // раньше счёт шёл от открытия меню, и оно гасло прямо во время навигации.
                if (event.type == KeyEventType.KeyDown && controlsState.osdVisible) {
                    controls.onInteraction()
                }
                // Единое правило: пока открыт любой оверлей (список каналов, недавние,
                // телепрограмма), OK принадлежит ему, а не OSD плеера (указание 07.11.2026).
                val overlayOpen = channelsVisible || recentsVisible || programmeVisible
                if (event.key == Key.Back) {
                    // Клавишу потребляем целиком, включая повторы: если отдать удержание
                    // системе, ColorOS принудительно закрывает приложение на третьем повторе
                    // (`Force stopping ... from pid system` в logcat, проверено 09.11.2026).
                    // Короткое нажатие закрывает оверлей/выходит, удержание открывает «Недавние».
                    when (event.type) {
                        KeyEventType.KeyDown -> {
                            android.util.Log.d(
                                "SmotrishkaBack",
                                "клавиша вниз repeat=${event.nativeKeyEvent.repeatCount}",
                            )
                            if (event.nativeKeyEvent.repeatCount == 0) {
                                backKeyDown = true
                                backHeld = false
                                backPressJob?.cancel()
                                backPressJob = scope.launch {
                                    delay(LONG_BACK_PRESS_MS)
                                    android.util.Log.d(
                                        "SmotrishkaBack",
                                        "таймер сработал: клавиша=$backKeyDown",
                                    )
                                    if (!backKeyDown) return@launch
                                    backHeld = true
                                    // Одновременно открыта только одна панель: если была
                                    // открыта другая, удержание открывает «Недавние» вместо неё.
                                    channelsVisible = false
                                    programmeVisible = false
                                    // OSD прячем: иначе он рисуется поверх панели недавних
                                    // и перекрывает её.
                                    controls.hideOsd()
                                    recentsVisible = true
                                    android.util.Log.d("SmotrishkaBack", "удержание: открыл недавние")
                                }
                            }
                            true
                        }
                        KeyEventType.KeyUp -> {
                            // Отпускание: короткое нажатие закрывает оверлей или выходит;
                            // после удержания «Недавние» уже открыты, делать нечего.
                            android.util.Log.d("SmotrishkaBack", "клавиша вверх")
                            backKeyDown = false
                            backPressJob?.cancel()
                            backPressJob = null
                            if (backHeld) {
                                backHeld = false
                            } else {
                                closeOverlayOrExit()
                            }
                            true
                        }
                        else -> true
                    }
                } else if (
                    event.key == Key.Enter ||
                    event.key == Key.DirectionCenter ||
                    event.key == Key.NumPadEnter
                ) {
                    // OK: при скрытом OSD показывает его и забирает событие себе, чтобы оно
                    // не «проваливалось» в общую ветку и не проходило дважды. Если открыта
                    // панель телепрограммы, OK принадлежит её строкам.
                    if (!controlsState.osdVisible && !overlayOpen) {
                        if (event.type == KeyEventType.KeyDown) controls.onInteraction()
                        true
                    } else {
                        false
                    }
                } else if (event.key == Key.DirectionLeft) {
                    // Фокус внутри OSD: влево/вправо отдаём элементам OSD (кнопки, полоса
                    // программы), иначе перемотка полосой была недоступна с пульта.
                    if (osdFocused) {
                        return@onPreviewKeyEvent false
                    }
                    // Клавиша «влево» целиком наша: если отпустить её в общую ветку, KeyUp
                    // показывал OSD поверх открытого списка и прятал его собой.
                    when {
                        event.type != KeyEventType.KeyDown -> true
                        // Панель «Недавние» закрываем: список каналов открывается вместо неё.
                        recentsVisible -> {
                            recentsVisible = false
                            true
                        }
                        programmeVisible -> {
                            programmeVisible = false
                            true
                        }
                        else -> {
                            // Список перекрывает OSD: иначе кнопки и полоса программы
                            // остаются видны поверх него.
                            controls.hideOsd()
                            channelsVisible = true
                            true
                        }
                    }
                } else if (event.key == Key.DirectionRight) {
                    // «Вправо» при закрытом OSD открывает телепрограмму-surface.
                    // Когда OSD открыт, клавиша принадлежит элементам OSD (полоса программы
                    // перематывает вправо), поэтому событие не перехватываем.
                    if (channelsVisible || recentsVisible || programmeVisible || controlsState.osdVisible) {
                        false
                    } else {
                        if (event.type == KeyEventType.KeyDown) {
                            controls.hideOsd()
                            programmeVisible = true
                        }
                        true
                    }                } else if (
                    // Кнопки «канал вверх/вниз» пульта: переключают канал даже при открытом
                    // оверлее (в отличие от стрелок) — требование Александра 09.11.2026.
                    // На этом пульте они приходят медиа-кодами MEDIA_NEXT/PREVIOUS (87/88).
                    event.nativeKeyEvent?.keyCode == android.view.KeyEvent.KEYCODE_CHANNEL_UP ||
                    event.nativeKeyEvent?.keyCode == android.view.KeyEvent.KEYCODE_CHANNEL_DOWN ||
                    event.nativeKeyEvent?.keyCode == android.view.KeyEvent.KEYCODE_MEDIA_NEXT ||
                    event.nativeKeyEvent?.keyCode == android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS ||
                    event.key == Key.ChannelUp || event.key == Key.ChannelDown ||
                    event.key == Key.MediaNext || event.key == Key.MediaPrevious
                ) {
                    val native = event.nativeKeyEvent?.keyCode
                    val previous =
                        native == android.view.KeyEvent.KEYCODE_CHANNEL_UP ||
                            native == android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS ||
                            event.key == Key.ChannelUp || event.key == Key.MediaPrevious
                    if (event.type == KeyEventType.KeyDown) {
                        val target = if (previous) neighbours.first else neighbours.second
                        target?.let(onSwitchChannel)
                    }
                    true
                } else if (event.key == Key.DirectionUp || event.key == Key.DirectionDown) {
                    if (channelsVisible || recentsVisible || programmeVisible || controlsState.osdVisible) {
                        // Список каналов, недавние или OSD: стрелки принадлежат им.
                        false
                    } else {
                        if (event.type == KeyEventType.KeyDown) {
                            val target =
                                if (event.key == Key.DirectionUp) neighbours.first else neighbours.second
                            target?.let(onSwitchChannel)
                        }
                        true
                    }
                } else if (
                    event.key == Key.MediaPlayPause ||
                    event.key == Key.MediaPlay ||
                    event.key == Key.MediaPause
                ) {
                    // Медиа-кнопки пульта: воспроизведение и пауза работают в любом состоянии OSD
                    // (замечание Александра 09.11.2026).
                    if (event.type == KeyEventType.KeyDown) {
                        playerRef?.let { active ->
                            when (event.key) {
                                Key.MediaPlay -> {
                                    active.play()
                                    if (!controls.state.value.playing) controls.togglePlayback()
                                }

                                Key.MediaPause -> {
                                    active.pause()
                                    if (controls.state.value.playing) controls.togglePlayback()
                                }

                                else -> togglePlayback(active, controls)
                            }
                        }
                    }
                    true
                } else {
                    // Пока список открыт, OSD не показываем: он рисуется поверх и закрывает его.
                    if (!channelsVisible && !recentsVisible) controls.onInteraction()
                    false
                }
            },
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { viewContext ->
                // TextureView вместо PlayerView/SurfaceView: на ТВ-приставке t950s_be311
                // поверхность SurfaceView приходила нулевого размера (Media3 писал
                // surfaceSize 0x0 → videoDisabled), и кадра не было вовсе. TextureView живёт
                // внутри иерархии вью и рисуется под Compose-оверлеями.
                VideoSurfaceView(viewContext).also { it.bind(player) }
            },
            update = { view ->
                // При смене экземпляра плеера поверхность перепривязываем: иначе остаётся
                // чёрная картинка при работающем звуке.
                view.bind(player)
                view.applyAspect(aspectMode, videoSize)
            },
        )

        if (!firstFrame && !playerReady) {
            // Держим надпись до первого кадра: иначе между буфером и картинкой виден чёрный экран.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = when {
                    channel.isArchive && archiveState.error != null -> archiveState.error!!
                    channel.isArchive -> "Готовим архив…"
                    direct -> "Загрузка…"
                    else -> "Готовим буфер… $bufferedSeconds с"
                },
                    color = Color.White,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }

        if (streamProblem) {
            // Плашка вместо чёрного экрана: управление и звук работают, поток догоняет сам,
            // как только сеть вернётся. Ничего не блокирует и не забирает фокус.
            Text(
                text = "Проблемы с подключением: не удаётся получить поток",
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 24.dp)
                    .background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }

        if (programmeVisible) {
            // Телепрограмма текущего канала: то же оформление, что у списка каналов.
            val programmeState = rememberLazyListState()
            val currentProgramme = remember { FocusRequester() }
            // Фокус — на передаче, которую смотрим: в архиве это выбранная передача, а не та,
            // что идёт в прямом эфире. Играющий момент решает провайдер (указание 11.11.2026).
            // Пересчитываем при открытии панели: в долгом эфире «сейчас» успевает уехать вперёд.
            val playingAt = remember(programmeVisible, schedule) { playingMoment() }
            val watchedIndex = schedule.indexOfFirst {
                !it.programme.start.isAfter(playingAt) && it.programme.end.isAfter(playingAt)
            }
            val nowIndex = watchedIndex.takeIf { it >= 0 }
                ?: schedule.indexOfFirst { it.status == ProgrammeStatus.NOW }
            LaunchedEffect(programmeVisible, schedule.size) {
                val visible = programmeState.layoutInfo.visibleItemsInfo.size.takeIf { it > 0 } ?: 5
                programmeState.scrollToItem((nowIndex.coerceAtLeast(0) - visible / 2).coerceAtLeast(0))
                withFrameNanos { }
                runCatchingCancellable { currentProgramme.requestFocus() }
            }
            OverlaySurface(title = "Телепрограмма", onClose = { programmeVisible = false }) {
                if (schedule.isEmpty()) {
                    Text(
                        text = "Программы нет",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White.copy(alpha = 0.7f),
                    )
                } else {
                    // Две колонки: список передач слева, описание выбранной справа
                    // (решение Александра 09.11.2026).
                    var detailRow by remember {
                        mutableStateOf(
                            schedule.getOrNull(nowIndex) ?: schedule.first(),
                        )
                    }
                    Row(modifier = Modifier.weight(1f)) {
                    LazyColumn(state = programmeState, modifier = Modifier.weight(0.56f)) {
                        itemsIndexed(
                            items = schedule,
                            key = { _, row -> "${row.programme.start}_${row.programme.title}" },
                        ) { index, row ->
                            val current = row.status == ProgrammeStatus.NOW
                            val canOpen = !(row.status == ProgrammeStatus.PAST && !row.hasArchive)
                            var rowFocused by remember { mutableStateOf(false) }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        when {
                                            rowFocused -> TvColors.accent
                                            current -> TvColors.rowSelectedStart
                                            else -> Color.Transparent
                                        },
                                    )
                                    .onFocusChanged {
                                        rowFocused = it.isFocused
                                        if (it.isFocused) detailRow = row
                                    }
                                    .then(if (index == nowIndex) Modifier.focusRequester(currentProgramme) else Modifier)
                                    .clickable {
                                        if (!canOpen) {
                                            // Прошедшая передача без архива: смотреть нечего —
                                            // OK просто убирает OSD с экрана (указание 06.11.2026).
                                            programmeVisible = false
                                            controls.hideOsd()
                                        } else {
                                            programmeVisible = false
                                            if (
                                                row.status == ProgrammeStatus.PAST ||
                                                row.status == ProgrammeStatus.NOW
                                            ) {
                                                onOpenArchive(channel.channelId, row.programme.start)
                                            }
                                        }
                                    }
                                    .focusable()
                                    .padding(vertical = 8.dp, horizontal = 8.dp),
                            ) {
                                Text(
                                    text = row.programme.start.atZone(ZoneId.systemDefault())
                                        .toLocalTime().toString().take(5) +
                                        " – " +
                                        row.programme.end.atZone(ZoneId.systemDefault())
                                            .toLocalTime().toString().take(5),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = when {
                                        rowFocused -> Color(0xFF100A1E).copy(alpha = 0.75f)
                                        !canOpen -> TvColors.programmePast.copy(alpha = 0.8f)
                                        else -> Color.White.copy(alpha = 0.65f)
                                    },
                                    maxLines = 1,
                                )
                                Text(
                                    text = row.programme.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    // Прошедшая передача без архива — серым: смотреть её нельзя.
                                    color = when {
                                        rowFocused -> Color(0xFF100A1E)
                                        current -> TvColors.accent
                                        !canOpen -> TvColors.programmePast
                                        row.status == ProgrammeStatus.PAST -> Color.White.copy(alpha = 0.55f)
                                        else -> Color.White
                                    },
                                    fontWeight = if (current || rowFocused) FontWeight.Medium else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    ProgrammeDetails(
                        row = detailRow,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 32.dp),
                    )
                    }
                }
            }
        }

        if (recentsVisible) {
            // Панель недавних каналов: слева список с передачами и меткой архива, справа
            // описание текущей передачи — та же раскладка, что у оверлея телепрограммы.
            RecentsOverlay(
                recents = recents,
                currentChannelId = channel.channelId.value,
                onClose = { recentsVisible = false },
                onSelect = { id ->
                    recentsVisible = false
                    onOpenRecent(id)
                },
            )
        }

        if (channelsVisible) {
            // Полный список каналов категории: открывается «влево» при скрытом OSD,
            // выбор переключает канал и остаётся в плеере, «назад» закрывает список.
            ChannelListOverlay(
                channels = channels,
                currentChannelId = channel.channelId.value,
                onClose = { channelsVisible = false },
                onSelect = { id ->
                    channelsVisible = false
                    onSwitchChannel(id)
                },
            )
        }

        // Кнопки переключения каналов для тача: по краям, внизу, пока показан OSD.
        if (controlsState.osdVisible && !recentsVisible && !channelsVisible && !channel.isArchive) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 44.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                FilledIconButton(onClick = { neighbours.first?.let(onSwitchChannel) }) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowLeft,
                        contentDescription = "Предыдущий канал",
                    )
                }
                FilledIconButton(onClick = { neighbours.second?.let(onSwitchChannel) }) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowRight,
                        contentDescription = "Следующий канал",
                    )
                }
            }
        }

        if (recoveryAttempts > 0 && !playerReady) {
            // Крутилка вместо сообщения об ошибке: видно, что плеер жив и пробует снова,
            // а не завис навсегда. Пока идёт пауза — обратный отсчёт и прогресс ожидания.
            // Фокус не перехватывает — «назад» и OSD работают.
            val deadline = retryDeadlineMillis
            val totalDelay = retryDelayMillis
            var nowMillis by remember(deadline) { mutableLongStateOf(System.currentTimeMillis()) }
            LaunchedEffect(deadline) {
                if (deadline == null) return@LaunchedEffect
                while (true) {
                    nowMillis = System.currentTimeMillis()
                    if (nowMillis >= deadline) break
                    delay(RETRY_TICK_MS)
                }
            }
            val waitingSince = deadline?.minus(totalDelay)
            val elapsed = (nowMillis - (waitingSince ?: nowMillis)).coerceAtLeast(0L)
            val progress = PlayerRecovery.retryProgress(elapsed, totalDelay)
            val secondsLeft = PlayerRecovery.secondsLeft(elapsed, totalDelay)
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (deadline == null) {
                    CircularProgressIndicator()
                } else {
                    CircularProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.size(48.dp),
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Восстанавливаем поток…",
                    color = Color.White,
                    style = MaterialTheme.typography.bodyLarge,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (secondsLeft > 0) {
                        "Повтор через $secondsLeft с · попытка $recoveryAttempts"
                    } else {
                        "Подключаемся… · попытка $recoveryAttempts"
                    },
                    color = Color.White.copy(alpha = 0.7f),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        val reduceMotion = LocalReduceMotion.current
        AnimatedVisibility(
            // OSD не прячем даже при ошибке потока: иначе на экране «Поток недоступен»
            // кнопка OK не даёт ничего, и из плеера нельзя ни выйти, ни переключиться.
            visible = controlsState.osdVisible,
            // Слабая приставка: OSD появляется сразу, без анимации.
            enter = if (reduceMotion) EnterTransition.None else fadeIn(),
            exit = if (reduceMotion) ExitTransition.None else fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.35f))
                    .onFocusChanged { osdFocused = it.hasFocus },
            ) {
                // Меню плеера не масштабируется вместе с интерфейсом (решение 09.11.2026);
                // списки каналов и программы вне этой обёртки — они масштабируются.
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(horizontal = 24.dp, vertical = 12.dp),
                ) {
                    PlayerOsdTop(
                        channelTitle = channel.title,
                        programmeTitle = channel.programmeTitle,
                        isArchive = channel.isArchive,
                        clock = clock,
                        favorite = channel.channelId.value in favorites,
                        aspectIcon = AspectIcons.of(aspectMode),
                        aspectLabel = AspectModes.label(aspectMode),
                        onBack = onBack,
                        onGoLive = onGoLive,
                        // Кнопка «Программа» в OSD открывает панель поверх видео (а не экран).
                        onOpenProgramme = {
                            controls.hideOsd()
                            programmeVisible = true
                        },
                        onToggleFavorite = onToggleFavorite,
                        onOpenRecents = { recentsVisible = true },
                        onCycleAspect = onCycleAspect,
                    )

                    Spacer(Modifier.weight(1f))

                    // Полоса текущей передачи: видно, сколько прошло, и можно перемотать.
                    val programmeStart = channel.programmeStart
                    val programmeEnd = channel.programmeEnd
                    var seekHint by remember { mutableStateOf<String?>(null) }
                    if (programmeStart != null && programmeEnd != null) {
                        val durationMs = java.time.Duration.between(programmeStart, programmeEnd).toMillis()
                        val nowOffsetMs = java.time.Duration.between(programmeStart, Instant.now()).toMillis()
                        val progress = ProgrammeProgress(programmeStart, programmeEnd, Instant.now())
                        // В архиве полоса идёт по позиции записи, а не по времени суток:
                        // иначе передача из прошлого выглядит завершённой и полоса залита.
                        // Общая позиция в архиве = проигранные окна + позиция внутри текущего.
                        val archivePositionMs = if (channel.isArchive) {
                            archiveState.windowOffsetSeconds * 1000L + player.currentPosition
                        } else {
                            null
                        }
                        val positionFraction = archivePositionMs?.let { position ->
                            if (durationMs <= 0L) 0f else (position.toFloat() / durationMs).coerceIn(0f, 1f)
                        } ?: progress.fraction
                        val fraction = seekPreviewFraction ?: positionFraction
                        val archivePositionText = archivePositionMs?.let { position ->
                            val seconds = (position / 1000).coerceAtLeast(0)
                            " · ${seconds / 60}:%02d".format(seconds % 60)
                        }.orEmpty()

                        Text(
                            text = "${progress.timeRange(ZoneId.systemDefault())} · " +
                                if (channel.isArchive) "воспроизведение$archivePositionText" else progress.remainingText(),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.85f),
                        )
                        Spacer(Modifier.height(4.dp))
                        PlayerSeekBar(
                            fraction = fraction,
                            onSeek = { fraction ->
                                val targetOffset = (fraction * durationMs).toLong()
                                val targetInstant = programmeStart.plusMillis(targetOffset)
                                val ageSeconds = java.time.Duration.between(targetInstant, Instant.now()).seconds

                                seekPreviewFraction = null
                                if (channel.isArchive) {
                                    // Архив: перезапрашиваем окно с нужного места, экран не перезапускаем.
                                    seekHint = "Переход к ${progress.timeRange(ZoneId.systemDefault())
                                        .substringBefore('-').trim()} + ${targetOffset / 60_000} мин"
                                    // Окно берётся чуть раньше цели: иначе старт попадает в середину
                                    // GOP и видео остаётся чёрным до ключевого кадра. Контроллер
                                    // сам зажимает запас у начала и отдаёт одно состояние плееру.
                                    archiveController.seekTo(targetOffset)
                                } else if (ageSeconds > LIVE_WINDOW_SECONDS) {
                                    // За пределы живого окна тянется только архив.
                                    if (channel.archiveAvailable) {
                                        onOpenArchive(channel.channelId, targetInstant)
                                    } else {
                                        seekHint = "Архив недоступен: перемотка назад ограничена эфиром"
                                    }
                                } else {
                                    seekHint = null
                                    ProgrammeSeek.target(
                                        currentPositionMs = player.currentPosition,
                                        nowOffsetMs = nowOffsetMs,
                                        targetOffsetMs = targetOffset,
                                        isLive = !channel.archiveAvailable,
                                    )?.let(player::seekTo)
                                }
                            },
                            onPreview = { seekPreviewFraction = it },
                            onSeekBy = { deltaMs ->
                                if (channel.isArchive) {
                                    // В архиве шагаем по самой записи.
                                    player.seekTo((player.currentPosition + deltaMs).coerceAtLeast(0L))
                                } else {
                                    // В эфире — по времени передачи, с оглядкой на живое окно.
                                    val targetOffset = (nowOffsetMs + deltaMs).coerceIn(0L, durationMs)
                                    ProgrammeSeek.target(
                                        currentPositionMs = player.currentPosition,
                                        nowOffsetMs = nowOffsetMs,
                                        targetOffsetMs = targetOffset,
                                        isLive = !channel.archiveAvailable,
                                    )?.let(player::seekTo)
                                }
                            },
                        )
                        seekHint?.let { hint ->
                            Text(
                                text = hint,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.85f),
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    // Кнопки не масштабируются вместе с текстом: подписи не должны вылезать
                    // из кружков при большом размере шрифта.
                    WithoutFontScale {
                        PlayerOsdButtons(
                            playing = controlsState.playing,
                            onSeekBack = { seekBy(player, -SEEK_STEP_MS) },
                            onTogglePlay = { togglePlayback(player, controls) },
                            onSeekForward = { seekBy(player, SEEK_STEP_MS) },
                            muted = controlsState.muted,
                            onToggleSound = { toggleSound(player, controls) },
                            focusRequester = osdFocus.play,
                        )
                    }

                    if (stats.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stats,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}


/**
 * Живой кадр канала для превью: видео со звуком, без органов управления.
 *
 * Плеер один на всю область превью: при смене канала меняется только источник, сам плеер
 * не пересоздаётся — иначе на быстрой прокрутке списка превью оставалось чёрным. Пока новый
 * канал не показал кадр, виден логотип; при обрыве потока превью повторяет попытку само.
 *
 * @param url адрес потока;
 * @param bufferSeconds сколько секунд держать в буфере;
 * @param headers заголовки канала для потока;
 * @param modifier размеры области;
 * @param fallback что показать, пока видео не готово.
 */
@Composable
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
fun LivePreview(
    url: String,
    bufferSeconds: Int,
    headers: StreamHeaders? = null,
    modifier: Modifier = Modifier,
    fallback: @Composable () -> Unit = {},
    // Сообщает наружу, есть ли кадры потока: пока их нет, плашка «Сейчас в эфире»
    // показываться не должна (замечание Александра 09.11.2026).
    onFramesReady: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val buffer = remember(bufferSeconds) { PlayerBuffer(bufferSeconds) }
    var ready by remember { mutableStateOf(false) }
    var previewActive by remember { mutableStateOf(true) }
    val previewForeground by rememberUpdatedState(previewActive)
    val retry = remember(scope) { PlayerRetryController(scope) }

    // Заголовки входят в ключ: у канала с обязательным User-Agent старый экземпляр
    // не должен продолжать ходить с заголовками предыдущего канала.
    val player = remember(headers) {
        buildPlayer(context = context, url = url, buffer = buffer, headers = headers)
    }

    // Смена канала — только новый источник: сам плеер остаётся живым.
    LaunchedEffect(url) {
        // Старая отложенная попытка не должна разбудить плеер уже для нового канала.
        retry.cancel()
        ready = false
        onFramesReady(false)
        // Старый кадр не должен висеть, пока готовится новый поток: гасим прежнюю сессию,
        // иначе Live Preview показывает предыдущий канал (замечание Александра 09.11.2026).
        player.stop()
        player.clearMediaItems()
        player.setMediaItem(PlayerLive.mediaItem(url))
        player.prepare()
        player.playWhenReady = true
    }

    DisposableEffect(player) {
        var attempts = 0
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                ready = true
                onFramesReady(true)
            }

            override fun onPlayerError(error: PlaybackException) {
                if (attempts >= PlayerRecovery.MAX_ATTEMPTS || !previewForeground) return
                attempts++
                retry.schedule(PlayerRecovery.delayBefore(attempts).inWholeMilliseconds) {
                    if (!previewForeground) return@schedule
                    player.prepare()
                    player.playWhenReady = true
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    attempts = 0
                    retry.cancel()
                }
            }
        }
        player.addListener(listener)
        onDispose {
            retry.cancel()
            player.removeListener(listener)
            player.release()
        }
    }

    // В фоне превью не качает поток и не играет звук; на возврате запускается с живого края
    // (замечание Александра 09.11.2026).
    val previewLifecycle = LocalLifecycleOwner.current
    DisposableEffect(previewLifecycle, player) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    previewActive = false
                    retry.cancel()
                    player.pause()
                    player.stop()
                }

                Lifecycle.Event.ON_START -> {
                    previewActive = true
                    if (player.playbackState == Player.STATE_IDLE) {
                        player.prepare()
                        player.play()
                    }
                }

                else -> Unit
            }
        }
        previewLifecycle.lifecycle.addObserver(observer)
        onDispose { previewLifecycle.lifecycle.removeObserver(observer) }
    }

    // Сторож зависания: превью не должно навсегда остаться на одном кадре или чёрным.
    // Молча перезапускаем поток с живого края — это короткая пауза, а не «залипание».
    LaunchedEffect(player, previewActive) {
        if (!previewActive) return@LaunchedEffect
        var buffering = Duration.ZERO
        while (true) {
            delay(PlayerRecovery.WATCHDOG_INTERVAL)
            if (player.playbackState == Player.STATE_BUFFERING) {
                buffering += PlayerRecovery.WATCHDOG_INTERVAL
                if (buffering >= PREVIEW_RESTART_AFTER) {
                    buffering = Duration.ZERO
                    player.setMediaItem(PlayerLive.mediaItem(url))
                    player.prepare()
                    player.playWhenReady = true
                }
            } else {
                buffering = Duration.ZERO
            }
        }
    }

    Box(modifier = modifier) {
        if (!ready) {
            fallback()
        }
        AndroidView(
            // Пока новый поток не отрисовал первый кадр, видео скрыто: иначе поверх
            // заглушки виден последний кадр прежнего канала.
            modifier = Modifier
                .fillMaxSize()
                .alpha(if (ready) 1f else 0f),
            factory = { viewContext ->
                // TextureView: SurfaceView в Compose на этом устройстве не получает кадр
                // до касания экрана, и картинка теряется при пересоздании вьюхи.
                (android.view.LayoutInflater.from(viewContext)
                    .inflate(R.layout.player_surface, null) as PlayerView).apply {
                    useController = false
                    this.player = player
                }
            },
        )
    }
}

/**
 * Создаёт настроенный ExoPlayer.
 *
 * Сам билдер живёт в [PlayerEngine]: им пользуется и VOD-плеер медиатеки, чтобы буфер, повторы
 * и ограничение качества не разъезжались между живым эфиром и записью.
 *
 * @param context контекст;
 * @param url адрес потока;
 * @param buffer параметры буфера из настроек;
 * @param headers заголовки канала для потока.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
private fun buildPlayer(
    context: android.content.Context,
    url: String,
    buffer: PlayerBuffer,
    quality: VideoQuality = VideoQuality.AUTO,
    live: Boolean = true,
    startPositionMs: Long = 0L,
    headers: StreamHeaders? = null,
): ExoPlayer = PlayerEngine.build(
    context = context,
    url = url,
    buffer = buffer,
    quality = quality,
    live = live,
    startPositionMs = startPositionMs,
    headers = headers,
)

/** Переключает паузу и сообщает логике OSD новое намерение. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
private fun togglePlayback(player: ExoPlayer, controls: PlayerControls) {
    val playing = !controls.state.value.playing
    if (playing) player.play() else player.pause()
    controls.togglePlayback()
}

/** Переключает звук и сообщает логике OSD новое состояние. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
private fun toggleSound(player: ExoPlayer, controls: PlayerControls) {
    val muted = !controls.state.value.muted
    player.volume = if (muted) 0f else 1f
    controls.toggleSound()
}

/**
 * Скрывает системные панели на время экрана плеера и возвращает их при выходе.
 *
 * Скрывает повторно: при смене поверхности видео (переключение канала) ColorOS возвращает и
 * строку состояния, и панель навигации, поэтому одного скрытия при входе недостаточно.
 */
@Composable
private fun ImmersiveMode() {
    val view = LocalView.current
    DisposableEffect(Unit) {
        val window = (view.context as? android.app.Activity)?.window
        if (window == null) {
            onDispose { }
        } else {
            val controller = WindowCompat.getInsetsController(window, view)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            val job = CoroutineScope(Dispatchers.Main).launch {
                while (true) {
                    controller.hide(WindowInsetsCompat.Type.systemBars())
                    delay(IMMERSIVE_REAPPLY_MS)
                }
            }
            onDispose {
                job.cancel()
                // Панели НЕ возвращаем: приложение полноэкранное на всех экранах, и именно
                // этот show() показывал статусные строки после выхода из плеера
                // (указание Александра 09.11.2026).
            }
        }
    }
}

/** Перематывает поток на заданное смещение в пределах буфера и длительности. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
private fun seekBy(player: ExoPlayer, offsetMs: Long) {
    val target = (player.currentPosition + offsetMs).coerceAtLeast(0L)
    player.seekTo(target)
}

/** Состояние и таймер OSD, живущие вместе с экраном плеера. */
@Composable
private fun rememberPlayerControls(hideSeconds: Int): PlayerControls {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // Время показа меню приходит из настроек: 4, 8, 15 или 30 секунд.
    return remember(scope, hideSeconds) {
        PlayerControls(scope = scope, hideDelay = hideSeconds.seconds)
    }
}

/** Порог вертикального свайпа по видео: короче — считается случайным касанием. */
private val SWIPE_THRESHOLD = 60.dp

private const val SEEK_STEP_MS = 10_000L

/** Сколько раз плеер повторит загрузку сегмента, прежде чем показать ошибку. */
private const val LOAD_RETRIES = 6

/** Как часто обновляется индикатор качества в OSD. */
private const val STATS_REFRESH_MS = 1_000L

/** Сколько секунд назад ещё считается «живым» эфиром без архива. */
private const val LIVE_WINDOW_SECONDS = 60L

/** Через сколько превью молча перезапускается, если поток встал (три интервала сторожа). */
private val PREVIEW_RESTART_AFTER = PlayerRecovery.WATCHDOG_INTERVAL * 3

/**
 * Порог удержания «назад» для панели недавних каналов.
 *
 * 300 мс, а не 600: на части прошивок (Realme/ColorOS) удержание «назад» — системная функция,
 * она останавливает приложение через ~500 мс, и панель успевает показаться только при меньшем
 * пороге (как в других IPTV-клиентах). Решение Александра 09.11.2026.
 */
private const val LONG_BACK_PRESS_MS = 300L

/** Как часто проверяем поведение прямого потока. */
/** Диаметр кружка-ползунка на полосе прогресса. */
private val THUMB_SIZE = 18.dp

/** Кружок в фокусе крупнее и акцентный — видно, где перемотка. */
private val THUMB_FOCUSED_SIZE = 26.dp

private const val ANOMALY_POLL_MS = 1_000L

/** Как часто повторяем скрытие системных строк. */
private const val IMMERSIVE_REAPPLY_MS = 500L

/** Как часто перепроверяем передачу для OSD. */
private const val OSD_PROGRAMME_TICK_MS = 20_000L

/**
 * Правая половина оверлея телепрограммы: название, время и описание выбранной передачи.
 *
 * @param row выбранная строка, `null` — показывать нечего;
 * @param modifier размеры панели.
 */
@Composable
private fun ProgrammeDetails(row: ProgrammeRowUi?, modifier: Modifier = Modifier) {
    if (row == null) return
    val formatter = remember { java.time.format.DateTimeFormatter.ofPattern("HH:mm") }
    val zone = remember { ZoneId.systemDefault() }
    Column(modifier = modifier.fillMaxHeight()) {
        Text(
            text = row.programme.title,
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = formatter.format(row.programme.start.atZone(zone)) +
                " – " +
                formatter.format(row.programme.end.atZone(zone)),
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.65f),
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = row.programme.description?.takeIf { it.isNotBlank() } ?: "Описания нет",
            style = MaterialTheme.typography.bodyMedium,
            color = if (row.programme.description.isNullOrBlank()) {
                Color.White.copy(alpha = 0.45f)
            } else {
                Color.White.copy(alpha = 0.9f)
            },
        )
    }
}

/** Запас, при котором начинаем показ эфира из буфера: реальный запас, а не «загружено позади». */
private const val START_BUFFER_SECONDS = 20L

/** Сколько секунд эфира в одном сегменте провайдера. */
private const val SEGMENT_SECONDS = 10L

/** Предел ожидания запаса: на медленном канале стартуем с тем, что успели накопить. */
private const val START_TIMEOUT_MS = 10_000L

/** Минимум запаса, ниже которого не начинаем: иначе старт «в край» снова даёт остановки. */
private const val MIN_BUFFER_SECONDS = 20L

/** Пауза перед продолжением, когда доиграли до конца растущего файла. */
private const val END_OF_BUFFER_WAIT_MS = 1_000L

/** Как часто обновляются часы в OSD. */
private const val CLOCK_REFRESH_MS = 15_000L

/** Как часто состояние плеера пишется в журнал долгого сеанса. */
private const val SESSION_LOG_INTERVAL_MS = 60_000L

/** Байт в мегабайте: память в журнале пишется в МБ. */
private const val MEGABYTE = 1024L * 1024

/** Как часто обновляется обратный отсчёт восстановления потока. */
private const val RETRY_TICK_MS = 200L

/** Текущее время без секунд для правого верхнего угла OSD. */
/**
 * Поверхность видео на `TextureView`.
 *
 * `PlayerView` выводит кадр через `SurfaceView`, который композитится отдельным слоем под окном.
 * На ТВ-приставке `t950s_be311` его поверхность приходила нулевого размера, Media3 писал
 * `surfaceSize 0x0`, отключал видео (`videoDisabled`) и кадра не было вообще. `TextureView`
 * рисуется внутри иерархии вью, поэтому не зависит от слоёв окна и виден под Compose-оверлеями.
 *
 * Масштаб кадра считается [AspectTransform] — по тем же режимам, что были у `PlayerView`.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
private class VideoSurfaceView(context: android.content.Context) : TextureView(context) {

    private var boundPlayer: ExoPlayer? = null

    /** Привязывает поверхность к плееру, отвязывая прежний экземпляр. */
    fun bind(target: ExoPlayer) {
        if (boundPlayer === target) return
        boundPlayer?.clearVideoTextureView(this)
        boundPlayer = target
        target.setVideoTextureView(this)
    }

    private var lastMode: AspectMode = AspectMode.FIT
    private var lastWidth: Int = 0
    private var lastHeight: Int = 0

    /** Пересчитывает масштаб после изменения размера поверхности. */
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0 && lastWidth > 0 && lastHeight > 0) {
            applyAspect(lastMode, VideoSize(lastWidth, lastHeight))
        }
    }

    /** Применяет режим кадра (вписать, растянуть, обрезать, 1:1). */
    fun applyAspect(mode: AspectMode, size: VideoSize) {
        lastMode = mode
        lastWidth = size.width
        lastHeight = size.height
        val (scaleX, scaleY) = AspectTransform.scale(
            mode = mode,
            videoWidth = size.width,
            videoHeight = size.height,
            viewWidth = width,
            viewHeight = height,
        )
        val matrix = Matrix()
        matrix.setScale(scaleX, scaleY, width / 2f, height / 2f)
        setTransform(matrix)
    }
}
