package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.AuraApplication
import com.example.LyricsRepository
import com.example.OnlineCacheHolder
import com.example.OnlineMusicRepository
import com.example.OnlineTasteEngine
import com.example.audio.AmbientPalette
import com.example.audio.ArtworkPaletteExtractor
import com.example.audio.AudioAnalysisData
import com.example.audio.DeviceVolumeMemory
import com.example.data.model.*
import com.example.data.repository.UserProfileManager
import com.example.lyrics.LrcParser
import com.example.service.AudioPlaybackService
import com.example.ui.components.DuplicateGroup
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class MusicPlayerViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as AuraApplication
    private val repository = app.repository
    private val audioEngine = app.audioEngine
    private val analysisEngine = app.audioAnalysisEngine
    private val trackAnalyzer = app.trackAnalyzer

    // UI state
    val allTracks: StateFlow<List<Track>> = repository.allTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteTracks: StateFlow<List<Track>> = repository.favoriteTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentlyPlayed: StateFlow<List<Track>> = repository.recentlyPlayed
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val mostPlayed: StateFlow<List<Track>> = repository.mostPlayed
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentlyAdded: StateFlow<List<Track>> = repository.recentlyAdded
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val playlists: StateFlow<List<Playlist>> = repository.playlists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val hiddenDuplicates: StateFlow<List<Track>> = repository.hiddenDuplicates
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val instrumentalTracks: StateFlow<List<Track>> = repository.instrumentalTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val analysisData: StateFlow<AudioAnalysisData> = analysisEngine.analysisState

    // High-frequency playback position isolated to prevent recomposition cascades
    val currentPositionMs: StateFlow<Long> = audioEngine.currentPosition

    private val _playbackState = MutableStateFlow(PlaybackState())
    val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

    private val _appSettings = MutableStateFlow(loadPersistedSettings())
    val appSettings: StateFlow<AppSettings> = _appSettings.asStateFlow()

    // Audio Profile of currently playing track (Waveform Envelope & Tempo)
    private val _currentTrackAudioProfile = MutableStateFlow<TrackAudioProfile?>(null)
    val currentTrackAudioProfile: StateFlow<TrackAudioProfile?> = _currentTrackAudioProfile.asStateFlow()

    // Smart Features State
    private val _onThisDayHighlight = MutableStateFlow<TopSongItem?>(null)
    val onThisDayHighlight: StateFlow<TopSongItem?> = _onThisDayHighlight.asStateFlow()

    private val _weeklyRecapStats = MutableStateFlow<WrappedStats?>(null)
    val weeklyRecapStats: StateFlow<WrappedStats?> = _weeklyRecapStats.asStateFlow()

    private val _timeSlotTracks = MutableStateFlow<List<Track>>(emptyList())
    val timeSlotTracks: StateFlow<List<Track>> = _timeSlotTracks.asStateFlow()

    private val _onlineTrendingTracks = MutableStateFlow<List<Track>>(emptyList())
    val onlineTrendingTracks: StateFlow<List<Track>> = _onlineTrendingTracks.asStateFlow()

    private val _selectedTrendingMode = MutableStateFlow("FOR_YOU")
    val selectedTrendingMode: StateFlow<String> = _selectedTrendingMode.asStateFlow()

    private val _isLoadingOnlineRecommendations = MutableStateFlow(false)
    val isLoadingOnlineRecommendations: StateFlow<Boolean> = _isLoadingOnlineRecommendations.asStateFlow()

    private val _userTopArtists = MutableStateFlow<List<String>>(emptyList())
    val userTopArtists: StateFlow<List<String>> = _userTopArtists.asStateFlow()

    private val _onlineRecentTracks = MutableStateFlow<List<Track>>(emptyList())
    val onlineRecentTracks: StateFlow<List<Track>> = _onlineRecentTracks.asStateFlow()

    private val _duplicateGroups = MutableStateFlow<List<DuplicateGroup>>(emptyList())
    val duplicateGroups: StateFlow<List<DuplicateGroup>> = _duplicateGroups.asStateFlow()

    private val _unlockedStyles = MutableStateFlow<List<String>>(listOf("default"))
    val unlockedStyles: StateFlow<List<String>> = _unlockedStyles.asStateFlow()

    val didRestoreSession = MutableStateFlow(false)
    val isScanningMedia = MutableStateFlow(false)

    // Wrapped Statistics States
    private val _wrappedPeriods = MutableStateFlow<List<WrappedPeriod>>(emptyList())
    val wrappedPeriods: StateFlow<List<WrappedPeriod>> = _wrappedPeriods.asStateFlow()

    private val _selectedWrappedPeriod = MutableStateFlow<WrappedPeriod?>(null)
    val selectedWrappedPeriod: StateFlow<WrappedPeriod?> = _selectedWrappedPeriod.asStateFlow()

    private val _wrappedStats = MutableStateFlow<WrappedStats?>(null)
    val wrappedStats: StateFlow<WrappedStats?> = _wrappedStats.asStateFlow()

    private val _activePreset = MutableStateFlow(VisualizerPreset.SOFT)
    val activePreset: StateFlow<VisualizerPreset> = _activePreset.asStateFlow()

    private val _activePalette = MutableStateFlow(
        AmbientPalette(
            primary = Color(0xFF8B5CF6),
            secondary = Color(0xFF38BDF8),
            haloGlow = Color(0x338B5CF6),
            accent = Color(0xFFC084FC)
        )
    )
    val activePalette: StateFlow<AmbientPalette> = _activePalette.asStateFlow()

    private val _currentLyrics = MutableStateFlow<List<LyricsLine>>(emptyList())
    val currentLyrics: StateFlow<List<LyricsLine>> = _currentLyrics.asStateFlow()

    private val _currentLyricsEntity = MutableStateFlow<LyricsEntity?>(null)
    val currentLyricsEntity: StateFlow<LyricsEntity?> = _currentLyricsEntity.asStateFlow()

    // Screen presentation states
    val isNowPlayingExpanded = MutableStateFlow(false)
    val isImmersiveMode = MutableStateFlow(false)
    val showLyricsEditor = MutableStateFlow(false)
    val showEqualizer = MutableStateFlow(false)
    val showQueue = MutableStateFlow(false)
    val showSleepTimer = MutableStateFlow(false)
    val showShareCard = MutableStateFlow<Track?>(null)
    val editingTrackMetadata = MutableStateFlow<Track?>(null)
    val showHearingProfileTest = MutableStateFlow(false)
    val showDuplicatesReview = MutableStateFlow(false)

    val connectedAudioDevice = audioEngine.connectedDevice
    val availableOutputDevices = audioEngine.availableOutputDevices
    val autoMixEnabled = audioEngine.autoMixEnabled
    val loopStartMs = audioEngine.loopStartMs
    val loopEndMs = audioEngine.loopEndMs

    data class DynamicIslandToast(
        val id: Long = System.currentTimeMillis(),
        val title: String,
        val subtitle: String? = null,
        val emoji: String = "🎵",
        val isAccent: Boolean = false
    )

    private val _dynamicToast = MutableStateFlow<DynamicIslandToast?>(null)
    val dynamicToast: StateFlow<DynamicIslandToast?> = _dynamicToast.asStateFlow()
    private var toastDismissJob: Job? = null
    private var hiddenBufferWarmJob: Job? = null
    private var trackLoadJob: Job? = null

    fun showDynamicToast(title: String, subtitle: String? = null, emoji: String = "✨", isAccent: Boolean = false) {
        toastDismissJob?.cancel()
        val evt = DynamicIslandToast(
            id = System.currentTimeMillis(),
            title = title,
            subtitle = subtitle,
            emoji = emoji,
            isAccent = isAccent
        )
        _dynamicToast.value = evt
        toastDismissJob = viewModelScope.launch {
            kotlinx.coroutines.delay(2700L)
            if (_dynamicToast.value?.id == evt.id) {
                _dynamicToast.value = null
            }
        }
    }

    fun dismissDynamicToast() {
        toastDismissJob?.cancel()
        _dynamicToast.value = null
    }

    fun toggleAutoMix() {
        val next = !audioEngine.autoMixEnabled.value
        audioEngine.setAutoMixEnabled(next)
        val isFa = _appSettings.value.language == AppLanguage.PERSIAN
        showDynamicToast(
            title = if (isFa) {
                if (next) "اتومیکس فعال شد" else "اتومیکس خاموش شد"
            } else {
                if (next) "AutoMix Enabled" else "AutoMix Off"
            },
            subtitle = if (isFa) {
                if (next) "میکس نرم ۴ ثانیه‌ای بین آهنگ‌ها" else "پخش استاندارد"
            } else {
                if (next) "Smooth 4s crossfade active" else "Standard transitions"
            },
            emoji = "🎛️",
            isAccent = next
        )
    }

    fun refreshOutputDevices() {
        audioEngine.refreshAudioOutputDevices()
    }

    fun setAbLoop(startMs: Long?, endMs: Long?) {
        audioEngine.setAbLoop(startMs, endMs)
    }

    fun clearAbLoop() {
        audioEngine.clearAbLoop()
    }

    private var lyricsJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var hasRestoredPlayback = false
    private var trackStartPlayTimestamp: Long = 0L
    private var activePlayingTrackRef: Track? = null
    private var previousDeviceName: String? = null

    // متغیرهای ردیابی دقیق «نصف آهنگ» (۵۰٪) برای تبلیغ و کارنامه شنیداری (وارپ)
    private var hasCountedCurrentTrackForAd = false
    private var lastObservedPositionMs: Long = 0L
    private var activeActualListenedMs: Long = 0L
    private var hasCountedCurrentTrackForWrapped = false
    private var activeWrappedEventId: Long = 0L
    private var lastWrappedDbSyncMs: Long = 0L

    init {
        _activePalette.value = ArtworkPaletteExtractor.extract(null, _appSettings.value, app)
        applySettingsToEngines(_appSettings.value)

        // Load wrapped periods
        refreshWrappedPeriods()

        // Wire AudioPlaybackService notification & media session handlers
        AudioPlaybackService.actionHandler = { action ->
            when (action) {
                "PLAY", "PLAY_PAUSE" -> togglePlayPause()
                "PAUSE" -> pause()
                "NEXT" -> nextTrack()
                "PREVIOUS" -> previousTrack()
                "STOP" -> pause()
                "HEADPHONES_DISCONNECTED" -> pause()
            }
        }
        AudioPlaybackService.seekHandler = { pos ->
            seekTo(pos)
        }

        // Wire audio engine callbacks
        audioEngine.setRepeatMode(_playbackState.value.repeatMode)
        audioEngine.onTrackCompleted = {
            handleTrackCompleted()
        }

        audioEngine.onError = { err ->
            _playbackState.update { it.copy(status = PlayerStatus.ERROR, errorMessage = err) }
            handleTrackError()
        }

        // بررسی هوشمند و لحظه‌ای شرط «نصف آهنگ» (totalDuration / 2) برای وارپ و تبلیغ تپسل
        viewModelScope.launch {
            audioEngine.currentPosition.collect { currentPosition ->
                _playbackState.update { it.copy(currentPositionMs = currentPosition) }

                val isPlayingNow = audioEngine.status.value == PlayerStatus.PLAYING
                val posDelta = currentPosition - lastObservedPositionMs
                lastObservedPositionMs = currentPosition
                if (isPlayingNow && posDelta in 1L..1500L) {
                    activeActualListenedMs += posDelta
                }

                val currentTrack = activePlayingTrackRef ?: _playbackState.value.currentTrack
                val totalDuration = audioEngine.duration.value.takeIf { it > 1000L }
                    ?: _playbackState.value.durationMs.takeIf { it > 1000L }
                    ?: currentTrack?.durationMs?.takeIf { it > 1000L }
                    ?: 0L

                if (totalDuration > 0L && currentTrack != null) {
                    val halfDurationMs = (totalDuration / 2L).coerceAtLeast(10_000L)
                    val reachedHalfPosition = currentPosition >= halfDurationMs
                    val listenedHalfDuration = activeActualListenedMs >= (halfDurationMs * 95L / 100L)

                    // ۱. فقط برای کاربران عادی (غیر VIP) و فقط پس از گوش دادن واقعی به نصف آهنگ
                    if (!com.example.monetization.EntitlementManager.isPremium.value && !hasCountedCurrentTrackForAd) {
                        if (reachedHalfPosition && listenedHalfDuration) {
                            hasCountedCurrentTrackForAd = true
                            com.example.monetization.TapsellPlus.onTrackPlayed(
                                context = getApplication(),
                                zoneId = ""
                            )
                        }
                    }

                    // ۲. ثبت در وارپ (Wrapped) و تاریخچه پخش: اکیداً فقط وقتی که حداقل نصف آهنگ واقعاً گوش داده شده باشد!
                    if (!hasCountedCurrentTrackForWrapped && reachedHalfPosition && listenedHalfDuration) {
                        hasCountedCurrentTrackForWrapped = true
                        val trackWithRealDuration = currentTrack.copy(durationMs = totalDuration)
                        val listenedSnapshot = maxOf(activeActualListenedMs, halfDurationMs).coerceAtMost(totalDuration)
                        val sessionTs = trackStartPlayTimestamp.takeIf { it > 0L } ?: System.currentTimeMillis()
                        lastWrappedDbSyncMs = listenedSnapshot

                        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                            val insertedId = repository.recordPlaybackSession(
                                track = trackWithRealDuration,
                                durationListenedMs = listenedSnapshot,
                                fullTrackDurationMs = totalDuration,
                                wasSkipped = false,
                                eventId = 0L,
                                sessionTimestamp = sessionTs
                            )
                            if (insertedId > 0L) {
                                activeWrappedEventId = insertedId
                            }
                            repository.recordPlay(trackWithRealDuration.id)
                            if (
                                trackWithRealDuration.uri.startsWith("http") ||
                                trackWithRealDuration.id.startsWith("online_") ||
                                trackWithRealDuration.id.startsWith("cf_")
                            ) {
                                OnlineTasteEngine.recordTrackListen(app, trackWithRealDuration)
                                _onlineRecentTracks.value = OnlineTasteEngine.getRecentOnlineTracks(app)
                                _userTopArtists.value = OnlineTasteEngine.getTopArtistsForUser(
                                    app,
                                    recentlyPlayed.value,
                                    favoriteTracks.value
                                )
                            }
                            UserProfileManager.refreshProfileWithDatabase(app, repository)
                            refreshCurrentWrappedStats()
                        }
                    } else if (hasCountedCurrentTrackForWrapped && activeWrappedEventId > 0L) {
                        // بروزرسانی زمان واقعی گوش دادن پس از رد کردن نیمه آهنگ (بدون شمارش تکراری تعداد پخش)
                        val clampedListened = activeActualListenedMs.coerceAtMost(totalDuration)
                        if (clampedListened - lastWrappedDbSyncMs >= 5_000L) {
                            lastWrappedDbSyncMs = clampedListened
                            val trackWithRealDuration = currentTrack.copy(durationMs = totalDuration)
                            val eventIdSnapshot = activeWrappedEventId
                            val sessionTs = trackStartPlayTimestamp.takeIf { it > 0L } ?: System.currentTimeMillis()
                            viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                repository.recordPlaybackSession(
                                    track = trackWithRealDuration,
                                    durationListenedMs = clampedListened,
                                    fullTrackDurationMs = totalDuration,
                                    wasSkipped = false,
                                    eventId = eventIdSnapshot,
                                    sessionTimestamp = sessionTs
                                )
                                refreshCurrentWrappedStats()
                            }
                        }
                    }
                }
            }
        }

        // Maintain duration and status
        viewModelScope.launch {
            audioEngine.duration.collect { dur ->
                if (dur > 1000L && activePlayingTrackRef != null && activePlayingTrackRef?.durationMs != dur) {
                    activePlayingTrackRef = activePlayingTrackRef?.copy(durationMs = dur)
                }
                _playbackState.update { state ->
                    val updatedTrack = if (dur > 1000L && state.currentTrack != null && state.currentTrack.durationMs != dur) {
                        state.currentTrack.copy(durationMs = dur)
                    } else {
                        state.currentTrack
                    }
                    state.copy(durationMs = dur, currentTrack = updatedTrack)
                }
            }
        }

        viewModelScope.launch {
            audioEngine.extractedArtworkUri.collect { pair ->
                val (trackId, artPath) = pair ?: return@collect
                val current = _playbackState.value.currentTrack
                if (current != null && current.id == trackId && current.artworkUri != artPath) {
                    val updatedTrack = current.copy(artworkUri = artPath)
                    _playbackState.update { state ->
                        state.copy(
                            currentTrack = updatedTrack,
                            queue = state.queue.map { if (it.id == trackId && it.artworkUri.isNullOrBlank()) it.copy(artworkUri = artPath) else it }
                        )
                    }
                    viewModelScope.launch(kotlinx.coroutines.Dispatchers.Default) {
                        val extractedPalette = ArtworkPaletteExtractor.extract(
                            track = updatedTrack,
                            appSettings = _appSettings.value,
                            context = app
                        )
                        _activePalette.value = extractedPalette
                    }
                }
            }
        }

        viewModelScope.launch {
            audioEngine.status.collect { st ->
                val isPlaying = st == PlayerStatus.PLAYING
                analysisEngine.isPlaybackActive = isPlaying
                _playbackState.update { it.copy(status = st, isPlayWhenReady = audioEngine.isPlayWhenReady.value) }

                val track = _playbackState.value.currentTrack
                if (track != null) {
                    AudioPlaybackService.update(
                        context = app,
                        title = track.title,
                        artist = track.artist,
                        album = track.album,
                        artworkUri = track.artworkUri,
                        isPlaying = isPlaying,
                        durationMs = _playbackState.value.durationMs,
                        positionMs = audioEngine.currentPosition.value
                    )
                }
            }
        }

        viewModelScope.launch {
            audioEngine.isPlayWhenReady.collect { pwr ->
                _playbackState.update { it.copy(isPlayWhenReady = pwr) }
            }
        }

        viewModelScope.launch {
            audioEngine.audioSessionId.collect { sid ->
                analysisEngine.attachToAudioSession(sid)
            }
        }

        // Feature 8: Per-Device Volume Memory Monitor + Dynamic Island Connection Toast
        viewModelScope.launch {
            audioEngine.connectedDevice.collect { device ->
                val newName = device?.name ?: "Built-in Speaker"
                if (previousDeviceName != null && previousDeviceName != newName) {
                    // Save previous device volume
                    DeviceVolumeMemory.saveVolume(app, previousDeviceName!!, _playbackState.value.volume)
                    // Restore new device volume without forcing a loud jump
                    val restoredVol = DeviceVolumeMemory.getSavedVolume(
                        app,
                        newName,
                        defaultVolume = _playbackState.value.volume
                    )
                    audioEngine.setVolume(restoredVol)
                    _playbackState.update { it.copy(volume = restoredVol) }

                    if (device != null) {
                        val isFa = _appSettings.value.language == AppLanguage.PERSIAN
                        showDynamicToast(
                            title = device.name,
                            subtitle = if (isFa) "خروجی صدا متصل شد" else "Audio Output Connected",
                            emoji = if (device.isAirPods) "🎧" else if (device.isBluetooth) "🔊" else "🎧",
                            isAccent = true
                        )
                    }
                }
                previousDeviceName = newName
            }
        }

        // بارگذاری اولیه پیشنهادهای آنلاین ساعتی و ترند آمریکا و جهان بر اساس سلیقه کاربر
        OnlineCacheHolder.refreshDownloadedSet(app)
        _onlineRecentTracks.value = OnlineTasteEngine.getRecentOnlineTracks(app)
        refreshOnlineRecommendations()

        // Feature 14: Instant Resume
        viewModelScope.launch {
            allTracks.collect { tracks ->
                if (tracks.isNotEmpty() && !hasRestoredPlayback) {
                    hasRestoredPlayback = true
                    restoreLastPlaybackIfAvailable(tracks)
                    checkSmartFeatures()
                }
            }
        }

        // Live real-time detection of newly downloaded songs
        repository.startObservingMediaStore(viewModelScope) {
            checkSmartFeatures()
        }
    }

    fun selectTrendingMode(mode: String) {
        _selectedTrendingMode.value = mode
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _isLoadingOnlineRecommendations.value = true
            val topArtists = OnlineTasteEngine.getTopArtistsForUser(
                context = app,
                localRecent = recentlyPlayed.value,
                localFavorites = favoriteTracks.value
            )
            _userTopArtists.value = topArtists
            val trending = OnlineTasteEngine.fetchTrendingAndTasteFeed(app, mode, topArtists)
            if (trending.isNotEmpty()) {
                _onlineTrendingTracks.value = trending
            }
            _isLoadingOnlineRecommendations.value = false
        }
    }

    fun refreshOnlineRecommendations() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _isLoadingOnlineRecommendations.value = true
            try {
                val topArtists = OnlineTasteEngine.getTopArtistsForUser(
                    context = app,
                    localRecent = recentlyPlayed.value,
                    localFavorites = favoriteTracks.value
                )
                _userTopArtists.value = topArtists
                val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)

                val onlineTimeSlot = OnlineTasteEngine.fetchOnlineTimeSlotTracks(app, hour, topArtists)
                if (onlineTimeSlot.isNotEmpty()) {
                    _timeSlotTracks.value = onlineTimeSlot
                }

                val trending = OnlineTasteEngine.fetchTrendingAndTasteFeed(
                    context = app,
                    mode = _selectedTrendingMode.value,
                    topArtists = topArtists
                )
                if (trending.isNotEmpty()) {
                    _onlineTrendingTracks.value = trending
                }
            } catch (_: Exception) {
            } finally {
                _isLoadingOnlineRecommendations.value = false
            }
        }
    }

    /**
     * دانلود انتخابی آهنگ در فضای گوشی و افزودن دائمی به آرشیو آهنگ‌های کاربر
     * (برای کاربران عادی با فراخوانی تبلیغ جایزه‌دار تپسل و برای کاربران VIP مستقیم)
     */
    fun downloadTrackToDeviceLibrary(track: Track) {
        com.example.monetization.TapsellPlus.showRewardedAd(
            context = app,
            zoneId = "" // TODO: Insert Rewarded Zone ID
        ) {
            OnlineCacheHolder.downloadTrackExplicitly(app, track) { downloadedFile ->
                if (downloadedFile != null) {
                    viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                        val realDurMs = try {
                            val mmr = android.media.MediaMetadataRetriever()
                            mmr.setDataSource(downloadedFile.absolutePath)
                            val d = mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                            mmr.release()
                            if (d != null && d > 5_000L) d else track.durationMs
                        } catch (_: Exception) {
                            track.durationMs
                        }
                        val savedTrack = track.copy(
                            uri = downloadedFile.absolutePath,
                            durationMs = realDurMs,
                            dateAdded = System.currentTimeMillis(),
                            isDemo = false
                        )
                        repository.saveDownloadedTrackToLibrary(savedTrack)
                    }
                    val isFa = _appSettings.value.language == AppLanguage.PERSIAN
                    android.widget.Toast.makeText(
                        app,
                        if (isFa) "«${track.title}» دانلود شد و به آهنگ‌های گوشی اضافه گردید ✓" else "\"${track.title}\" saved to device songs ✓",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                } else {
                    val isFa = _appSettings.value.language == AppLanguage.PERSIAN
                    android.widget.Toast.makeText(
                        app,
                        if (isFa) "خطا در دانلود فایل صوتی" else "Failed to download track",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    fun refreshUnlockedStyles() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val unlocked = repository.checkMilestones().toMutableList()
            if (com.example.monetization.EntitlementManager.hasAccess(app, "now_playing_vinyl")) {
                if (!unlocked.contains("vinyl_turntable")) {
                    unlocked.add("vinyl_turntable")
                }
            }
            _unlockedStyles.value = unlocked
        }
    }

    suspend fun getListeningStatsForAchievements(): Triple<Long, Int, Int> {
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val events = repository.getAllPlaybackEvents()
            val totalMs = events.sumOf { it.durationListenedMs }
            val uniqueTracks = events.map { it.trackId }.distinct().size
            val sdf = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US)
            val days = events.map { sdf.format(java.util.Date(it.timestamp)) }.distinct().size
            Triple(totalMs, uniqueTracks, days.coerceAtLeast(1))
        }
    }

    private fun checkSmartFeatures() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            // Check milestones (e.g. Vinyl turntable style + Entitlement)
            val unlocked = repository.checkMilestones().toMutableList()
            if (com.example.monetization.EntitlementManager.hasAccess(app, "now_playing_vinyl")) {
                if (!unlocked.contains("vinyl_turntable")) {
                    unlocked.add("vinyl_turntable")
                }
            }
            _unlockedStyles.value = unlocked

            // Time of day recommendation tracks (prioritize online recommendations; fallback to local only if offline)
            if (_timeSlotTracks.value.isEmpty()) {
                val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
                val topArtists = OnlineTasteEngine.getTopArtistsForUser(app, recentlyPlayed.value, favoriteTracks.value)
                val onlineRecs = OnlineTasteEngine.fetchOnlineTimeSlotTracks(app, hour, topArtists)
                _timeSlotTracks.value = onlineRecs.ifEmpty { repository.getTracksForCurrentTimeSlot(12) }
            }

            // Background audio profile analysis
            repository.ensureAudioProfilesAnalyzed(
                analyzer = trackAnalyzer,
                ctx = app,
                isPlaying = _playbackState.value.isPlaying,
                batterySaver = _appSettings.value.batterySaver
            )
        }
    }

    private fun handleTrackError() {
        val state = _playbackState.value
        val cur = state.currentTrack
        if (cur != null && (cur.uri.startsWith("http://") || cur.uri.startsWith("https://"))) {
            return
        }
        if (state.queue.size > 1) {
            viewModelScope.launch {
                kotlinx.coroutines.delay(600L)
                nextTrack()
            }
        }
    }

    /**
     * نهایی‌سازی جلسه گوش دادن به آهنگ فعلی هنگام تعویض یا اتمام آهنگ:
     * تا وقتی که آهنگ حداقل تا نیمه (۵۰٪) گوش داده نشده باشد، مطلقاً در وارپ ثبت نمی‌شود.
     */
    private fun commitActiveListeningSession(wasSkipped: Boolean) {
        val prevTrack = activePlayingTrackRef ?: return
        val startTs = trackStartPlayTimestamp
        val totalDuration = audioEngine.duration.value.takeIf { it > 1000L }
            ?: _playbackState.value.durationMs.takeIf { it > 1000L }
            ?: prevTrack.durationMs.takeIf { it > 1000L }
            ?: 180_000L
        val halfDurationMs = (totalDuration / 2L).coerceAtLeast(10_000L)
        val playerPosMs = audioEngine.currentPosition.value.coerceAtLeast(0L)
        val listenedMs = activeActualListenedMs.coerceIn(0L, totalDuration)

        val wasAlreadyCounted = hasCountedCurrentTrackForWrapped
        val existingEventId = activeWrappedEventId
        val qualifiedNow = !wasAlreadyCounted &&
            playerPosMs >= halfDurationMs &&
            listenedMs >= (halfDurationMs * 95L / 100L)

        // ریست متغیرهای جلسه برای آهنگ بعدی
        trackStartPlayTimestamp = 0L
        activePlayingTrackRef = null
        lastObservedPositionMs = 0L
        activeActualListenedMs = 0L
        hasCountedCurrentTrackForWrapped = false
        activeWrappedEventId = 0L
        lastWrappedDbSyncMs = 0L

        if (!wasAlreadyCounted && !qualifiedNow) {
            // کاربر قبل از رسیدن به نصف آهنگ آن را رد کرده است -> مطلقاً در وارپ ثبت نشود!
            return
        }

        val finalListenedMs = if (!wasSkipped && listenedMs >= (halfDurationMs * 95L / 100L)) {
            maxOf(listenedMs, totalDuration)
        } else {
            maxOf(listenedMs, halfDurationMs).coerceAtMost(totalDuration)
        }
        val trackSnapshot = prevTrack.copy(durationMs = totalDuration)
        val sessionTimestamp = startTs.takeIf { it > 0L } ?: System.currentTimeMillis()

        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            if (wasAlreadyCounted && existingEventId > 0L) {
                // فقط مدت زمان نهایی گوش دادن همان رکورد ثبت‌شده را آپدیت کن (بدون افزایش مجدد تعداد پخش)
                repository.recordPlaybackSession(
                    track = trackSnapshot,
                    durationListenedMs = finalListenedMs,
                    fullTrackDurationMs = totalDuration,
                    wasSkipped = wasSkipped,
                    eventId = existingEventId,
                    sessionTimestamp = sessionTimestamp
                )
            } else if (qualifiedNow) {
                repository.recordPlay(trackSnapshot.id)
                repository.recordPlaybackSession(
                    track = trackSnapshot,
                    durationListenedMs = finalListenedMs,
                    fullTrackDurationMs = totalDuration,
                    wasSkipped = wasSkipped,
                    eventId = 0L,
                    sessionTimestamp = sessionTimestamp
                )
                if (
                    trackSnapshot.uri.startsWith("http") ||
                    trackSnapshot.id.startsWith("online_") ||
                    trackSnapshot.id.startsWith("cf_")
                ) {
                    OnlineTasteEngine.recordTrackListen(app, trackSnapshot)
                    _onlineRecentTracks.value = OnlineTasteEngine.getRecentOnlineTracks(app)
                    _userTopArtists.value = OnlineTasteEngine.getTopArtistsForUser(
                        app,
                        recentlyPlayed.value,
                        favoriteTracks.value
                    )
                }
            }
            UserProfileManager.refreshProfileWithDatabase(app, repository)
            refreshCurrentWrappedStats()
        }
    }

    private fun playTrackInternal(track: Track, queue: List<Track>, queueIndex: Int, startPositionMs: Long = 0L) {
        // Cancel any in-flight track switch immediately so rapid Next-Next-Next taps never queue up lag
        trackLoadJob?.cancel()
        hiddenBufferWarmJob?.cancel()

        // ۱. نهایی‌سازی آهنگ قبلی (اگر زیر ۵۰٪ بوده، کاملاً نادیده گرفته می‌شود)
        commitActiveListeningSession(wasSkipped = true)

        val effectiveTrack = track.copy(isFavorite = repository.isTrackLiked(track.id, track.isFavorite))
        val safeIdx = queueIndex.coerceIn(0, (queue.size - 1).coerceAtLeast(0))

        // ۲. ریست فوری شمارنده‌ها و آپدیت Optimistic با تاخیر 0ms روی Main Thread
        hasCountedCurrentTrackForAd = false
        hasCountedCurrentTrackForWrapped = false
        activeWrappedEventId = 0L
        lastWrappedDbSyncMs = 0L
        lastObservedPositionMs = startPositionMs
        activeActualListenedMs = 0L
        activePlayingTrackRef = effectiveTrack
        trackStartPlayTimestamp = System.currentTimeMillis()

        _currentLyrics.value = emptyList()
        _currentLyricsEntity.value = null

        _playbackState.update {
            it.copy(
                currentTrack = effectiveTrack,
                queue = queue,
                queueIndex = safeIdx,
                status = PlayerStatus.BUFFERING,
                isPlayWhenReady = true,
                currentPositionMs = startPositionMs,
                durationMs = effectiveTrack.durationMs
            )
        }

        // ۳. انتقال تمام عملیات دیسک، کش، تحلیل صدا، پالت رنگ و دیتابیس به Dispatchers.IO با قابلیت لغو فوری
        trackLoadJob = viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val cachedFile = OnlineCacheHolder.getCachedFileIfPresent(app, effectiveTrack.id)
                ?: OnlineCacheHolder.getStreamBufferFileIfPresent(app, effectiveTrack.id)

            val readyTrack = if (cachedFile != null) {
                effectiveTrack.copy(uri = cachedFile.absolutePath)
            } else if (effectiveTrack.uri.startsWith("/")) {
                val resolved = OnlineMusicRepository.resolveWorkerUrl(effectiveTrack.uri)
                if (resolved.startsWith("http")) effectiveTrack.copy(uri = resolved) else effectiveTrack
            } else {
                effectiveTrack
            }

            if (coroutineContext[kotlinx.coroutines.Job]?.isActive != true) return@launch

            // ExoPlayer APIs must execute on the application's main looper, while all I/O stays off Main
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                if (_playbackState.value.currentTrack?.id != effectiveTrack.id) return@withContext
                audioEngine.playTrack(readyTrack, startPositionMs)
                AudioPlaybackService.update(
                    context = app,
                    title = effectiveTrack.title,
                    artist = effectiveTrack.artist,
                    album = effectiveTrack.album,
                    artworkUri = effectiveTrack.artworkUri,
                    isPlaying = true,
                    durationMs = effectiveTrack.durationMs,
                    positionMs = startPositionMs
                )
            }

            if (coroutineContext[kotlinx.coroutines.Job]?.isActive != true) return@launch

            // Background hidden stream buffer warm-up (4.5s delay so it never competes with playback start)
            if (cachedFile == null && (readyTrack.uri.startsWith("http://") || readyTrack.uri.startsWith("https://"))) {
                hiddenBufferWarmJob = viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                    kotlinx.coroutines.delay(4500L)
                    if (_playbackState.value.currentTrack?.id == readyTrack.id &&
                        audioEngine.status.value == PlayerStatus.PLAYING
                    ) {
                        OnlineCacheHolder.warmStreamBufferInBackground(app, readyTrack) { bufferedFile ->
                            if (bufferedFile != null && _playbackState.value.currentTrack?.id == readyTrack.id) {
                                if (audioEngine.status.value == PlayerStatus.ERROR) {
                                    viewModelScope.launch(kotlinx.coroutines.Dispatchers.Main.immediate) {
                                        audioEngine.playTrack(
                                            readyTrack.copy(uri = bufferedFile.absolutePath),
                                            0L,
                                            autoPlay = _playbackState.value.isPlayWhenReady
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Extract artwork palette (<3ms with 100-entry LruCache + 64x64 downscale)
            launch(kotlinx.coroutines.Dispatchers.Default) {
                val palette = ArtworkPaletteExtractor.extract(effectiveTrack, _appSettings.value, app)
                if (_playbackState.value.currentTrack?.id == effectiveTrack.id) {
                    _activePalette.value = palette
                }
            }

            // Load lyrics asynchronously without blocking track switch
            loadLyricsForTrack(effectiveTrack)

            // Audio profile / waveform envelope off main thread
            launch(kotlinx.coroutines.Dispatchers.IO) {
                var profile = repository.getAudioProfile(effectiveTrack.id)
                if (profile == null) {
                    profile = trackAnalyzer.analyze(app, effectiveTrack)
                    if (!effectiveTrack.uri.startsWith("http://") && !effectiveTrack.uri.startsWith("https://")) {
                        repository.saveAudioProfile(profile)
                    }
                }
                if (_playbackState.value.currentTrack?.id == effectiveTrack.id) {
                    _currentTrackAudioProfile.value = profile
                    if (!effectiveTrack.uri.startsWith("http://") && !effectiveTrack.uri.startsWith("https://")) {
                        val envFloats = profile.waveformEnvelope
                            .split(",")
                            .mapNotNull { it.trim().toFloatOrNull() }
                            .toFloatArray()
                        audioEngine.setTrackWaveformEnvelope(envFloats)
                    }
                }
            }

            // Persist playback pointer & optionally preload next local track
            saveLastPlayback(effectiveTrack.id, queue.map { it.id }, startPositionMs)
            if (_appSettings.value.preloadNextTrack && queue.size > 1) {
                val nextIdx = (safeIdx + 1) % queue.size
                queue.getOrNull(nextIdx)?.let { nextTrack ->
                    if (!nextTrack.uri.startsWith("http://") && !nextTrack.uri.startsWith("https://")) {
                        audioEngine.preloadTrack(nextTrack)
                    }
                }
            }
        }
    }

    fun playTrack(track: Track, newQueue: List<Track>? = null, startPositionMs: Long = 0L) {
        // وقتی آهنگ جدیدی استارت می‌خورد، شمارنده این آهنگ ریست می‌شود
        hasCountedCurrentTrackForAd = false
        if (newQueue != null && newQueue.isNotEmpty()) {
            originalQueue = newQueue
            if (_playbackState.value.shuffleMode != ShuffleMode.OFF) {
                // Fisher-Yates unbiased shuffle over all eligible tracks, anchoring current track at 0
                val rest = newQueue.filter { it.id != track.id }.shuffled(java.util.Random())
                shuffledQueue = listOf(track) + rest
                playTrackInternal(track, shuffledQueue, 0, startPositionMs)
            } else {
                val idx = newQueue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                playTrackInternal(track, newQueue, idx, startPositionMs)
            }
        } else {
            // Inside existing queue
            if (_playbackState.value.shuffleMode != ShuffleMode.OFF) {
                if (shuffledQueue.isEmpty()) {
                    val pool = if (originalQueue.isNotEmpty()) originalQueue else _playbackState.value.queue.ifEmpty { listOf(track) }
                    val rest = pool.filter { it.id != track.id }.shuffled(java.util.Random())
                    shuffledQueue = listOf(track) + rest
                }
                val existingIdx = shuffledQueue.indexOfFirst { it.id == track.id }
                val targetIdx = if (existingIdx >= 0) existingIdx else 0
                playTrackInternal(track, shuffledQueue, targetIdx, startPositionMs)
            } else {
                val pool = if (originalQueue.isNotEmpty()) originalQueue else _playbackState.value.queue.ifEmpty { listOf(track) }
                val idx = pool.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                playTrackInternal(track, pool, idx, startPositionMs)
            }
        }
    }

    fun togglePlayPause() {
        val current = _playbackState.value
        val track = current.currentTrack
        if (track == null) {
            val first = allTracks.value.firstOrNull()
            if (first != null) playTrack(first, allTracks.value)
            return
        }
        if (!audioEngine.isPlayerReady || audioEngine.currentTrackId != track.id) {
            playTrack(track, current.queue, current.currentPositionMs)
            return
        }
        audioEngine.togglePlayPause()

        if (_playbackState.value.isPlayWhenReady) {
            saveLastPlayback(
                trackId = track.id,
                queueIds = current.queue.map { it.id },
                positionMs = audioEngine.currentPosition.value
            )
        }
    }

    fun play() {
        val current = _playbackState.value
        val track = current.currentTrack
        if (track == null) {
            val first = allTracks.value.firstOrNull()
            if (first != null) playTrack(first, allTracks.value)
            return
        }
        if (!audioEngine.isPlayerReady || audioEngine.currentTrackId != track.id) {
            playTrack(track, current.queue, current.currentPositionMs)
            return
        }
        audioEngine.play()
    }

    fun pause() {
        audioEngine.pause()
        _playbackState.value.currentTrack?.let { track ->
            saveLastPlayback(
                trackId = track.id,
                queueIds = _playbackState.value.queue.map { it.id },
                positionMs = audioEngine.currentPosition.value
            )
        }
    }

    fun nextTrack() {
        val state = _playbackState.value
        val activeQueue = state.queue
        if (activeQueue.isEmpty()) return
        val currentTrack = state.currentTrack

        val curIdx = if (currentTrack != null) {
            val found = activeQueue.indexOfFirst { it.id == currentTrack.id }
            if (found >= 0) found else state.queueIndex
        } else {
            state.queueIndex
        }
        val nextIdx = curIdx + 1

        if (nextIdx in activeQueue.indices) {
            val next = activeQueue[nextIdx]
            playTrackInternal(next, activeQueue, nextIdx)
        } else {
            // End of active queue reached
            when (state.repeatMode) {
                RepeatMode.ALL -> {
                    if (state.shuffleMode != ShuffleMode.OFF) {
                        // Unbiased reshuffle of entire context, avoiding starting with the same track if more than 1 song exists
                        val pool = if (originalQueue.isNotEmpty()) originalQueue else activeQueue
                        val rest = pool.filter { it.id != currentTrack?.id }.shuffled(java.util.Random())
                        shuffledQueue = if (currentTrack != null && rest.isNotEmpty()) rest + listOf(currentTrack) else pool.shuffled(java.util.Random())
                        val first = shuffledQueue.firstOrNull() ?: return
                        playTrackInternal(first, shuffledQueue, 0)
                    } else {
                        val first = activeQueue.firstOrNull() ?: return
                        playTrackInternal(first, activeQueue, 0)
                    }
                }
                RepeatMode.ONE -> {
                    if (currentTrack != null) {
                        playTrackInternal(currentTrack, activeQueue, curIdx)
                    }
                }
                RepeatMode.OFF -> {
                    audioEngine.pause()
                }
            }
        }
    }

    fun previousTrack() {
        val state = _playbackState.value
        if (state.currentPositionMs > 3000L) {
            seekTo(0L)
            return
        }
        val activeQueue = state.queue
        if (activeQueue.isEmpty()) return
        val currentTrack = state.currentTrack

        val curIdx = if (currentTrack != null) {
            val found = activeQueue.indexOfFirst { it.id == currentTrack.id }
            if (found >= 0) found else state.queueIndex
        } else {
            state.queueIndex
        }

        val prevIdx = if (curIdx > 0) {
            curIdx - 1
        } else {
            if (state.repeatMode == RepeatMode.ALL) {
                (activeQueue.size - 1).coerceAtLeast(0)
            } else {
                0
            }
        }
        val prev = activeQueue.getOrNull(prevIdx) ?: return
        playTrackInternal(prev, activeQueue, prevIdx)
    }

    private fun handleTrackCompleted() {
        val state = _playbackState.value
        val track = state.currentTrack
        commitActiveListeningSession(wasSkipped = false)

        if (state.repeatMode == RepeatMode.ONE) {
            if (track != null) {
                playTrackInternal(track, state.queue, state.queueIndex)
            }
            return
        }

        val activeQueue = state.queue
        if (activeQueue.isEmpty()) return
        val curIdx = if (track != null) {
            val found = activeQueue.indexOfFirst { it.id == track.id }
            if (found >= 0) found else state.queueIndex
        } else {
            state.queueIndex
        }
        val nextIdx = curIdx + 1

        if (nextIdx in activeQueue.indices) {
            val next = activeQueue[nextIdx]
            playTrackInternal(next, activeQueue, nextIdx)
        } else {
            if (state.repeatMode == RepeatMode.ALL) {
                if (state.shuffleMode != ShuffleMode.OFF) {
                    val pool = if (originalQueue.isNotEmpty()) originalQueue else activeQueue
                    val rest = pool.filter { it.id != track?.id }.shuffled(java.util.Random())
                    shuffledQueue = if (track != null && rest.isNotEmpty()) rest + listOf(track) else pool.shuffled(java.util.Random())
                    val first = shuffledQueue.firstOrNull() ?: return
                    playTrackInternal(first, shuffledQueue, 0)
                } else {
                    val first = activeQueue.firstOrNull() ?: return
                    playTrackInternal(first, activeQueue, 0)
                }
            } else {
                audioEngine.pause()
            }
        }
    }

    fun seekTo(positionMs: Long) {
        lastObservedPositionMs = positionMs
        audioEngine.seekTo(positionMs)
        _playbackState.update { it.copy(currentPositionMs = positionMs) }
        _playbackState.value.currentTrack?.let { track ->
            saveLastPlayback(track.id, _playbackState.value.queue.map { it.id }, positionMs)
        }
    }

    fun setVolume(vol: Float) {
        audioEngine.setVolume(vol)
        _playbackState.update { it.copy(volume = vol, isMuted = vol == 0f) }
        val dev = connectedAudioDevice.value?.name ?: "Built-in Speaker"
        DeviceVolumeMemory.saveVolume(app, dev, vol)
    }

    fun toggleShuffle() {
        val nextMode = when (_playbackState.value.shuffleMode) {
            ShuffleMode.OFF -> ShuffleMode.SHUFFLE
            ShuffleMode.SHUFFLE -> ShuffleMode.INTELLIGENT
            ShuffleMode.INTELLIGENT -> ShuffleMode.OFF
        }
        setShuffleMode(nextMode)
    }

    fun setShuffleMode(mode: ShuffleMode) {
        val currentQueue = _playbackState.value.queue
        val currentTrack = _playbackState.value.currentTrack

        if (mode != ShuffleMode.OFF) {
            if (originalQueue.isEmpty()) {
                originalQueue = currentQueue
            }
            val pool = if (originalQueue.isNotEmpty()) originalQueue else currentQueue
            if (currentTrack != null) {
                // Fisher-Yates unbiased shuffle with current song locked at index 0
                val rest = pool.filter { it.id != currentTrack.id }.shuffled(java.util.Random())
                shuffledQueue = listOf(currentTrack) + rest
            } else {
                shuffledQueue = pool.shuffled(java.util.Random())
            }
            _playbackState.update {
                it.copy(
                    shuffleMode = mode,
                    queue = shuffledQueue,
                    queueIndex = 0
                )
            }
        } else {
            // Restore normal sequential queue cleanly without restarting song or resetting position
            val restoredQueue = if (originalQueue.isNotEmpty()) originalQueue else currentQueue
            val idx = if (currentTrack != null) {
                val found = restoredQueue.indexOfFirst { it.id == currentTrack.id }
                if (found >= 0) found else 0
            } else 0
            _playbackState.update {
                it.copy(
                    shuffleMode = ShuffleMode.OFF,
                    queue = restoredQueue,
                    queueIndex = idx
                )
            }
        }
    }

    fun cycleRepeatMode() {
        val next = when (_playbackState.value.repeatMode) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
        setRepeatMode(next)
    }

    fun setRepeatMode(mode: RepeatMode) {
        audioEngine.setRepeatMode(mode)
        _playbackState.update { it.copy(repeatMode = mode) }
    }

    fun toggleFavorite(track: Track) {
        val currentFav = track.isFavorite
        val newFavState = !currentFav
        val cleanTarget = track.id.removePrefix("online_")
        if (_playbackState.value.currentTrack?.id == track.id || _playbackState.value.currentTrack?.id?.removePrefix("online_") == cleanTarget) {
            _playbackState.update {
                it.copy(currentTrack = it.currentTrack?.copy(isFavorite = newFavState))
            }
        }
        _playbackState.update { state ->
            val updatedQueue = state.queue.map { qTrack ->
                if (qTrack.id == track.id || qTrack.id.removePrefix("online_") == cleanTarget) {
                    qTrack.copy(isFavorite = newFavState)
                } else qTrack
            }
            state.copy(queue = updatedQueue)
        }

        viewModelScope.launch {
            try {
                repository.toggleTrackFavorite(track)
            } catch (_: Exception) {
                if (_playbackState.value.currentTrack?.id == track.id) {
                    _playbackState.update {
                        it.copy(currentTrack = it.currentTrack?.copy(isFavorite = currentFav))
                    }
                }
            }
        }
    }

    fun toggleLikedPlaylist(track: Track, onResult: ((Boolean) -> Unit)? = null) {
        viewModelScope.launch {
            try {
                val added = repository.toggleTrackInLikedPlaylist(track)
                onResult?.invoke(added)
            } catch (_: Exception) {}
        }
    }

    // Single source of truth queue state
    private var originalQueue: List<Track> = emptyList()
    private var shuffledQueue: List<Track> = emptyList()

    fun refreshUserProfile() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            UserProfileManager.refreshProfileWithDatabase(app, repository)
        }
    }

    private fun loadLyricsForTrack(track: Track) {
        val trackId = track.id
        lyricsJob?.cancel()
        lyricsJob = viewModelScope.launch {
            repository.getLyrics(trackId).collect { entity ->
                if (_playbackState.value.currentTrack?.id != trackId) return@collect
                _currentLyricsEntity.value = entity
                if (entity != null && entity.rawLrc.isNotBlank()) {
                    val parsed = LrcParser.parse(entity.rawLrc, entity.offsetMs)
                    _currentLyrics.value = parsed
                } else {
                    // دریافت خودکار متن هماهنگ آهنگ (Synced LRC / Plain) از LRCLIB برای آهنگ‌های آنلاین و آفلاین
                    val durationSec = (track.durationMs / 1000L).toInt().coerceAtLeast(30)
                    val fetchedLines = LyricsRepository.fetchLyrics(
                        artist = track.artist,
                        trackName = track.title,
                        durationSec = durationSec
                    )
                    if (_playbackState.value.currentTrack?.id == trackId) {
                        val effectiveDurMs = audioEngine.duration.value.takeIf { it > 1000L }
                            ?: _playbackState.value.durationMs.takeIf { it > 1000L }
                            ?: track.durationMs
                        val playerLines = LyricsRepository.toPlayerLyricsLines(fetchedLines, effectiveDurMs)
                        _currentLyrics.value = playerLines
                        if (fetchedLines.isNotEmpty() && fetchedLines.first().text != "متنی برای این آهنگ یافت نشد.") {
                            val syncedToSave = playerLines.map { com.example.LyricLine(it.timestampMs, it.text) }
                            val rawLrc = LyricsRepository.toRawLrcString(syncedToSave)
                            repository.saveLyrics(trackId, rawLrc, 0L)
                        }
                    }
                }
            }
        }
    }

    fun saveLyrics(trackId: String, rawLrc: String, offsetMs: Long = 0L) {
        viewModelScope.launch {
            repository.saveLyrics(trackId, rawLrc, offsetMs)
            _currentLyrics.value = LrcParser.parse(rawLrc, offsetMs)
        }
    }

    fun shiftLyricsOffset(deltaMs: Long) {
        val track = _playbackState.value.currentTrack ?: return
        val entity = _currentLyricsEntity.value ?: return
        val newOffset = entity.offsetMs + deltaMs
        saveLyrics(track.id, entity.rawLrc, newOffset)
    }

    // Queue actions
    fun playNextInQueue(track: Track) {
        val q = _playbackState.value.queue.toMutableList()
        val insertIdx = (_playbackState.value.queueIndex + 1).coerceAtMost(q.size)
        q.add(insertIdx, track)
        if (originalQueue.isNotEmpty()) {
            val oq = originalQueue.toMutableList()
            val curId = _playbackState.value.currentTrack?.id
            val oIdx = if (curId != null) (oq.indexOfFirst { it.id == curId } + 1).coerceIn(0, oq.size) else oq.size
            oq.add(oIdx, track)
            originalQueue = oq
        }
        if (shuffledQueue.isNotEmpty() && _playbackState.value.shuffleMode != ShuffleMode.OFF) {
            shuffledQueue = q
        }
        _playbackState.update { it.copy(queue = q) }
        val isFa = _appSettings.value.language == AppLanguage.PERSIAN
        showDynamicToast(
            title = if (isFa) "پخش بعدی تنظیم شد" else "Playing Next",
            subtitle = track.title,
            emoji = "⏭️"
        )
    }

    fun addToQueue(track: Track) {
        val q = _playbackState.value.queue.toMutableList()
        q.add(track)
        if (originalQueue.isNotEmpty()) {
            val oq = originalQueue.toMutableList()
            oq.add(track)
            originalQueue = oq
        }
        if (shuffledQueue.isNotEmpty() && _playbackState.value.shuffleMode != ShuffleMode.OFF) {
            shuffledQueue = q
        }
        _playbackState.update { it.copy(queue = q) }
        val isFa = _appSettings.value.language == AppLanguage.PERSIAN
        showDynamicToast(
            title = if (isFa) "به صف پخش اضافه شد" else "Added to Queue",
            subtitle = track.title,
            emoji = "🎶"
        )
    }

    fun removeFromQueue(index: Int) {
        val state = _playbackState.value
        if (index in state.queue.indices) {
            val removedTrack = state.queue[index]
            val q = state.queue.toMutableList()
            q.removeAt(index)
            if (originalQueue.isNotEmpty()) {
                originalQueue = originalQueue.filter { it.id != removedTrack.id }
            }
            if (shuffledQueue.isNotEmpty()) {
                shuffledQueue = shuffledQueue.filter { it.id != removedTrack.id }
            }
            val newIdx = if (index < state.queueIndex) (state.queueIndex - 1).coerceAtLeast(0) else state.queueIndex.coerceAtMost((q.size - 1).coerceAtLeast(0))
            _playbackState.update { it.copy(queue = q, queueIndex = newIdx) }
        }
    }

    fun reorderQueue(fromIndex: Int, toIndex: Int) {
        val state = _playbackState.value
        if (fromIndex in state.queue.indices && toIndex in state.queue.indices) {
            val q = state.queue.toMutableList()
            val item = q.removeAt(fromIndex)
            q.add(toIndex, item)
            var curIdx = state.queueIndex
            if (curIdx == fromIndex) curIdx = toIndex
            else if (fromIndex < curIdx && toIndex >= curIdx) curIdx--
            else if (fromIndex > curIdx && toIndex <= curIdx) curIdx++
            _playbackState.update { it.copy(queue = q, queueIndex = curIdx) }
        }
    }

    fun clearQueue() {
        val cur = _playbackState.value.currentTrack
        _playbackState.update {
            it.copy(
                queue = if (cur != null) listOf(cur) else emptyList(),
                queueIndex = 0
            )
        }
    }

    // Visualizer Controls & Presets
    fun setVisualizerMode(mode: VisualizerMode) {
        _appSettings.update { it.copy(visualizerMode = mode) }
    }

    fun setVisualizerPreset(preset: VisualizerPreset) {
        _activePreset.value = preset
        _appSettings.update {
            it.copy(
                visualizerMode = preset.mode,
                visualizerSensitivity = preset.sensitivity,
                visualizerBassResponse = preset.bassResponse,
                visualizerGlow = preset.glow,
                visualizerFps = preset.fps
            )
        }
        analysisEngine.sensitivity = preset.sensitivity
        analysisEngine.bassResponse = preset.bassResponse
        analysisEngine.kickResponse = preset.kickResponse
        analysisEngine.targetFps = preset.fps
    }

    fun setPlaybackSpeed(speed: Float) {
        val safeSpeed = speed.coerceIn(0.5f, 2.0f)
        val updated = _appSettings.value.copy(playbackSpeed = safeSpeed)
        _appSettings.value = updated
        audioEngine.setPlaybackSpeed(safeSpeed)
        savePersistedSettings(updated)
    }

    fun updateSettings(newSettings: AppSettings) {
        _appSettings.value = newSettings
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val palette = ArtworkPaletteExtractor.extract(_playbackState.value.currentTrack, newSettings, app)
            _activePalette.value = palette
        }
        savePersistedSettings(newSettings)
        applySettingsToEngines(newSettings)
    }

    fun selectNowPlayingStyle(styleId: String) {
        val updated = _appSettings.value.copy(selectedNowPlayingStyle = styleId)
        updateSettings(updated)
    }

    fun applyHearingCalibration(calibratedBands: List<Float>) {
        val updated = _appSettings.value.copy(
            eqPreset = "Personal (Calibrated)",
            eqBands = calibratedBands,
            personalEqBands = calibratedBands,
            equalizerEnabled = true
        )
        updateSettings(updated)
    }

    // Duplicate Management
    fun checkDuplicates() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val dups = repository.detectDuplicates()
            _duplicateGroups.value = dups
            if (dups.isNotEmpty()) {
                showDuplicatesReview.value = true
            }
        }
    }

    fun applyDuplicateGroupWinners(groups: List<DuplicateGroup>) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            repository.applyDuplicateGroupWinners(groups)
            _duplicateGroups.value = emptyList()
            showDuplicatesReview.value = false
        }
    }

    fun setTrackInstrumental(trackId: String, isInstrumental: Boolean) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            repository.setTrackInstrumental(trackId, isInstrumental)
        }
    }

    // متغیرهای ذخیره وضعیت دقیق کاربر قبل از روشن کردن حالت باشگاه (Gym Mode Snapshot)
    private var preGymEqEnabled: Boolean? = null
    private var preGymEqPreset: String? = null
    private var preGymEqBands: List<Float>? = null
    private var preGymBassBoost: Int? = null
    private var preGymCrossfade: Int? = null
    private var preGymQueue: List<Track>? = null

    /**
     * روشن/خاموش کردن هوشمند حالت باشگاه (Gym Mode):
     * ۱. هنگام روشن شدن: تنظیمات فعلی اکولایزر و بیس کاربر را ذخیره می‌کند، سپس آهنگ‌های واقعاً پرانرژی و تند (BPM بالا، رپ، هیپ‌هاپ، فونک، الکترونیک و...) را انتخاب و ردیف می‌کند و پروفایل صوتی باشگاه را فعال می‌نماید.
     * ۲. هنگام خاموش شدن: تمام تغییرات اکولایزر، بیس‌بوست، کراس‌فید و صف پخش را ۱۰۰٪ به حالت قبلی کاربر برمی‌گرداند تا صدای آهنگ‌های عادی خراب نشود.
     */
    fun toggleGymMode() {
        val current = _appSettings.value
        val enablingGym = !current.gymModeEnabled

        if (enablingGym) {
            val prefs = app.getSharedPreferences("aura_gym_backup", Context.MODE_PRIVATE)
            // ۱. ذخیره دقیق تنظیمات صوتی فعلی کاربر قبل از اعمال پروفایل باشگاه
            preGymEqEnabled = current.equalizerEnabled
            preGymEqPreset = current.eqPreset
            preGymEqBands = current.eqBands
            preGymBassBoost = current.bassBoostStrength
            preGymCrossfade = current.crossfadeDurationSeconds
            preGymQueue = _playbackState.value.queue

            prefs.edit()
                .putBoolean("has_backup", true)
                .putBoolean("eq_enabled", current.equalizerEnabled)
                .putString("eq_preset", current.eqPreset)
                .putString("eq_bands", current.eqBands.joinToString(","))
                .putInt("bass_boost", current.bassBoostStrength)
                .putInt("crossfade", current.crossfadeDurationSeconds)
                .apply()

            // ۲. اعمال پروفایل صوتی مخصوص باشگاه (تقویت کوبندگی بیس و شفافیت بدون خراب کردن صدا)
            val gymBands = listOf(7.5f, 6.5f, 4.5f, 1.5f, 0.0f, 1.0f, 2.5f, 3.5f, 4.5f, 4.5f)
            val gymSettings = current.copy(
                gymModeEnabled = true,
                focusModeEnabled = false,
                equalizerEnabled = true,
                eqPreset = "Gym & 808 Punch",
                eqBands = gymBands,
                bassBoostStrength = 600,
                crossfadeDurationSeconds = 2,
                gaplessEnabled = true
            )
            updateSettings(gymSettings)

            // ۳. انتخاب هوشمند و دقیق آهنگ‌های مناسب باشگاه بر اساس BPM، سطح انرژی و سبک واقعی
            viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                val all = allTracks.value
                if (all.isEmpty()) return@launch

                val profilesMap = repository.getAudioProfiles(all.map { it.id }).associateBy { it.trackId }

                val scoredGymTracks = all.mapNotNull { track ->
                    val profile = profilesMap[track.id]
                    val score = calculateGymSuitabilityScore(track, profile)
                    if (score >= 45) track to score else null
                }.sortedByDescending { it.second }.map { it.first }

                val finalGymQueue = if (scoredGymTracks.size >= 3) {
                    scoredGymTracks
                } else {
                    // اگر هنوز پروفایل همه آهنگ‌ها آنالیز نشده بود، بر اساس امتیاز کلی مرتب کن
                    all.sortedByDescending { trk -> calculateGymSuitabilityScore(trk, profilesMap[trk.id]) }
                        .take(25.coerceAtMost(all.size))
                }

                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    if (finalGymQueue.isNotEmpty()) {
                        val currentPlaying = _playbackState.value.currentTrack
                        // اگر آهنگ فعلی خودش جزو آهنگ‌های پرانرژی باشگاه است، همان را ادامه بده و بقیه صف را آپدیت کن؛ وگرنه اولین آهنگ پرانرژی باشگاه را پخش کن
                        if (currentPlaying != null && finalGymQueue.any { it.id == currentPlaying.id } && _playbackState.value.isPlaying) {
                            val reordered = listOf(currentPlaying) + finalGymQueue.filter { it.id != currentPlaying.id }
                            originalQueue = reordered
                            _playbackState.update { it.copy(queue = reordered, queueIndex = 0) }
                        } else {
                            playTrack(finalGymQueue.first(), finalGymQueue)
                        }
                    }
                }
            }
        } else {
            // خاموش کردن حالت باشگاه و بازگرداندن ۱۰۰٪ تنظیمات قبلی اکولایزر، بیس و کراس‌فید
            val prefs = app.getSharedPreferences("aura_gym_backup", Context.MODE_PRIVATE)
            val restoredEqEnabled = preGymEqEnabled ?: prefs.getBoolean("eq_enabled", true)
            val restoredEqPreset = preGymEqPreset ?: prefs.getString("eq_preset", "Flat (Studio)") ?: "Flat (Studio)"
            val restoredBassBoost = preGymBassBoost ?: prefs.getInt("bass_boost", 0)
            val restoredCrossfade = preGymCrossfade ?: prefs.getInt("crossfade", 2)
            val restoredBands = preGymEqBands ?: run {
                val savedStr = prefs.getString("eq_bands", null)
                if (!savedStr.isNullOrBlank()) {
                    savedStr.split(",").mapNotNull { it.toFloatOrNull() }.takeIf { it.size == 10 }
                } else null
            } ?: listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)

            val restoredSettings = current.copy(
                gymModeEnabled = false,
                equalizerEnabled = restoredEqEnabled,
                eqPreset = restoredEqPreset,
                eqBands = restoredBands,
                bassBoostStrength = restoredBassBoost,
                crossfadeDurationSeconds = restoredCrossfade
            )

            // اعمال فوری تنظیمات بازگردانی‌شده به موتور صوتی تا صدای آهنگ به حالت طبیعی برگردد
            updateSettings(restoredSettings)
            audioEngine.applyEqualizerSettings(
                enabled = restoredEqEnabled,
                bands = restoredBands,
                bassBoostStrength = restoredBassBoost
            )

            // بازگرداندن صف پخش قبلی بدون قطع کردن آهنگ در حال پخش
            val previousQ = preGymQueue?.takeIf { it.isNotEmpty() } ?: allTracks.value
            val currentTrack = _playbackState.value.currentTrack
            if (previousQ.isNotEmpty()) {
                val newIdx = if (currentTrack != null) {
                    previousQ.indexOfFirst { it.id == currentTrack.id }.coerceAtLeast(0)
                } else 0
                originalQueue = previousQ
                _playbackState.update {
                    it.copy(queue = previousQ, queueIndex = newIdx)
                }
            }

            prefs.edit().putBoolean("has_backup", false).apply()
            preGymEqEnabled = null
            preGymEqPreset = null
            preGymEqBands = null
            preGymBassBoost = null
            preGymCrossfade = null
            preGymQueue = null
        }
    }

    /**
     * الگوریتم امتیازدهی دقیق برای تشخیص آهنگ‌های مناسب تمرین و باشگاه (Gym Suitability Score)
     */
    private fun calculateGymSuitabilityScore(track: Track, profile: TrackAudioProfile?): Int {
        var score = 0
        val text = "${track.title} ${track.artist} ${track.album} ${track.genre}".lowercase()

        // ۱. حذف فوری آهنگ‌های آرام، لالایی، پیانو، مدیتیشن یا بسیار کوتاه/طولانی
        val slowKeywords = listOf(
            "sleep", "lullaby", "meditation", "relax", "calm", "ambient", "piano",
            "acoustic", "sad", "ballad", "study", "rain", "nature", "خواب", "آرامش", "لایت", "غمگین", "دکلمه"
        )
        if (slowKeywords.any { text.contains(it) } || track.isInstrumental) {
            score -= 60
        }

        // ۲. بررسی پروفایل صوتی تحلیل‌شده (BPM و سطح انرژی واقعی فایل صوتی)
        if (profile != null) {
            val bpm = profile.estimatedTempoBpm ?: 105
            when {
                bpm in 115..165 -> score += 45
                bpm in 100..114 || bpm > 165 -> score += 28
                bpm < 90 -> score -= 35
            }

            when {
                profile.energyLevel >= 0.72f -> score += 45
                profile.energyLevel >= 0.58f -> score += 30
                profile.energyLevel < 0.42f -> score -= 30
            }

            if (profile.tempoBucket == "FAST") score += 25
            else if (profile.tempoBucket == "SLOW") score -= 35
        } else {
            score += 20
        }

        // ۳. بررسی سبک‌ها و هنرمندان پرانرژی (Hip-Hop, Rap, Trap, Drill, Phonk, EDM, Rock)
        val hypeKeywords = listOf(
            "hip-hop", "hip hop", "rap", "trap", "drill", "phonk", "gym", "workout",
            "edm", "club", "remix", "bass", "hard", "rock", "metal", "techno", "house",
            "kanye", "travis", "future", "metro boomin", "kendrick", "j. cole", "juice wrld",
            "nemzzz", "21 savage", "drake", "eminem", "pop smoke", "playboi",
            "رپ", "هیپ‌هاپ", "تتلو", "حصین", "شایع", "پیشرو", "زدبازی", "هیدن", "پوتک", "فدایی", "چرسی", "دیس"
        )
        if (hypeKeywords.any { text.contains(it) }) {
            score += 40
        }

        // ۴. اولویت به آهنگ‌های محبوب کاربر که انرژی بالایی دارند
        if (track.isFavorite) score += 15
        score += (track.playCount * 3).coerceAtMost(24)

        // ۵. مدت زمان استاندارد آهنگ تمرینی (۱.۵ تا ۶ دقیقه)
        if (track.durationMs in 90_000L..360_000L) {
            score += 10
        } else {
            score -= 20
        }

        return score
    }

    private fun applySettingsToEngines(settings: AppSettings) {
        audioEngine.crossfadeSeconds = settings.crossfadeDurationSeconds
        audioEngine.gaplessEnabled = settings.gaplessEnabled
        audioEngine.continuousMixEnabled = settings.continuousMixEnabled
        audioEngine.smartSilenceTrimEnabled = settings.smartSilenceTrimEnabled
        audioEngine.applyEqualizerSettings(
            enabled = settings.equalizerEnabled,
            bands = settings.eqBands,
            bassBoostStrength = settings.bassBoostStrength,
            beatFocus = settings.beatFocusEnabled,
            vocalCrystal = settings.vocalCrystalEnabled,
            virtualizer = settings.virtualizerStrength,
            loudness = settings.loudnessStrength
        )
        if (audioEngine.currentPlaybackSpeed != settings.playbackSpeed) {
            audioEngine.setPlaybackSpeed(settings.playbackSpeed)
        }
        analysisEngine.sensitivity = settings.visualizerSensitivity
        analysisEngine.bassResponse = settings.visualizerBassResponse
        analysisEngine.targetFps = settings.visualizerFps
        analysisEngine.batterySaver = settings.batterySaver
    }

    private fun loadPersistedSettings(): AppSettings {
        val prefs = app.getSharedPreferences("aura_settings", Context.MODE_PRIVATE)
        val langStr = prefs.getString("language", AppLanguage.ENGLISH.name) ?: AppLanguage.ENGLISH.name
        val lang = try { AppLanguage.valueOf(langStr) } catch (e: Exception) { AppLanguage.ENGLISH }
        val themeStr = prefs.getString("theme", AppTheme.PURE_LIQUID_GLASS.name) ?: AppTheme.PURE_LIQUID_GLASS.name
        val theme = try { AppTheme.valueOf(themeStr) } catch (e: Exception) { AppTheme.PURE_LIQUID_GLASS }
        val modeStr = prefs.getString("viz_mode", VisualizerMode.AMBIENT_HALO.name) ?: VisualizerMode.AMBIENT_HALO.name
        val vizMode = try { VisualizerMode.valueOf(modeStr) } catch (e: Exception) { VisualizerMode.AMBIENT_HALO }

        val eqBandsStr = prefs.getString("eq_bands", null)
        val bands = if (!eqBandsStr.isNullOrBlank()) {
            try {
                eqBandsStr.split(",").map { it.toFloat() }
            } catch (_: Exception) {
                listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)
            }
        } else {
            listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)
        }

        return AppSettings(
            theme = theme,
            language = lang,
            visualizerMode = vizMode,
            visualizerSensitivity = prefs.getFloat("viz_sens", 1.0f),
            visualizerGlow = prefs.getFloat("viz_glow", 0.65f),
            visualizerFps = prefs.getInt("viz_fps", 120),
            autoColorFromArtwork = prefs.getBoolean("auto_color", true),
            customAccentColor = prefs.getLong("accent_color", 0xFF00E5FFL),
            lyricsFontSize = prefs.getFloat("lyrics_size", 20.0f),
            lyricsKaraokeWordHighlight = prefs.getBoolean("karaoke_hl", true),
            crossfadeDurationSeconds = prefs.getInt("crossfade_sec", 0),
            gaplessEnabled = prefs.getBoolean("gapless", true),
            hapticFeedbackEnabled = prefs.getBoolean("haptic", true),
            pauseOnHeadphoneDisconnect = prefs.getBoolean("pause_disconnect", true),
            duckVolumeOnInterruption = prefs.getBoolean("duck_volume", true),
            equalizerEnabled = prefs.getBoolean("eq_enabled", true),
            eqPreset = prefs.getString("eq_preset", "Flat (Studio)") ?: "Flat (Studio)",
            eqBands = bands,
            bassBoostStrength = prefs.getInt("bass_boost", 0),
            virtualizerStrength = prefs.getFloat("virtualizer_strength", 0f),
            loudnessStrength = prefs.getFloat("loudness_strength", 0f),
            playbackSpeed = prefs.getFloat("playback_speed", 1.0f),
            continuousMixEnabled = prefs.getBoolean("continuous_mix", false),
            focusModeEnabled = prefs.getBoolean("focus_mode", false),
            selectedNowPlayingStyle = prefs.getString("np_style", "default") ?: "default",
            gymModeEnabled = false,
            beatFocusEnabled = prefs.getBoolean("beat_focus", false),
            vocalCrystalEnabled = prefs.getBoolean("vocal_crystal", false),
            smartSilenceTrimEnabled = prefs.getBoolean("smart_silence_trim", true)
        )
    }

    private fun savePersistedSettings(settings: AppSettings) {
        val prefs = app.getSharedPreferences("aura_settings", Context.MODE_PRIVATE)
        prefs.edit()
            .putString("language", settings.language.name)
            .putString("theme", settings.theme.name)
            .putString("viz_mode", settings.visualizerMode.name)
            .putFloat("viz_sens", settings.visualizerSensitivity)
            .putFloat("viz_glow", settings.visualizerGlow)
            .putInt("viz_fps", settings.visualizerFps)
            .putBoolean("auto_color", settings.autoColorFromArtwork)
            .putLong("accent_color", settings.customAccentColor)
            .putFloat("lyrics_size", settings.lyricsFontSize)
            .putBoolean("karaoke_hl", settings.lyricsKaraokeWordHighlight)
            .putInt("crossfade_sec", settings.crossfadeDurationSeconds)
            .putBoolean("gapless", settings.gaplessEnabled)
            .putBoolean("haptic", settings.hapticFeedbackEnabled)
            .putBoolean("pause_disconnect", settings.pauseOnHeadphoneDisconnect)
            .putBoolean("duck_volume", settings.duckVolumeOnInterruption)
            .putFloat("playback_speed", settings.playbackSpeed)
            .putBoolean("eq_enabled", settings.equalizerEnabled)
            .putString("eq_preset", settings.eqPreset)
            .putInt("bass_boost", settings.bassBoostStrength)
            .putFloat("virtualizer_strength", settings.virtualizerStrength)
            .putFloat("loudness_strength", settings.loudnessStrength)
            .putString("eq_bands", settings.eqBands.joinToString(","))
            .putBoolean("continuous_mix", settings.continuousMixEnabled)
            .putBoolean("focus_mode", settings.focusModeEnabled)
            .putString("np_style", settings.selectedNowPlayingStyle)
            .putBoolean("gym_mode", settings.gymModeEnabled)
            .putBoolean("beat_focus", settings.beatFocusEnabled)
            .putBoolean("vocal_crystal", settings.vocalCrystalEnabled)
            .putBoolean("smart_silence_trim", settings.smartSilenceTrimEnabled)
            .commit()
    }

    // Spotify-Wrapped Listen Stats
    fun refreshWrappedPeriods() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val periods = repository.getAvailableWrappedPeriods()
            _wrappedPeriods.value = periods
            val currentSelected = _selectedWrappedPeriod.value
            val targetPeriod = if (currentSelected != null) {
                periods.firstOrNull { it.timeframe == currentSelected.timeframe } ?: periods.firstOrNull()
            } else {
                periods.firstOrNull()
            }
            if (targetPeriod != null) {
                _selectedWrappedPeriod.value = targetPeriod
                val stats = repository.getWrappedStats(targetPeriod)
                _wrappedStats.value = stats
            }
        }
    }

    fun selectWrappedPeriod(period: WrappedPeriod) {
        _selectedWrappedPeriod.value = period
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val stats = repository.getWrappedStats(period)
            _wrappedStats.value = stats
        }
    }

    private fun refreshCurrentWrappedStats() {
        val period = _selectedWrappedPeriod.value
        if (period != null) {
            viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                val stats = repository.getWrappedStats(period)
                _wrappedStats.value = stats
            }
        } else {
            refreshWrappedPeriods()
        }
    }

    fun clearPlaybackHistory() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            repository.clearPlaybackHistory()
            refreshWrappedPeriods()
            _wrappedStats.value = null
        }
    }

    fun setSleepTimer(minutes: Int) {
        sleepTimerJob?.cancel()
        _appSettings.update { it.copy(sleepTimerMinutes = minutes) }

        if (minutes > 0) {
            sleepTimerJob = viewModelScope.launch {
                kotlinx.coroutines.delay(minutes * 60 * 1000L)
                if (_appSettings.value.sleepTimerFadeOut) {
                    audioEngine.performFadeOut(durationSeconds = 3) {
                        _appSettings.update { it.copy(sleepTimerMinutes = 0) }
                    }
                } else {
                    audioEngine.pause()
                    _appSettings.update { it.copy(sleepTimerMinutes = 0) }
                }
            }
        }
    }

    // Playlists
    fun createPlaylist(name: String, description: String = "") {
        viewModelScope.launch {
            repository.createPlaylist(name, description)
        }
    }

    fun createPlaylistWithTracks(name: String, trackIds: List<String>, description: String = "") {
        viewModelScope.launch {
            repository.createPlaylistWithTracks(name, trackIds, description)
        }
    }

    fun deletePlaylist(id: String) {
        viewModelScope.launch {
            repository.deletePlaylist(id)
        }
    }

    fun removeTrackFromPlaylist(playlistId: String, trackId: String) {
        viewModelScope.launch {
            repository.removeTrackFromPlaylist(playlistId, trackId)
            if (playlistId == com.example.data.repository.LikedTracksStore.MY_LIKED_PLAYLIST_ID) {
                val cleanTarget = trackId.removePrefix("online_")
                if (_playbackState.value.currentTrack?.id == trackId || _playbackState.value.currentTrack?.id?.removePrefix("online_") == cleanTarget) {
                    _playbackState.update {
                        it.copy(currentTrack = it.currentTrack?.copy(isFavorite = false))
                    }
                }
                _playbackState.update { state ->
                    state.copy(
                        queue = state.queue.map { qTrack ->
                            if (qTrack.id == trackId || qTrack.id.removePrefix("online_") == cleanTarget) {
                                qTrack.copy(isFavorite = false)
                            } else qTrack
                        }
                    )
                }
            }
        }
    }

    fun addTrackToPlaylist(playlistId: String, trackId: String) {
        viewModelScope.launch {
            repository.addTrackToPlaylist(playlistId, trackId)
        }
    }

    fun addTracksToPlaylist(playlistId: String, trackIds: List<String>) {
        viewModelScope.launch {
            repository.addTracksToPlaylist(playlistId, trackIds)
        }
    }

    fun renamePlaylist(playlistId: String, newName: String) {
        viewModelScope.launch {
            repository.renamePlaylist(playlistId, newName)
        }
    }

    fun deleteTrack(track: Track) {
        viewModelScope.launch {
            if (_playbackState.value.currentTrack?.id == track.id) {
                val currentQueue = _playbackState.value.queue
                if (currentQueue.size > 1) {
                    nextTrack()
                } else {
                    audioEngine.pause()
                    _playbackState.update { it.copy(currentTrack = null, status = PlayerStatus.IDLE, queue = emptyList()) }
                }
            }
            _playbackState.update { state ->
                state.copy(queue = state.queue.filter { it.id != track.id })
            }
            repository.deleteTrack(track.id)
        }
    }

    // Library Scan
    fun scanDeviceLibrary(onComplete: ((Int) -> Unit)? = null) {
        viewModelScope.launch {
            isScanningMedia.value = true
            try {
                val count = repository.scanDeviceMusic()
                onComplete?.invoke(count)
                checkSmartFeatures()
            } finally {
                isScanningMedia.value = false
            }
        }
    }

    // Metadata and Artwork update
    fun updateTrackMetadata(
        track: Track,
        newTitle: String,
        newArtist: String,
        newAlbum: String,
        newGenre: String,
        newYear: Int,
        newArtworkUri: String? = track.artworkUri
    ) {
        viewModelScope.launch {
            val updated = track.copy(
                title = newTitle,
                artist = newArtist,
                album = newAlbum,
                genre = newGenre,
                year = newYear,
                artworkUri = newArtworkUri
            )
            repository.updateTrackMetadata(updated)
            com.example.data.model.UserTrackMetadataStore.saveOverride(app, track.id, newTitle, newArtist, newAlbum)
            if (_playbackState.value.currentTrack?.id == track.id) {
                _playbackState.update { it.copy(currentTrack = updated) }
                val palette = ArtworkPaletteExtractor.extract(updated, _appSettings.value, app)
                _activePalette.value = palette
            }
        }
    }

    fun updateTrackArtwork(track: Track, newArtworkUri: String?) {
        updateTrackMetadata(
            track = track,
            newTitle = track.title,
            newArtist = track.artist,
            newAlbum = track.album,
            newGenre = track.genre,
            newYear = track.year,
            newArtworkUri = newArtworkUri
        )
    }

    // Instant Resume persistence helpers
    private fun restoreLastPlaybackIfAvailable(tracks: List<Track>) {
        if (_playbackState.value.currentTrack != null || tracks.isEmpty()) return
        val prefs = app.getSharedPreferences("aura_playback_state", Context.MODE_PRIVATE)
        val lastTrackId = prefs.getString("last_track_id", null) ?: return
        // شروع همیشه از ثانیه ۰ تا آهنگ هرگز به صورت ناخواسته از وسط پخش نشود
        val lastPos = 0L
        val queueIdsStr = prefs.getString("last_queue_ids", "") ?: ""

        val track = tracks.firstOrNull { it.id == lastTrackId } ?: tracks.firstOrNull() ?: return
        val trackMap = tracks.associateBy { it.id }
        val restoredQueue = if (queueIdsStr.isNotBlank()) {
            queueIdsStr.split(",").mapNotNull { trackMap[it] }.ifEmpty { tracks }
        } else {
            tracks
        }
        val qIdx = restoredQueue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)

        val palette = ArtworkPaletteExtractor.extract(track, _appSettings.value, app)
        _activePalette.value = palette
        loadLyricsForTrack(track)

        audioEngine.prepareTrack(track, 0L)

        _playbackState.update {
            it.copy(
                currentTrack = track,
                queue = restoredQueue,
                queueIndex = qIdx,
                status = PlayerStatus.PAUSED,
                isPlayWhenReady = false,
                currentPositionMs = 0L,
                durationMs = track.durationMs
            )
        }
        didRestoreSession.value = true
    }

    private fun saveLastPlayback(trackId: String, queueIds: List<String>, positionMs: Long) {
        val prefs = app.getSharedPreferences("aura_playback_state", Context.MODE_PRIVATE)
        prefs.edit()
            .putString("last_track_id", trackId)
            .putLong("last_pos_ms", positionMs)
            .putString("last_queue_ids", queueIds.joinToString(","))
            .apply()
    }

    fun showShareCard(track: Track) {
        showShareCard.value = track
    }

    fun dismissShareCard() {
        showShareCard.value = null
    }

    // Backup & Restore
    suspend fun exportBackupJson(): String = repository.exportBackupJson()
    suspend fun importBackupJson(json: String): Boolean = repository.importBackupJson(json)

    override fun onCleared() {
        super.onCleared()
        repository.stopObservingMediaStore()
    }
}
