package com.example.audio

import android.content.Context
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import com.example.OnlineCacheHolder
import com.example.OnlineMusicRepository
import com.example.data.model.PlayerStatus
import com.example.data.model.RepeatMode
import com.example.data.model.Track
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.pow
import kotlin.math.roundToInt

import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import com.example.network.CloudflareNetworkStack

data class ConnectedAudioDevice(
    val name: String,
    val isAirPods: Boolean,
    val isBluetooth: Boolean,
    val isHeadphones: Boolean
)

enum class AudioOutputCategory {
    SPEAKER,
    AIRPODS,
    BLUETOOTH,
    WIRED_HEADPHONES,
    USB_AUDIO
}

data class AudioOutputDeviceOption(
    val id: Int,
    val name: String,
    val category: AudioOutputCategory,
    val isActive: Boolean
)

/**
 * Premium Liquid Glass Audio Engine:
 * - Single Source of Truth for playback intent via [isPlayWhenReady]
 * - Atomic transition guard via [transitionId] preventing race conditions on rapid Next/Prev
 * - Direct ExoPlayer streaming & CBR seeking for Cloudflare Worker / online tracks
 * - Safe lifecycle management for MediaPlayer, ExoPlayer & audio effects
 * - Accurate progress tracking decoupled from UI recomposition
 */
class AudioEngine(private val context: Context) {
    private val tag = "AudioEngine"

    private var mediaPlayer: MediaPlayer? = null
    private var exoPlayer: ExoPlayer? = null
    @Volatile private var usingExoPlayer: Boolean = false

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var audioFocusRequest: AudioFocusRequest? = null

    private val _status = MutableStateFlow(PlayerStatus.IDLE)
    val status: StateFlow<PlayerStatus> = _status.asStateFlow()

    private val _isPlayWhenReady = MutableStateFlow(false)
    val isPlayWhenReady: StateFlow<Boolean> = _isPlayWhenReady.asStateFlow()

    private val _currentPosition = MutableStateFlow(0L)
    val currentPosition: StateFlow<Long> = _currentPosition.asStateFlow()

    private val _duration = MutableStateFlow(0L)
    val duration: StateFlow<Long> = _duration.asStateFlow()

    private val _audioSessionId = MutableStateFlow(0)
    val audioSessionId: StateFlow<Int> = _audioSessionId.asStateFlow()

    private val _extractedArtworkUri = MutableStateFlow<Pair<String, String>?>(null)
    val extractedArtworkUri: StateFlow<Pair<String, String>?> = _extractedArtworkUri.asStateFlow()

    private val _connectedDevice = MutableStateFlow<ConnectedAudioDevice?>(null)
    val connectedDevice: StateFlow<ConnectedAudioDevice?> = _connectedDevice.asStateFlow()

    private val _availableOutputDevices = MutableStateFlow<List<AudioOutputDeviceOption>>(emptyList())
    val availableOutputDevices: StateFlow<List<AudioOutputDeviceOption>> = _availableOutputDevices.asStateFlow()

    private val _autoMixEnabled = MutableStateFlow(false)
    val autoMixEnabled: StateFlow<Boolean> = _autoMixEnabled.asStateFlow()

    fun setAutoMixEnabled(enabled: Boolean) {
        _autoMixEnabled.value = enabled
        continuousMixEnabled = enabled
        crossfadeSeconds = if (enabled) 4 else 1
    }

    fun refreshAudioOutputDevices() {
        updateConnectedAudioDevices()
    }

    private var isEqEnabled: Boolean = true
    private var currentEqBands: List<Float> = listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)
    private var currentBassBoostStrength: Int = 0
    var beatFocusEnabled: Boolean = false
        private set
    var vocalCrystalEnabled: Boolean = false
        private set
    var smartSilenceTrimEnabled: Boolean = false
    var currentPlaybackSpeed: Float = 1.0f
        private set
    var continuousMixEnabled: Boolean = false

    // A-B Beat Looper State
    private val _loopStartMs = MutableStateFlow<Long?>(null)
    val loopStartMs: StateFlow<Long?> = _loopStartMs.asStateFlow()

    private val _loopEndMs = MutableStateFlow<Long?>(null)
    val loopEndMs: StateFlow<Long?> = _loopEndMs.asStateFlow()

    // Smart Silence-Trimming DJ Mix State
    private var activeWaveformEnvelope: FloatArray? = null
    private var smartTrimTargetMs: Long? = null
    private var smartTrimTriggeredForCurrentTrack: Boolean = false

    fun setAbLoop(startMs: Long?, endMs: Long?) {
        _loopStartMs.value = startMs
        _loopEndMs.value = endMs
    }

    fun clearAbLoop() {
        _loopStartMs.value = null
        _loopEndMs.value = null
    }

    fun setTrackWaveformEnvelope(envelope: FloatArray?) {
        activeWaveformEnvelope = envelope
        recalculateSmartTrimPoint()
    }

    private fun recalculateSmartTrimPoint() {
        val env = activeWaveformEnvelope
        val dur = _duration.value
        val isOnlineStream = currentActiveTrack?.let {
            it.id.startsWith("online_") || it.uri.startsWith("http://") || it.uri.startsWith("https://")
        } ?: false
        if (!smartSilenceTrimEnabled || isOnlineStream || env == null || env.isEmpty() || dur < 35000L) {
            smartTrimTargetMs = null
            return
        }
        // Scan backwards from the end of the waveform (within the last ~15% / max 14 seconds)
        // to find where amplitude drops below 15% (< 0.15f) and stays quiet
        val n = env.size
        var firstQuietIdx = n
        val minScanIdx = (n * 0.84f).toInt().coerceIn(0, n - 1)
        for (i in (n - 1) downTo minScanIdx) {
            if (env[i] < 0.155f) {
                firstQuietIdx = i
            } else {
                break
            }
        }
        if (firstQuietIdx < n) {
            val trimFraction = firstQuietIdx.toFloat() / n.toFloat()
            val candidateMs = (dur * trimFraction).toLong()
            // Clamp so we never trim more than 12 seconds or less than 800ms before the end
            val earliestAllowed = (dur - 12000L).coerceAtLeast(dur / 2)
            val latestAllowed = (dur - 750L).coerceAtLeast(earliestAllowed)
            smartTrimTargetMs = candidateMs.coerceIn(earliestAllowed, latestAllowed)
        } else {
            smartTrimTargetMs = null
        }
    }

    private var deviceCallback: AudioDeviceCallback? = null

    // Seek stabilization & queueing state
    private var isSeekingInProgress = false
    private var pendingSeekPos: Long? = null
    private var lastSeekTimestamp = 0L
    private var seekWatchdogJob: Job? = null

    init {
        initAudioDeviceMonitor()
    }

    private fun initAudioDeviceMonitor() {
        try {
            updateConnectedAudioDevices()
            val callback = object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                    updateConnectedAudioDevices()
                }

                override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                    val hadExternal = _connectedDevice.value != null
                    updateConnectedAudioDevices()
                    val hasExternalNow = _connectedDevice.value != null
                    if (hadExternal && !hasExternalNow && (_status.value == PlayerStatus.PLAYING || _isPlayWhenReady.value)) {
                        Log.d(tag, "External audio device (Headphones/Bluetooth/Speaker) disconnected during playback -> PAUSING IMMEDIATELY")
                        pause()
                    }
                }
            }
            audioManager.registerAudioDeviceCallback(callback, null)
            deviceCallback = callback

            val noisyReceiver = object : android.content.BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: android.content.Intent?) {
                    if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                        Log.d(tag, "ACTION_AUDIO_BECOMING_NOISY received -> PAUSING IMMEDIATELY to prevent internal speaker leak")
                        pause()
                    }
                }
            }
            context.registerReceiver(
                noisyReceiver,
                android.content.IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
            )
        } catch (e: Exception) {
            Log.w(tag, "AudioDeviceCallback registration failed: ${e.message}")
        }
    }

    private fun updateConnectedAudioDevices() {
        try {
            val devices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            var detected: ConnectedAudioDevice? = null
            val options = mutableListOf<AudioOutputDeviceOption>()
            var hasExternalActive = false

            for (device in devices) {
                val type = device.type
                val name = device.productName?.toString()?.trim() ?: ""
                val isAirPods = name.contains("AirPods", ignoreCase = true) || name.contains("AirPod", ignoreCase = true)
                val isBluetooth = type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                        type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                        (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && (type == AudioDeviceInfo.TYPE_BLE_HEADSET || type == AudioDeviceInfo.TYPE_BLE_SPEAKER)) ||
                        name.contains("Bluetooth", ignoreCase = true) ||
                        name.contains("Buds", ignoreCase = true) ||
                        name.contains("Beats", ignoreCase = true) ||
                        name.contains("WH-", ignoreCase = true) ||
                        name.contains("WF-", ignoreCase = true)

                val isUsb = type == AudioDeviceInfo.TYPE_USB_HEADSET || type == AudioDeviceInfo.TYPE_USB_DEVICE
                val isWired = type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                        type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                        isUsb

                if (isAirPods) {
                    val label = if (name.isNotBlank()) name else "AirPods"
                    detected = ConnectedAudioDevice(
                        name = label,
                        isAirPods = true,
                        isBluetooth = true,
                        isHeadphones = true
                    )
                    hasExternalActive = true
                    options.add(AudioOutputDeviceOption(device.id, label, AudioOutputCategory.AIRPODS, isActive = true))
                } else if (isBluetooth) {
                    val label = if (name.isNotBlank()) name else "Bluetooth Audio"
                    val primary = detected == null
                    if (primary) {
                        detected = ConnectedAudioDevice(
                            name = label,
                            isAirPods = false,
                            isBluetooth = true,
                            isHeadphones = true
                        )
                        hasExternalActive = true
                    }
                    options.add(AudioOutputDeviceOption(device.id, label, AudioOutputCategory.BLUETOOTH, isActive = primary))
                } else if (isWired) {
                    val label = if (name.isNotBlank()) name else if (isUsb) "USB Audio" else "Wired Headphones"
                    val primary = detected == null
                    if (primary) {
                        detected = ConnectedAudioDevice(
                            name = label,
                            isAirPods = false,
                            isBluetooth = false,
                            isHeadphones = true
                        )
                        hasExternalActive = true
                    }
                    options.add(
                        AudioOutputDeviceOption(
                            device.id,
                            label,
                            if (isUsb) AudioOutputCategory.USB_AUDIO else AudioOutputCategory.WIRED_HEADPHONES,
                            isActive = primary
                        )
                    )
                }
            }

            // Always include the built-in speaker option
            val speakerName = if (Build.MODEL.isNullOrBlank()) "Phone Speaker" else "${Build.MODEL} Speaker"
            options.add(
                AudioOutputDeviceOption(
                    id = -1,
                    name = speakerName,
                    category = AudioOutputCategory.SPEAKER,
                    isActive = !hasExternalActive
                )
            )

            _connectedDevice.value = detected
            _availableOutputDevices.value = options.distinctBy { "${it.category}_${it.name}" }
        } catch (e: Exception) {
            Log.w(tag, "Failed checking audio devices: ${e.message}")
        }
    }

    private var progressJob: Job? = null
    private var fadeJob: Job? = null
    private val engineScope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private val transitionId = AtomicLong(0L)
    @Volatile private var isPlayerPrepared = false
    private var preloadedPlayer: MediaPlayer? = null
    private var preloadedTrackId: String? = null

    var onTrackCompleted: (() -> Unit)? = null
    var onError: ((String) -> Unit)? = null

    var repeatMode: RepeatMode = RepeatMode.OFF
        private set

    private fun shouldUseExoPlayer(track: Track): Boolean {
        return track.id.startsWith("online_") ||
            track.uri.startsWith("http://") ||
            track.uri.startsWith("https://") ||
            track.uri.contains("aura_track_")
    }

    private val attemptedFallbackUrls = mutableSetOf<String>()

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private fun getOrCreateExoPlayer(): ExoPlayer {
        exoPlayer?.let { return it }
        val okHttpDataSourceFactory = CloudflareNetworkStack.createExoPlayerDataSourceFactory()
        val dataSourceFactory = DefaultDataSource.Factory(context, okHttpDataSourceFactory)
        val extractorsFactory = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
            .setConstantBitrateSeekingAlwaysEnabled(true)
        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory, extractorsFactory)
            .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(4))

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 15_000,
                /* maxBufferMs = */ 45_000,
                /* bufferForPlaybackMs = */ 1_200,
                /* bufferForPlaybackAfterRebufferMs = */ 2_500
            )
            .build()

        val player = ExoPlayer.Builder(context)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(
                androidx.media3.common.AudioAttributes.Builder()
                    .setUsage(androidx.media3.common.C.USAGE_MEDIA)
                    .setContentType(androidx.media3.common.C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                false
            )
            .setHandleAudioBecomingNoisy(true)
            .build()

        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (!usingExoPlayer) return
                when (playbackState) {
                    Player.STATE_BUFFERING -> {
                        stopProgressTracker()
                        if (_isPlayWhenReady.value) {
                            _status.value = PlayerStatus.BUFFERING
                        }
                    }
                    Player.STATE_READY -> {
                        isPlayerPrepared = true
                        val d = player.duration
                        if (d > 1000L && d != androidx.media3.common.C.TIME_UNSET) {
                            _duration.value = d
                        }
                        val sid = player.audioSessionId
                        if (sid > 0 && sid != _audioSessionId.value) {
                            _audioSessionId.value = sid
                            initAudioEffects(sid, startSilentForFade = false)
                        }
                        applyVolume()
                        val realPos = player.currentPosition.coerceAtLeast(0L)
                        val safeMax = _duration.value.coerceAtLeast(realPos)
                        _currentPosition.value = realPos.coerceIn(0L, safeMax)
                        if (_isPlayWhenReady.value) {
                            if (!player.isPlaying) {
                                player.play()
                            }
                            if (player.isPlaying) {
                                _status.value = PlayerStatus.PLAYING
                                startProgressTracker()
                            } else {
                                _status.value = PlayerStatus.BUFFERING
                            }
                        } else {
                            _status.value = PlayerStatus.PAUSED
                            stopProgressTracker()
                        }
                    }
                    Player.STATE_ENDED -> {
                        if (repeatMode == RepeatMode.ONE) {
                            player.seekTo(0L)
                            player.play()
                            _status.value = PlayerStatus.PLAYING
                            _isPlayWhenReady.value = true
                            startProgressTracker()
                        } else {
                            _status.value = PlayerStatus.PAUSED
                            _isPlayWhenReady.value = false
                            stopProgressTracker()
                            onTrackCompleted?.invoke()
                        }
                    }
                    Player.STATE_IDLE -> {
                        stopProgressTracker()
                    }
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!usingExoPlayer) return
                val d = player.duration
                if (d > 1000L && d != androidx.media3.common.C.TIME_UNSET) {
                    _duration.value = d
                }
                if (isPlaying && player.playbackState == Player.STATE_READY) {
                    isPlayerPrepared = true
                    val realPos = player.currentPosition.coerceAtLeast(0L)
                    val safeMax = _duration.value.coerceAtLeast(realPos)
                    _currentPosition.value = realPos.coerceIn(0L, safeMax)
                    _status.value = PlayerStatus.PLAYING
                    startProgressTracker()
                } else {
                    stopProgressTracker()
                    if (player.playbackState == Player.STATE_BUFFERING && _isPlayWhenReady.value) {
                        _status.value = PlayerStatus.BUFFERING
                    } else if (player.playbackState == Player.STATE_READY && !_isPlayWhenReady.value) {
                        _status.value = PlayerStatus.PAUSED
                    }
                }
            }

            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                if (!usingExoPlayer) return
                if (audioSessionId > 0 && audioSessionId != _audioSessionId.value) {
                    _audioSessionId.value = audioSessionId
                    initAudioEffects(audioSessionId, startSilentForFade = false)
                }
            }

            override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
                if (!usingExoPlayer) return
                val active = currentActiveTrack ?: return
                val artworkBytes = mediaMetadata.artworkData
                if (artworkBytes != null && artworkBytes.isNotEmpty()) {
                    engineScope.launch(Dispatchers.IO) {
                        try {
                            val bmp = BitmapFactory.decodeByteArray(artworkBytes, 0, artworkBytes.size)
                            if (bmp != null) {
                                OnlineMusicRepository.cacheCoverBitmap(active.id, bmp)
                                val cleanId = active.id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
                                val coverFile = File(context.cacheDir, "aura_cover_$cleanId.jpg")
                                FileOutputStream(coverFile).use { out ->
                                    bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, out)
                                }
                                if (coverFile.exists() && coverFile.length() > 100L) {
                                    _extractedArtworkUri.value = active.id to coverFile.absolutePath
                                }
                            }
                        } catch (e: Exception) {
                            Log.w(tag, "Failed decoding embedded ExoPlayer artwork: ${e.message}")
                        }
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (!usingExoPlayer) return
                val active = currentActiveTrack
                Log.e(tag, "ExoPlayer error for ${active?.title}: ${error.message}", error)
                if (active != null) {
                    attemptedFallbackUrls.add(active.uri)
                    val fallbackCandidates = buildList {
                        OnlineMusicRepository.getFallbackStreamUrl(active)?.let { add(it) }
                        val rawId = active.id.removePrefix("online_")
                        val encodedId = try { java.net.URLEncoder.encode(rawId, "UTF-8") } catch (_: Exception) { rawId }
                        val base = OnlineMusicRepository.WORKER_URL.trimEnd('/')
                        add("$base/stream?id=$encodedId")
                        add("$base/stream?id=$encodedId&dl=1")
                        add("$base/download?id=$encodedId")
                    }.distinct().filter { it.isNotBlank() && !attemptedFallbackUrls.contains(it) }

                    val nextCandidate = fallbackCandidates.firstOrNull()
                    if (nextCandidate != null) {
                        Log.d(tag, "Switching ExoPlayer to resilient fallback stream URL: $nextCandidate")
                        attemptedFallbackUrls.add(nextCandidate)
                        playTrackInternalKeepRetry(
                            active.copy(uri = nextCandidate),
                            _currentPosition.value,
                            autoPlay = _isPlayWhenReady.value
                        )
                        return
                    }

                    // Final resilient rescue: buffer to hidden cache via OkHttp streamingClient and auto-play locally
                    if (active.uri.startsWith("http://") || active.uri.startsWith("https://")) {
                        _status.value = PlayerStatus.BUFFERING
                        OnlineCacheHolder.warmStreamBufferInBackground(context, active) { bufferedFile ->
                            if (bufferedFile != null && currentActiveTrack?.id == active.id) {
                                Log.d(tag, "Rescued stream via OkHttp local buffer: ${bufferedFile.absolutePath}")
                                playTrackInternalKeepRetry(
                                    active.copy(uri = bufferedFile.absolutePath),
                                    0L,
                                    autoPlay = _isPlayWhenReady.value
                                )
                            } else if (currentActiveTrack?.id == active.id) {
                                _status.value = PlayerStatus.ERROR
                                _isPlayWhenReady.value = false
                                stopProgressTracker()
                                onError?.invoke("خطا در پخش آنلاین: ${error.localizedMessage ?: "اتصال برقرار نشد"}")
                            }
                        }
                        return
                    }
                }
                _status.value = PlayerStatus.ERROR
                _isPlayWhenReady.value = false
                stopProgressTracker()
                onError?.invoke("خطا در پخش آنلاین: ${error.localizedMessage ?: "اتصال برقرار نشد"}")
            }
        })

        exoPlayer = player
        return player
    }

    fun setRepeatMode(mode: RepeatMode) {
        repeatMode = mode
        try {
            mediaPlayer?.isLooping = (mode == RepeatMode.ONE)
        } catch (_: Exception) {}
        try {
            exoPlayer?.repeatMode = if (mode == RepeatMode.ONE) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        } catch (_: Exception) {}
    }

    fun setPlaybackSpeed(speed: Float) {
        val safeSpeed = speed.coerceIn(0.5f, 2.0f)
        currentPlaybackSpeed = safeSpeed
        try {
            exoPlayer?.setPlaybackSpeed(safeSpeed)
        } catch (_: Exception) {}
        try {
            mediaPlayer?.let { mp ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && isPlayerPrepared) {
                    val params = mp.playbackParams
                    params.speed = safeSpeed
                    mp.playbackParams = params
                }
            }
        } catch (e: Exception) {
            Log.w(tag, "Failed setting playback speed: ${e.message}")
        }
    }

    var crossfadeSeconds: Int = 1
    var gaplessEnabled: Boolean = true
    var pauseOnInterruption: Boolean = true
    var duckVolumeOnInterruption: Boolean = true

    private var masterVolume = 1.0f
    private var isDucked = false

    private val audioFocusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                Log.d(tag, "Audio focus lost permanently")
                pause()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                Log.d(tag, "Audio focus lost transiently")
                if (pauseOnInterruption) pause()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                Log.d(tag, "Audio focus ducking")
                if (duckVolumeOnInterruption) {
                    isDucked = true
                    applyVolume()
                } else if (pauseOnInterruption) {
                    pause()
                }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                Log.d(tag, "Audio focus gained")
                if (isDucked) {
                    isDucked = false
                    applyVolume()
                }
            }
        }
    }

    private fun requestAudioFocus(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val playbackAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()

            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(playbackAttributes)
                .setAcceptsDelayedFocusGain(true)
                .setOnAudioFocusChangeListener(audioFocusChangeListener)
                .build()
            audioFocusRequest = request
            audioManager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(
                audioFocusChangeListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN
            ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }
    }

    private fun abandonAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        } else {
            @Suppress("DEPRECATION")
            audioManager.abandonAudioFocus(audioFocusChangeListener)
        }
    }

    var currentActiveTrack: Track? = null
        private set

    val isPlayerReady: Boolean
        get() = if (usingExoPlayer) (exoPlayer != null && isPlayerPrepared) else (mediaPlayer != null && isPlayerPrepared)

    val currentTrackId: String?
        get() = currentActiveTrack?.id

    fun prepareTrack(track: Track, startPositionMs: Long = 0L) {
        playTrack(track, startPositionMs, autoPlay = false)
    }

    fun playTrack(track: Track, startPositionMs: Long = 0L, autoPlay: Boolean = true) {
        attemptedFallbackUrls.clear()
        playTrackInternalKeepRetry(track, startPositionMs, autoPlay)
    }

    private fun playTrackInternalKeepRetry(track: Track, startPositionMs: Long = 0L, autoPlay: Boolean = true) {
        val currentTransitionId = transitionId.incrementAndGet()
        stopProgressTracker()
        currentActiveTrack = track
        _isPlayWhenReady.value = autoPlay
        isPlayerPrepared = false
        fadeJob?.cancel()
        fadeJob = null

        if (autoPlay) {
            requestAudioFocus()
        }
        releaseEffects()

        // Safely release previous MediaPlayer
        val oldPlayer = mediaPlayer
        mediaPlayer = null
        if (oldPlayer != null) {
            try {
                if (oldPlayer.isPlaying) oldPlayer.stop()
                oldPlayer.reset()
                oldPlayer.release()
            } catch (e: Exception) {
                Log.w(tag, "Error releasing previous player", e)
            }
        }

        _status.value = if (autoPlay) PlayerStatus.BUFFERING else PlayerStatus.PAUSED
        _currentPosition.value = startPositionMs.coerceAtLeast(0L)
        _duration.value = track.durationMs.coerceAtLeast(1L)
        _loopStartMs.value = null
        _loopEndMs.value = null
        activeWaveformEnvelope = null
        smartTrimTargetMs = null
        smartTrimTriggeredForCurrentTrack = false
        isSeekingInProgress = false
        pendingSeekPos = null
        seekWatchdogJob?.cancel()
        seekWatchdogJob = null

        if (shouldUseExoPlayer(track)) {
            usingExoPlayer = true
            try {
                val exo = getOrCreateExoPlayer()
                exo.stop()
                exo.clearMediaItems()

                val cachedOnlineFile = OnlineCacheHolder.getCachedFileIfPresent(context, track.id)
                    ?: OnlineCacheHolder.getStreamBufferFileIfPresent(context, track.id)
                val targetUri: Uri = when {
                    cachedOnlineFile != null && cachedOnlineFile.exists() && cachedOnlineFile.length() > 16_384L -> {
                        Uri.fromFile(cachedOnlineFile)
                    }
                    track.uri.startsWith("/") -> {
                        val f = File(track.uri)
                        if (f.exists() && f.length() > 16_384L) {
                            Uri.fromFile(f)
                        } else {
                            val resolved = OnlineMusicRepository.resolveWorkerUrl(track.uri)
                            val fallback = OnlineMusicRepository.getFallbackStreamUrl(track)
                            Uri.parse(
                                when {
                                    resolved.startsWith("http") -> resolved
                                    !fallback.isNullOrBlank() -> fallback
                                    else -> track.uri
                                }
                            )
                        }
                    }
                    else -> {
                        val resolved = OnlineMusicRepository.resolveWorkerUrl(track.uri)
                        Uri.parse(resolved.ifBlank { track.uri })
                    }
                }

                exo.repeatMode = if (repeatMode == RepeatMode.ONE) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                exo.setPlaybackSpeed(currentPlaybackSpeed)
                exo.volume = getEffectiveTargetVolume()
                exo.setMediaItem(MediaItem.fromUri(targetUri))
                exo.seekTo(startPositionMs.coerceAtLeast(0L))
                exo.playWhenReady = autoPlay
                exo.prepare()
                if (autoPlay) {
                    exo.play()
                }

                // Proactively fetch and cache cover bitmap in background so NowPlayingScreen & MiniPlayer display it immediately
                engineScope.launch(Dispatchers.IO) {
                    try {
                        val coverToLoad = track.artworkUri?.takeIf { it.isNotBlank() }
                            ?: OnlineMusicRepository.getCoverUrlForTrack(track.id, track.artist)
                        val bmp = if (!coverToLoad.isNullOrBlank()) {
                            OnlineMusicRepository.loadCoverBitmapBlocking(coverToLoad)
                        } else null

                        if (bmp != null) {
                            OnlineMusicRepository.cacheCoverBitmap(track.id, bmp)
                            if (track.artworkUri.isNullOrBlank()) {
                                val cleanId = track.id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
                                val coverFile = File(context.cacheDir, "aura_cover_$cleanId.jpg")
                                FileOutputStream(coverFile).use { out ->
                                    bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, out)
                                }
                                if (coverFile.exists() && coverFile.length() > 100L) {
                                    _extractedArtworkUri.value = track.id to coverFile.absolutePath
                                }
                            }
                        }
                    } catch (_: Exception) {}
                }
                return
            } catch (e: Exception) {
                Log.e(tag, "ExoPlayer init failed for ${track.title}, falling back to MediaPlayer: ${e.message}", e)
                usingExoPlayer = false
            }
        } else {
            usingExoPlayer = false
            try {
                exoPlayer?.stop()
                exoPlayer?.clearMediaItems()
            } catch (_: Exception) {}
        }

        // Check if track was preloaded
        val preloaded = preloadedPlayer
        if (preloaded != null && preloadedTrackId == track.id) {
            preloadedPlayer = null
            preloadedTrackId = null
            try {
                preloaded.setVolume(0f, 0f)
                mediaPlayer = preloaded
                isPlayerPrepared = true
                val rawDur = try { preloaded.duration.toLong() } catch (_: Exception) { -1L }
                val trackDuration = if (rawDur > 1000L) rawDur else track.durationMs.coerceAtLeast(1L)
                _duration.value = trackDuration
                _audioSessionId.value = preloaded.audioSessionId
                initAudioEffects(preloaded.audioSessionId, startSilentForFade = _isPlayWhenReady.value)

                if (currentPlaybackSpeed != 1.0f) {
                    try {
                        val params = preloaded.playbackParams
                        params.speed = currentPlaybackSpeed
                        preloaded.playbackParams = params
                    } catch (e: Exception) {
                        Log.w(tag, "Failed applying playback speed to preloaded player: ${e.message}")
                    }
                }

                preloaded.isLooping = (repeatMode == RepeatMode.ONE)

                preloaded.setOnCompletionListener {
                    if (transitionId.get() != currentTransitionId) return@setOnCompletionListener
                    if (repeatMode == RepeatMode.ONE) {
                        try {
                            preloaded.seekTo(0)
                            preloaded.start()
                            _status.value = PlayerStatus.PLAYING
                            _isPlayWhenReady.value = true
                            startProgressTracker()
                        } catch (_: Exception) {}
                        return@setOnCompletionListener
                    }
                    _status.value = PlayerStatus.PAUSED
                    _isPlayWhenReady.value = false
                    stopProgressTracker()
                    onTrackCompleted?.invoke()
                }

                preloaded.setOnSeekCompleteListener {
                    seekWatchdogJob?.cancel()
                    val nextSeek = pendingSeekPos
                    pendingSeekPos = null
                    if (nextSeek != null) {
                        dispatchSeek(nextSeek)
                    } else {
                        isSeekingInProgress = false
                        lastSeekTimestamp = System.currentTimeMillis()
                        if (_isPlayWhenReady.value && preloaded.isPlaying) {
                            startProgressTracker()
                        }
                    }
                }

                preloaded.setOnErrorListener { _, what, extra ->
                    if (transitionId.get() != currentTransitionId) return@setOnErrorListener true
                    Log.e(tag, "Preloaded Player Error: what=$what, extra=$extra")
                    _status.value = PlayerStatus.ERROR
                    _isPlayWhenReady.value = false
                    stopProgressTracker()
                    onError?.invoke("Playback error ($what, $extra)")
                    true
                }

                if (startPositionMs > 0 && startPositionMs < trackDuration) {
                    preloaded.seekTo(startPositionMs.toInt())
                } else {
                    try { preloaded.seekTo(0) } catch (_: Exception) {}
                }

                if (_isPlayWhenReady.value) {
                    performSoftFadeIn(preloaded, currentTransitionId)
                } else {
                    _status.value = PlayerStatus.PAUSED
                    stopProgressTracker()
                }
                return
            } catch (e: Exception) {
                Log.w(tag, "Failed using preloaded player, creating fresh instance", e)
                try { preloaded.release() } catch (_: Exception) {}
                mediaPlayer = null
                isPlayerPrepared = false
            }
        }

        val mp = MediaPlayer()
        try {
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            try {
                mp.setWakeMode(context, android.os.PowerManager.PARTIAL_WAKE_LOCK)
            } catch (_: Exception) {}
            // صفر کردن کامل صدای اولیه قبل از آماده‌سازی برای جلوگیری ۱۰۰٪ از پرش صدای اولیه
            mp.setVolume(0f, 0f)

            setDataSourceForTrack(mp, track)

            mp.setOnPreparedListener { preparedMp ->
                // Stale callback check: If transition has advanced, discard this player
                if (transitionId.get() != currentTransitionId) {
                    Log.d(tag, "Discarding stale prepared player for track ${track.title}")
                    try {
                        preparedMp.stop()
                        preparedMp.reset()
                        preparedMp.release()
                    } catch (_: Exception) {}
                    return@setOnPreparedListener
                }

                try {
                    preparedMp.setVolume(0f, 0f)
                } catch (_: Exception) {}

                isPlayerPrepared = true
                val rawDur = try { preparedMp.duration.toLong() } catch (_: Exception) { -1L }
                val trackDuration = if (rawDur > 1000L) rawDur else track.durationMs.coerceAtLeast(1L)
                _duration.value = trackDuration
                _audioSessionId.value = preparedMp.audioSessionId
                initAudioEffects(preparedMp.audioSessionId, startSilentForFade = _isPlayWhenReady.value)

                if (currentPlaybackSpeed != 1.0f) {
                    try {
                        val params = preparedMp.playbackParams
                        params.speed = currentPlaybackSpeed
                        preparedMp.playbackParams = params
                    } catch (e: Exception) {
                        Log.w(tag, "Failed applying playback speed to player: ${e.message}")
                    }
                }

                if (startPositionMs > 0 && startPositionMs < trackDuration) {
                    preparedMp.seekTo(startPositionMs.toInt())
                } else {
                    try { preparedMp.seekTo(0) } catch (_: Exception) {}
                }

                preparedMp.isLooping = (repeatMode == RepeatMode.ONE)

                if (_isPlayWhenReady.value) {
                    performSoftFadeIn(preparedMp, currentTransitionId)
                } else {
                    _status.value = PlayerStatus.PAUSED
                    stopProgressTracker()
                }
            }

            mp.setOnCompletionListener {
                if (transitionId.get() != currentTransitionId) return@setOnCompletionListener
                if (repeatMode == RepeatMode.ONE) {
                    try {
                        mp.seekTo(0)
                        mp.start()
                        _status.value = PlayerStatus.PLAYING
                        _isPlayWhenReady.value = true
                        startProgressTracker()
                    } catch (_: Exception) {}
                    return@setOnCompletionListener
                }
                _status.value = PlayerStatus.PAUSED
                _isPlayWhenReady.value = false
                stopProgressTracker()
                onTrackCompleted?.invoke()
            }

            mp.setOnSeekCompleteListener {
                seekWatchdogJob?.cancel()
                val nextSeek = pendingSeekPos
                pendingSeekPos = null
                if (nextSeek != null) {
                    dispatchSeek(nextSeek)
                } else {
                    isSeekingInProgress = false
                    lastSeekTimestamp = System.currentTimeMillis()
                    if (_isPlayWhenReady.value && mp.isPlaying) {
                        startProgressTracker()
                    }
                }
            }

            mp.setOnErrorListener { _, what, extra ->
                if (transitionId.get() != currentTransitionId) return@setOnErrorListener true
                Log.e(tag, "MediaPlayer Error: what=$what, extra=$extra for track ${track.title}")
                val fallbackUrl = com.example.OnlineMusicRepository.getFallbackStreamUrl(track)
                if (fallbackUrl != null && fallbackUrl != track.uri) {
                    Log.d(tag, "Switching to fallback stream URL for ${track.title}")
                    playTrack(track.copy(uri = fallbackUrl), startPositionMs, autoPlay = _isPlayWhenReady.value)
                    return@setOnErrorListener true
                }
                _status.value = PlayerStatus.ERROR
                _isPlayWhenReady.value = false
                stopProgressTracker()
                onError?.invoke("Playback error ($what, $extra)")
                true
            }

            mediaPlayer = mp
            mp.prepareAsync()

        } catch (e: Exception) {
            Log.e(tag, "Failed to initialize MediaPlayer for ${track.title}: ${e.message}", e)
            try {
                mp.release()
            } catch (_: Exception) {}
            mediaPlayer = null
            isPlayerPrepared = false
            val fallbackUrl = com.example.OnlineMusicRepository.getFallbackStreamUrl(track)
            if (fallbackUrl != null && fallbackUrl != track.uri) {
                playTrack(track.copy(uri = fallbackUrl), startPositionMs, autoPlay = autoPlay)
                return
            }
            _status.value = PlayerStatus.ERROR
            _isPlayWhenReady.value = false
            onError?.invoke("Cannot open audio: ${e.localizedMessage ?: "File missing"}")
        }
    }

    private fun setDataSourceForTrack(mp: MediaPlayer, track: Track) {
        val cachedOnlineFile = com.example.OnlineCacheHolder.getCachedFileIfPresent(context, track.id)
        if (cachedOnlineFile != null) {
            mp.setDataSource(cachedOnlineFile.absolutePath)
            return
        }

        val streamBufferFile = com.example.OnlineCacheHolder.getStreamBufferFileIfPresent(context, track.id)
        if (streamBufferFile != null) {
            mp.setDataSource(streamBufferFile.absolutePath)
            return
        }

        if (track.uri.startsWith("http://") || track.uri.startsWith("https://")) {
            val headers = mapOf(
                "User-Agent" to "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36",
                "Accept" to "*/*",
                "Accept-Encoding" to "identity",
                "Connection" to "keep-alive"
            )
            mp.setDataSource(context, Uri.parse(track.uri), headers)
        } else if (track.isDemo || track.uri.contains("aura/demo") || track.uri.startsWith("/")) {
            val file = if (track.uri.startsWith("file://")) {
                File(Uri.parse(track.uri).path ?: "")
            } else if (track.uri.startsWith("/")) {
                File(track.uri)
            } else {
                DemoAudioGenerator.getOrCreateDemoAudio(context, track.id, track.durationMs)
            }
            val targetFile = if (file.exists() && file.length() > 0) file else DemoAudioGenerator.getOrCreateDemoAudio(context, track.id, track.durationMs)
            mp.setDataSource(targetFile.absolutePath)
        } else if (track.uri.startsWith("content://media/")) {
            val uri = Uri.parse(track.uri)
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                mp.setDataSource(pfd.fileDescriptor)
            } ?: run {
                mp.setDataSource(context, uri)
            }
        } else if (track.uri.startsWith("asset://")) {
            val assetName = track.uri.removePrefix("asset://")
            val afd = context.assets.openFd(assetName)
            mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            afd.close()
        } else {
            val fallbackWav = DemoAudioGenerator.getOrCreateDemoAudio(context, track.id, track.durationMs)
            mp.setDataSource(fallbackWav.absolutePath)
        }
    }

    fun preloadTrack(track: Track) {
        if (shouldUseExoPlayer(track)) return
        if (preloadedTrackId == track.id && preloadedPlayer != null) return
        try {
            preloadedPlayer?.release()
        } catch (_: Exception) {}
        preloadedPlayer = null
        preloadedTrackId = null

        val mp = MediaPlayer()
        try {
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            mp.setVolume(0f, 0f)
            setDataSourceForTrack(mp, track)

            mp.setOnPreparedListener {
                try { it.setVolume(0f, 0f) } catch (_: Exception) {}
                preloadedPlayer = mp
                preloadedTrackId = track.id
                Log.d(tag, "Successfully preloaded track: ${track.title}")
            }
            mp.setOnErrorListener { _, _, _ ->
                try { mp.release() } catch (_: Exception) {}
                preloadedPlayer = null
                preloadedTrackId = null
                true
            }
            mp.prepareAsync()
        } catch (e: Exception) {
            Log.w(tag, "Failed preloading track ${track.title}: ${e.message}")
            try { mp.release() } catch (_: Exception) {}
        }
    }

    /**
     * Soft, silky audio fade-in that completely eliminates the 0.01s initial loud pop/spike
     * by flushing the first hardware AudioFlinger buffer at 0.0f volume before ramping up.
     */
    private fun performSoftFadeIn(mp: MediaPlayer, currentTransitionId: Long) {
        fadeJob?.cancel()
        val targetVolume = getEffectiveTargetVolume()

        try {
            // ۱. قفل کردن صدا روی صفر مطلق قبل از استارت سخت‌افزاری تا هیچ پیک ۱ ثانیه‌ای در ولوم پایین رخ ندهد
            mp.setVolume(0f, 0f)
            mp.start()
            mp.setVolume(0f, 0f)
            _status.value = PlayerStatus.PLAYING
            startProgressTracker()
        } catch (e: Exception) {
            Log.e(tag, "Error starting player in performSoftFadeIn", e)
            return
        }

        fadeJob = engineScope.launch {
            // ۲. صبر ۶۰ میلی‌ثانیه‌ای در سکوت کامل تا بافر اولیه AudioFlinger تخلیه شود
            delay(60L)
            val steps = 22
            val totalDurationMs = 440L
            val stepDelay = totalDurationMs / steps

            for (i in 1..steps) {
                if (transitionId.get() != currentTransitionId || !_isPlayWhenReady.value) break
                val t = i.toFloat() / steps
                // منحنی نرم مکعبی برای فید-این ابریشمی از صفر مطلق متناسب با ولوم فعلی گوشی
                val smoothCurve = t * t * t
                val liveTarget = getEffectiveTargetVolume().coerceAtMost(targetVolume.coerceAtLeast(0.02f))
                val currentVol = (smoothCurve * liveTarget).coerceIn(0f, 1f)
                try {
                    mp.setVolume(currentVol, currentVol)
                } catch (_: Exception) {}
                delay(stepDelay)
            }
            if (transitionId.get() == currentTransitionId && _isPlayWhenReady.value) {
                applyVolume()
            }
        }
    }

    fun play() {
        _isPlayWhenReady.value = true
        requestAudioFocus()
        if (usingExoPlayer) {
            val exo = exoPlayer
            if (exo != null) {
                try {
                    applyVolume()
                    exo.playWhenReady = true
                    if (exo.playbackState == Player.STATE_IDLE) {
                        exo.prepare()
                    }
                    exo.play()
                    _status.value = if (exo.playbackState == Player.STATE_BUFFERING) PlayerStatus.BUFFERING else PlayerStatus.PLAYING
                    startProgressTracker()
                } catch (e: Exception) {
                    Log.e(tag, "Error in ExoPlayer play()", e)
                }
                return
            }
        }
        val mp = mediaPlayer
        if (mp != null && isPlayerPrepared) {
            try {
                if (!mp.isPlaying) {
                    applyVolume()
                    mp.start()
                }
                _status.value = PlayerStatus.PLAYING
                startProgressTracker()
            } catch (e: Exception) {
                Log.e(tag, "Error in play()", e)
            }
        } else if (currentActiveTrack != null) {
            playTrack(currentActiveTrack!!, _currentPosition.value, autoPlay = true)
        } else {
            // Player is still buffering/preparing, it will start automatically in onPrepared
            _status.value = PlayerStatus.BUFFERING
        }
    }

    fun pause() {
        _isPlayWhenReady.value = false
        fadeJob?.cancel()
        fadeJob = null
        if (usingExoPlayer) {
            try {
                exoPlayer?.playWhenReady = false
                exoPlayer?.pause()
            } catch (e: Exception) {
                Log.e(tag, "Error in ExoPlayer pause()", e)
            }
            _status.value = PlayerStatus.PAUSED
            stopProgressTracker()
            return
        }
        val mp = mediaPlayer
        if (mp != null && isPlayerPrepared) {
            try {
                if (mp.isPlaying) {
                    mp.pause()
                }
            } catch (e: Exception) {
                Log.e(tag, "Error in pause()", e)
            }
        }
        _status.value = PlayerStatus.PAUSED
        stopProgressTracker()
    }

    fun togglePlayPause() {
        if (_isPlayWhenReady.value) {
            pause()
        } else {
            play()
        }
    }

    fun seekTo(positionMs: Long) {
        if (usingExoPlayer) {
            val exo = exoPlayer
            val exoDur = exo?.duration?.takeIf { it > 1000L && it != androidx.media3.common.C.TIME_UNSET } ?: _duration.value
            val maxDur = exoDur.coerceAtLeast(1L)
            val safeClampMax = if (maxDur > 1500L) maxDur - 500L else maxDur
            val safePos = positionMs.coerceIn(0L, safeClampMax)
            _currentPosition.value = safePos
            isSeekingInProgress = true
            lastSeekTimestamp = System.currentTimeMillis()
            seekWatchdogJob?.cancel()
            try {
                exo?.seekTo(safePos)
            } catch (e: Exception) {
                Log.e(tag, "ExoPlayer seek error: ${e.message}")
            }
            seekWatchdogJob = engineScope.launch {
                delay(350L)
                isSeekingInProgress = false
            }
            if (_isPlayWhenReady.value) {
                startProgressTracker()
            }
            return
        }

        val maxDur = _duration.value.coerceAtLeast(1L)
        // جلوگیری از ارسال نقطه ۱۰۰٪ انتهایی در حین کشیدن نوار که باعث پریدن به آهنگ بعدی می‌شود
        val safeClampMax = if (maxDur > 1500L) maxDur - 800L else maxDur
        val safePos = positionMs.coerceIn(0L, safeClampMax)
        _currentPosition.value = safePos
        val mp = mediaPlayer
        if (mp != null && isPlayerPrepared) {
            dispatchSeek(safePos)
        }
    }

    private fun dispatchSeek(safePos: Long) {
        val mp = mediaPlayer ?: return
        if (!isPlayerPrepared) return
        isSeekingInProgress = true
        lastSeekTimestamp = System.currentTimeMillis()
        seekWatchdogJob?.cancel()

        try {
            val mpDur = try { mp.duration.toLong() } catch (_: Exception) { -1L }
            val maxAllowed = if (mpDur > 1200L) mpDur - 600L else mpDur.coerceAtLeast(1L)
            val clampedPos = if (mpDur > 0) safePos.coerceIn(0L, maxAllowed) else safePos
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                mp.seekTo(clampedPos, android.media.MediaPlayer.SEEK_CLOSEST)
            } else {
                mp.seekTo(clampedPos.toInt())
            }
            seekWatchdogJob = engineScope.launch {
                delay(450L)
                isSeekingInProgress = false
            }
            if (_isPlayWhenReady.value && mp.isPlaying) {
                startProgressTracker()
            }
        } catch (e: Exception) {
            isSeekingInProgress = false
            Log.e(tag, "Error seeking to $safePos", e)
        }
    }

    fun setVolume(vol: Float) {
        masterVolume = vol.coerceIn(0f, 1f)
        applyVolume()
    }

    private fun hasActiveDspCustomization(): Boolean {
        if (!isEqEnabled) return false
        return currentBassBoostStrength > 0 ||
            beatFocusEnabled ||
            vocalCrystalEnabled ||
            currentEqBands.any { kotlin.math.abs(it) > 0.15f }
    }

    private fun getHeadroomScale(): Float {
        if (!isEqEnabled) return 1.0f
        val avgBoost = currentEqBands.filter { it > 0f }.average().toFloat().let { if (it.isNaN()) 0f else it }
        return if (avgBoost > 10.0f) 0.92f else 1.0f
    }

    private fun getEffectiveTargetVolume(): Float {
        val base = if (isDucked) masterVolume * 0.3f else masterVolume
        return (base * getHeadroomScale()).coerceIn(0f, 1f)
    }

    private fun applyVolume() {
        val actual = getEffectiveTargetVolume()
        try {
            mediaPlayer?.setVolume(actual, actual)
        } catch (_: Exception) {}
        try {
            exoPlayer?.volume = actual
        } catch (_: Exception) {}
    }

    fun performFadeOut(durationSeconds: Int = 2, onComplete: () -> Unit) {
        fadeJob?.cancel()
        if (usingExoPlayer) {
            val currentExo = exoPlayer ?: run {
                onComplete()
                return
            }
            fadeJob = engineScope.launch {
                val steps = 24
                val delayMs = (durationSeconds * 1000L) / steps
                val startVol = getEffectiveTargetVolume()
                for (i in steps downTo 0) {
                    val t = i.toFloat() / steps
                    val equalPowerFactor = kotlin.math.sin((Math.PI / 2.0) * t).toFloat()
                    val vol = (equalPowerFactor * startVol).coerceIn(0f, 1f)
                    try {
                        currentExo.volume = vol
                    } catch (_: Exception) {}
                    delay(delayMs)
                }
                pause()
                applyVolume()
                onComplete()
            }
            return
        }
        val currentMp = mediaPlayer ?: run {
            onComplete()
            return
        }
        fadeJob = engineScope.launch {
            val steps = 24
            val delayMs = (durationSeconds * 1000L) / steps
            val startVol = getEffectiveTargetVolume()
            for (i in steps downTo 0) {
                val t = i.toFloat() / steps
                // Equal-power fade out curve: sin(pi/2 * t)
                val equalPowerFactor = kotlin.math.sin((Math.PI / 2.0) * t).toFloat()
                val vol = (equalPowerFactor * startVol).coerceIn(0f, 1f)
                try {
                    currentMp.setVolume(vol, vol)
                } catch (_: Exception) {}
                delay(delayMs)
            }
            pause()
            applyVolume()
            onComplete()
        }
    }

    private fun initAudioEffects(sessionId: Int, startSilentForFade: Boolean = false) {
        if (sessionId <= 0) return

        try {
            val dsp = AuraDspController.getInstance(sessionId)
            dsp.attachToSession(sessionId)
        } catch (e: Exception) {
            Log.w(tag, "AuraDspController init error: ${e.message}")
        }

        applyCurrentEffects(suppressLoudnessBoost = startSilentForFade)
    }

    fun applyEqualizerSettings(
        enabled: Boolean,
        bands: List<Float>,
        bassBoostStrength: Int,
        beatFocus: Boolean = beatFocusEnabled,
        vocalCrystal: Boolean = vocalCrystalEnabled,
        virtualizer: Float = AuraDspController.getInstance().state.value.virtualizerStrength,
        loudness: Float = (AuraDspController.getInstance().state.value.loudnessGainDb / 15f).coerceIn(0f, 1f)
    ) {
        isEqEnabled = enabled
        currentEqBands = bands
        currentBassBoostStrength = bassBoostStrength.coerceIn(0, 1000)
        beatFocusEnabled = beatFocus
        vocalCrystalEnabled = vocalCrystal

        val sid = _audioSessionId.value
        val dsp = AuraDspController.getInstance(sid)
        if (sid > 0) {
            dsp.attachToSession(sid)
        }
        dsp.setEnabled(enabled)
        if (bands.isNotEmpty()) {
            val tenBands = if (bands.size >= 10) {
                bands.take(10)
            } else {
                List(10) { idx -> bands.getOrElse(idx / 2) { 0f } }
            }
            dsp.setBandLevels(tenBands, dsp.state.value.activePresetId)
        }
        dsp.setBassBoost(bassBoostStrength)
        dsp.setVirtualizer(virtualizer.coerceIn(0f, 1f))
        dsp.setLoudnessGain((loudness.coerceIn(0f, 1f) * 15f))
        if (beatFocus) {
            dsp.setSubBassPunch(0.65f)
        }
        if (vocalCrystal) {
            dsp.setVocalClarity(0.75f)
        }

        applyVolume()
    }

    private fun calculateGainForFreq(freqHz: Float, gains: List<Float>): Float {
        if (gains.isEmpty()) return 0f
        val nominalFreqs = floatArrayOf(31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)
        if (freqHz <= nominalFreqs.first()) return gains.first()
        if (freqHz >= nominalFreqs.last()) return gains.last()

        for (i in 0 until nominalFreqs.size - 1) {
            val f1 = nominalFreqs[i]
            val f2 = nominalFreqs[i + 1]
            if (freqHz in f1..f2) {
                val log1 = kotlin.math.ln(f1.toDouble())
                val log2 = kotlin.math.ln(f2.toDouble())
                val logFreq = kotlin.math.ln(freqHz.toDouble())
                val fraction = ((logFreq - log1) / (log2 - log1)).toFloat().coerceIn(0f, 1f)
                val g1 = gains.getOrElse(i) { 0f }
                val g2 = gains.getOrElse(i + 1) { 0f }
                return g1 + fraction * (g2 - g1)
            }
        }
        return gains.last()
    }

    private fun applyCurrentEffects(suppressLoudnessBoost: Boolean = false) {
        val sid = _audioSessionId.value
        if (sid > 0) {
            try {
                AuraDspController.getInstance(sid).attachToSession(sid)
            } catch (e: Exception) {
                Log.w(tag, "AuraDspController applyCurrentEffects warning: ${e.message}")
            }
        }
    }

    private fun releaseEffects() {
        try { equalizer?.release() } catch (_: Exception) {}
        try { bassBoost?.release() } catch (_: Exception) {}
        try { virtualizer?.release() } catch (_: Exception) {}
        equalizer = null
        bassBoost = null
        virtualizer = null
        try { AuraDspController.getInstance().release() } catch (_: Exception) {}
    }

    private fun startProgressTracker() {
        stopProgressTracker()
        progressJob = engineScope.launch {
            while (isActive) {
                if (usingExoPlayer) {
                    val exo = exoPlayer
                    if (exo != null &&
                        isPlayerPrepared &&
                        _isPlayWhenReady.value &&
                        exo.playbackState == Player.STATE_READY &&
                        exo.isPlaying
                    ) {
                        try {
                            val nowMs = System.currentTimeMillis()
                            val inSeekWindow = isSeekingInProgress && (nowMs - lastSeekTimestamp < 380L)
                            if (!inSeekWindow) {
                                if (isSeekingInProgress && (nowMs - lastSeekTimestamp >= 380L)) {
                                    isSeekingInProgress = false
                                }
                                val d = exo.duration
                                if (d > 1000L && d != androidx.media3.common.C.TIME_UNSET && d != _duration.value) {
                                    _duration.value = d
                                }
                                val realPos = exo.currentPosition
                                if (realPos >= 0L) {
                                    val safeMax = _duration.value.coerceAtLeast(realPos)
                                    _currentPosition.value = realPos.coerceIn(0L, safeMax)

                                    val loopA = _loopStartMs.value
                                    val loopB = _loopEndMs.value
                                    if (loopA != null && loopB != null && loopB > loopA + 350L && realPos >= loopB) {
                                        seekTo(loopA)
                                    }
                                }
                            }
                        } catch (_: Exception) {}
                    }
                    delay(40L)
                    continue
                }

                val currentMp = mediaPlayer
                if (currentMp != null && isPlayerPrepared && _isPlayWhenReady.value) {
                    try {
                        val nowMs = System.currentTimeMillis()
                        val inSeekWindow = isSeekingInProgress && (nowMs - lastSeekTimestamp < 500L)
                        if (!inSeekWindow) {
                            if (isSeekingInProgress && (nowMs - lastSeekTimestamp >= 500L)) {
                                isSeekingInProgress = false
                            }
                            if (currentMp.isPlaying) {
                                val realPos = currentMp.currentPosition.toLong()
                                if (realPos >= 0L) {
                                    val safeMax = _duration.value.coerceAtLeast(realPos)
                                    _currentPosition.value = realPos.coerceIn(0L, safeMax)

                                    // 1. A-B Beat Looper enforcement
                                    val loopA = _loopStartMs.value
                                    val loopB = _loopEndMs.value
                                    if (loopA != null && loopB != null && loopB > loopA + 350L && realPos >= loopB) {
                                        seekTo(loopA)
                                    } else if (
                                        // 2. Smart Silence-Trimming DJ Mix enforcement
                                        smartSilenceTrimEnabled &&
                                        loopB == null &&
                                        repeatMode != RepeatMode.ONE &&
                                        !smartTrimTriggeredForCurrentTrack
                                    ) {
                                        val trimPoint = smartTrimTargetMs
                                        if (trimPoint != null && realPos >= trimPoint) {
                                            smartTrimTriggeredForCurrentTrack = true
                                            Log.d(tag, "Smart Silence-Trimming DJ Mix triggered at ${realPos}ms (duration=${_duration.value}ms)")
                                            onTrackCompleted?.invoke()
                                        }
                                    }
                                }
                            }
                        }
                    } catch (_: Exception) {}
                }
                delay(35L)
            }
        }
    }

    private fun stopProgressTracker() {
        progressJob?.cancel()
        progressJob = null
    }

    fun release() {
        abandonAudioFocus()
        try {
            deviceCallback?.let { audioManager.unregisterAudioDeviceCallback(it) }
        } catch (_: Exception) {}
        deviceCallback = null
        stopProgressTracker()
        fadeJob?.cancel()
        fadeJob = null
        releaseEffects()
        try {
            exoPlayer?.release()
        } catch (e: Exception) {
            Log.e(tag, "Error releasing ExoPlayer", e)
        }
        exoPlayer = null
        usingExoPlayer = false
        try {
            mediaPlayer?.release()
        } catch (e: Exception) {
            Log.e(tag, "Error releasing MediaPlayer", e)
        }
        mediaPlayer = null
        try {
            preloadedPlayer?.release()
        } catch (_: Exception) {}
        preloadedPlayer = null
        preloadedTrackId = null
        _status.value = PlayerStatus.IDLE
        _isPlayWhenReady.value = false
    }
}
