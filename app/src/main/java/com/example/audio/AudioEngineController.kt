package com.example.audio

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.example.data.local.MyEqDatabase
import com.example.data.local.MyEqRepository
import com.example.data.local.PreferencesRepository
import com.example.data.local.PresetEntity
import com.example.data.model.AudioBandInfo
import com.example.data.model.ConnectedAudioDevice
import com.example.data.model.DspEngineMode
import com.example.data.model.UserPreferences
import com.example.quickaccess.MyEqTileService
import com.example.quickaccess.MyEqWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AudioEngineState(
  val masterEnabled: Boolean = true,
  val bands: List<AudioBandInfo> = defaultBandInfos(listOf(0, 0, 0, 0, 0)),
  val bassBoost: Int = 0,
  val virtualizer: Int = 0,
  val volumeBoostMb: Int = 0,
  val activePresetId: Long = 1L,
  val activePresetName: String = "Flat",
  val hasUnsavedChanges: Boolean = false,
  val connectedDevice: ConnectedAudioDevice,
  val autoMatchBanner: String? = null,
  val hardwareReady: Boolean = false,
  val activeSessionId: Int = 0,
  val dspEngineLabel: String = "Initializing DSP…",
  val dspMode: DspEngineMode = DspEngineMode.AUTO,
)

fun defaultBandInfos(levelsMb: List<Int>): List<AudioBandInfo> {
  val freqs = listOf(60, 230, 910, 3600, 14000)
  val labels = listOf("60 Hz", "230 Hz", "910 Hz", "3.6 kHz", "14 kHz")
  return freqs.indices.map { i ->
    AudioBandInfo(
      index = i,
      centerFreqHz = freqs[i],
      label = labels[i],
      levelMb = levelsMb.getOrElse(i) { 0 },
      minLevelMb = -1500,
      maxLevelMb = 1500,
    )
  }
}

class AudioEngineController private constructor(private val appContext: Context) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
  private val mainHandler = Handler(Looper.getMainLooper())

  val repository: MyEqRepository by lazy {
    val db = MyEqDatabase.getInstance(appContext)
    val prefs = PreferencesRepository(appContext)
    MyEqRepository(appContext, db, prefs)
  }

  val deviceMonitor = AudioDeviceMonitor(appContext)

  private val _state =
    MutableStateFlow(
      AudioEngineState(connectedDevice = deviceMonitor.activeDevice.value)
    )
  val state: StateFlow<AudioEngineState> = _state.asStateFlow()

  private var dynamicsProcessing: DynamicsProcessing? = null
  private var equalizer: Equalizer? = null
  private var bassBoostFx: BassBoost? = null
  private var virtualizerFx: Virtualizer? = null
  private var loudnessEnhancer: LoudnessEnhancer? = null

  private val openSessions = linkedMapOf<Int, String>()
  private var currentSessionId: Int = -1
  private var currentEngineMode: DspEngineMode = DspEngineMode.AUTO
  private var persistJob: Job? = null
  private var initialized = false
  private var prefsLoaded = false
  private var pendingForegroundStart = false

  private var playbackCallback: AudioManager.AudioPlaybackCallback? = null

  fun initialize() {
    if (initialized) return
    initialized = true

    deviceMonitor.start { newDevice ->
      handleConnectedDeviceChange(newDevice)
    }

    registerPlaybackListener()

    scope.launch {
      deviceMonitor.activeDevice.collect { device ->
        _state.update { it.copy(connectedDevice = device) }
      }
    }

    scope.launch {
      repository.ensureSeeded()
      val prefs = repository.prefs.getCurrent()
      val preset = repository.getPresetById(prefs.activePresetId)
      currentEngineMode = prefs.dspEngineMode
      _state.update {
        it.copy(
          masterEnabled = prefs.masterEnabled,
          bands = buildBandInfos(prefs.currentBandsMb),
          bassBoost = prefs.currentBassBoost,
          virtualizer = prefs.currentVirtualizer,
          volumeBoostMb = prefs.currentVolumeBoostMb.coerceAtMost(prefs.maxBoostCeilingMb),
          activePresetId = prefs.activePresetId,
          activePresetName = preset?.name ?: "Custom",
          hasUnsavedChanges = prefs.hasUnsavedChanges,
          dspMode = prefs.dspEngineMode,
        )
      }
      prefsLoaded = true
      attachAudioEffects(resolveTargetSessionId(), forceReattach = true)
      applyCurrentStateToEffects()
      if (pendingForegroundStart && prefs.masterEnabled) {
        pendingForegroundStart = false
        startForegroundServiceIfAllowed()
      }
      notifyQuickAccessSurfaces()
    }
  }

  fun startForegroundServiceIfAllowed() {
    val intent = Intent(appContext, AudioEngineService::class.java)
    runCatching {
      ContextCompat.startForegroundService(appContext, intent)
    }
  }

  fun startServiceOnAppLaunch() {
    if (!prefsLoaded) {
      pendingForegroundStart = true
    } else if (_state.value.masterEnabled) {
      pendingForegroundStart = false
      startForegroundServiceIfAllowed()
    }
  }

  fun onNotificationPermissionGranted() {
    if (_state.value.masterEnabled) {
      startForegroundServiceIfAllowed()
    }
    notifyQuickAccessSurfaces()
  }

  fun onAudioSessionOpened(sessionId: Int, packageName: String = "") {
    if (sessionId <= 0) return
    openSessions[sessionId] = packageName
    if (currentEngineMode != DspEngineMode.GLOBAL_MIX) {
      attachAudioEffects(sessionId, forceReattach = false)
    }
  }

  fun onAudioSessionClosed(sessionId: Int) {
    if (sessionId <= 0) return
    openSessions.remove(sessionId)
    if (currentSessionId == sessionId) {
      val fallback = resolveTargetSessionId()
      attachAudioEffects(fallback, forceReattach = true)
    }
  }

  fun setDspEngineMode(mode: DspEngineMode) {
    currentEngineMode = mode
    _state.update { it.copy(dspMode = mode) }
    attachAudioEffects(resolveTargetSessionId(), forceReattach = true)
    scope.launch {
      repository.prefs.setDspEngineMode(mode)
    }
  }

  fun resyncAudioEffects() {
    attachAudioEffects(resolveTargetSessionId(), forceReattach = true)
  }

  private fun resolveTargetSessionId(): Int {
    if (currentEngineMode == DspEngineMode.GLOBAL_MIX) return 0
    return openSessions.keys.lastOrNull() ?: 0
  }

  private fun registerPlaybackListener() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val cb =
      object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) {
          val activeCount = configs?.size ?: 0
          if (activeCount > 0) {
            if (!hasAnyEffectControl() || !isAnyEffectAttached()) {
              attachAudioEffects(resolveTargetSessionId(), forceReattach = true)
            } else {
              applyCurrentStateToEffects()
            }
          }
        }
      }
    playbackCallback = cb
    runCatching { audioManager.registerAudioPlaybackCallback(cb, mainHandler) }
  }

  private fun isAnyEffectAttached(): Boolean =
    dynamicsProcessing != null || equalizer != null || loudnessEnhancer != null

  private fun hasAnyEffectControl(): Boolean {
    val dpCtrl =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        runCatching { dynamicsProcessing?.hasControl() == true }.getOrDefault(false)
      } else {
        false
      }
    val eqCtrl = runCatching { equalizer?.hasControl() == true }.getOrDefault(false)
    val leCtrl = runCatching { loudnessEnhancer?.hasControl() == true }.getOrDefault(false)
    return dpCtrl || eqCtrl || leCtrl
  }

  fun attachAudioEffects(sessionId: Int, forceReattach: Boolean = false) {
    if (!forceReattach && currentSessionId == sessionId && isAnyEffectAttached()) return
    releaseEffects()
    currentSessionId = sessionId

    val useLegacyOnly = currentEngineMode == DspEngineMode.LEGACY_AUDIOFX
    var engineUsed = "Unavailable"
    var anySuccess = false

    if (!useLegacyOnly && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      val dp = createDynamicsProcessing(sessionId)
      if (dp != null) {
        dynamicsProcessing = dp
        anySuccess = true
        engineUsed = "DynamicsProcessing DSP"
      }
    }

    // Attach Virtualizer for stereo spatialization (works alongside DynamicsProcessing or Legacy)
    runCatching {
      Virtualizer(EFFECT_PRIORITY, sessionId).apply {
        virtualizerFx = this
        anySuccess = true
      }
    }

    // Fallback or explicit Legacy AudioFX stack (Equalizer + BassBoost + LoudnessEnhancer)
    if (dynamicsProcessing == null) {
      var legacyCount = 0
      runCatching {
        Equalizer(EFFECT_PRIORITY, sessionId).apply {
          equalizer = this
          anySuccess = true
          legacyCount++
        }
      }
      runCatching {
        BassBoost(EFFECT_PRIORITY, sessionId).apply {
          bassBoostFx = this
          anySuccess = true
          legacyCount++
        }
      }
      runCatching {
        LoudnessEnhancer(sessionId).apply {
          loudnessEnhancer = this
          anySuccess = true
          legacyCount++
        }
      }
      if (legacyCount > 0) {
        engineUsed = "Legacy AudioFX"
      }
    }

    val sessionLabel = if (sessionId == 0) "Global Mix" else "Session #$sessionId"
    val fullLabel = if (anySuccess) "$engineUsed · $sessionLabel" else "No AudioFX on device"

    _state.update {
      it.copy(
        bands = buildBandInfos(it.bands.map { b -> b.levelMb }),
        hardwareReady = anySuccess,
        activeSessionId = sessionId,
        dspEngineLabel = fullLabel,
      )
    }
    applyCurrentStateToEffects()
  }

  @RequiresApi(Build.VERSION_CODES.P)
  private fun createDynamicsProcessing(sessionId: Int): DynamicsProcessing? {
    val channelCandidates = listOf(2, 1)
    for (channels in channelCandidates) {
      val created =
        runCatching {
          val s = _state.value
          val eq = buildDynamicsEq(s.bands, s.bassBoost, s.masterEnabled)
          val limiter = buildDynamicsLimiter(s.masterEnabled)
          val builder =
            DynamicsProcessing.Config.Builder(
              DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
              channels,
              true,
              5,
              false,
              0,
              false,
              0,
              true,
            )
              .setPreferredFrameDuration(10f)
              .setInputGainAllChannelsTo(if (s.masterEnabled) s.volumeBoostMb / 100f else 0f)
              .setPreEqAllChannelsTo(eq)
              .setLimiterAllChannelsTo(limiter)

          DynamicsProcessing(EFFECT_PRIORITY, sessionId, builder.build())
        }.getOrNull()
      if (created != null) return created
    }
    return null
  }

  @RequiresApi(Build.VERSION_CODES.P)
  private fun buildDynamicsEq(
    bands: List<AudioBandInfo>,
    bassBoost: Int,
    enabled: Boolean,
  ): DynamicsProcessing.Eq {
    val eq = DynamicsProcessing.Eq(true, enabled, 5)
    val bassSubDb = (bassBoost / 1000f) * 10.0f
    val bassLowMidDb = (bassBoost / 1000f) * 5.0f

    for (i in 0 until 5) {
      val baseDb = (bands.getOrNull(i)?.levelMb ?: 0) / 100f
      val extraDb =
        when (i) {
          0 -> bassSubDb
          1 -> bassLowMidDb
          else -> 0f
        }
      val totalDb = (baseDb + extraDb).coerceIn(-15f, 20f)
      val band = DynamicsProcessing.EqBand(enabled, DP_BAND_CUTOFF_HZ[i], totalDb)
      eq.setBand(i, band)
    }
    return eq
  }

  @RequiresApi(Build.VERSION_CODES.P)
  private fun buildDynamicsLimiter(enabled: Boolean): DynamicsProcessing.Limiter {
    return DynamicsProcessing.Limiter(
      true,
      enabled,
      0,
      1.0f,
      60.0f,
      8.0f,
      -1.0f,
      0.0f,
    )
  }

  fun releaseEffects() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      runCatching { dynamicsProcessing?.release() }
      dynamicsProcessing = null
    }
    runCatching { equalizer?.release() }
    runCatching { bassBoostFx?.release() }
    runCatching { virtualizerFx?.release() }
    runCatching { loudnessEnhancer?.release() }
    equalizer = null
    bassBoostFx = null
    virtualizerFx = null
    loudnessEnhancer = null
  }

  fun setMasterEnabled(enabled: Boolean) {
    _state.update { it.copy(masterEnabled = enabled) }
    if (enabled && !isAnyEffectAttached()) {
      attachAudioEffects(resolveTargetSessionId(), forceReattach = true)
    } else {
      applyCurrentStateToEffects()
    }
    scope.launch {
      repository.prefs.setMasterEnabled(enabled)
      notifyQuickAccessSurfaces()
    }
    if (enabled) startForegroundServiceIfAllowed()
  }

  fun toggleMaster() {
    setMasterEnabled(!_state.value.masterEnabled)
  }

  fun setBandLevel(index: Int, levelMb: Int) {
    val current = _state.value
    val updatedBands =
      current.bands.map { band ->
        if (band.index == index) {
          band.copy(levelMb = levelMb.coerceIn(band.minLevelMb, band.maxLevelMb))
        } else {
          band
        }
      }
    _state.update { it.copy(bands = updatedBands, hasUnsavedChanges = true) }
    applyCurrentStateToEffects()
    schedulePersistLiveControls()
  }

  fun setBassBoost(strength: Int) {
    val clamped = strength.coerceIn(0, 1000)
    _state.update { it.copy(bassBoost = clamped, hasUnsavedChanges = true) }
    applyCurrentStateToEffects()
    schedulePersistLiveControls()
  }

  fun setVirtualizer(strength: Int) {
    val clamped = strength.coerceIn(0, 1000)
    _state.update { it.copy(virtualizer = clamped, hasUnsavedChanges = true) }
    applyCurrentStateToEffects()
    schedulePersistLiveControls()
  }

  fun setVolumeBoost(gainMb: Int, ceilingMb: Int = 1500) {
    val clamped = gainMb.coerceIn(0, ceilingMb)
    _state.update { it.copy(volumeBoostMb = clamped, hasUnsavedChanges = true) }
    applyCurrentStateToEffects()
    schedulePersistLiveControls()
    notifyQuickAccessSurfaces()
  }

  fun toggleQuickBoost() {
    scope.launch {
      val prefs = repository.prefs.getCurrent()
      val next = if (_state.value.volumeBoostMb > 100) 0 else minOf(600, prefs.maxBoostCeilingMb)
      setVolumeBoost(next, prefs.maxBoostCeilingMb)
    }
  }

  fun applyPreset(preset: PresetEntity, bannerMessage: String? = null) {
    val bands = buildBandInfos(preset.bandLevelsMb)
    _state.update {
      it.copy(
        bands = bands,
        bassBoost = preset.bassBoost,
        virtualizer = preset.virtualizer,
        volumeBoostMb = preset.volumeBoostMb,
        activePresetId = preset.id,
        activePresetName = preset.name,
        hasUnsavedChanges = false,
        autoMatchBanner = bannerMessage,
      )
    }
    applyCurrentStateToEffects()
    scope.launch {
      repository.prefs.applyPresetState(
        presetId = preset.id,
        bandsMb = preset.bandLevelsMb,
        bassBoost = preset.bassBoost,
        virtualizer = preset.virtualizer,
        volumeBoostMb = preset.volumeBoostMb,
      )
      notifyQuickAccessSurfaces()
    }
  }

  fun cycleNextPreset() {
    scope.launch {
      val presets = repository.getAllPresets()
      if (presets.isEmpty()) return@launch
      val currentIndex = presets.indexOfFirst { it.id == _state.value.activePresetId }
      val nextPreset = presets[(currentIndex + 1) % presets.size]
      applyPreset(nextPreset)
    }
  }

  fun dismissAutoMatchBanner() {
    _state.update { it.copy(autoMatchBanner = null) }
  }

  fun bindCurrentDeviceToActivePreset() {
    val current = _state.value
    scope.launch {
      repository.bindDeviceToPreset(current.connectedDevice, current.activePresetId, autoApply = true)
      _state.update {
        it.copy(
          autoMatchBanner =
            "Remembered '${current.activePresetName}' for ${current.connectedDevice.displayName}"
        )
      }
    }
  }

  private fun handleConnectedDeviceChange(device: ConnectedAudioDevice) {
    scope.launch {
      val prefs: UserPreferences = repository.prefs.getCurrent()
      if (!prefs.autoMatchHeadphones) return@launch
      val match = repository.resolvePresetForDevice(device) ?: return@launch
      val (preset, wasCustomRule) = match
      val verb = if (wasCustomRule) "Loaded saved" else "Auto-matched"
      applyPreset(
        preset = preset,
        bannerMessage = "$verb '${preset.name}' for ${device.displayName}",
      )
    }
  }

  private fun schedulePersistLiveControls() {
    persistJob?.cancel()
    persistJob =
      scope.launch {
        delay(220)
        val s = _state.value
        repository.prefs.updateLiveAudioControls(
          bandsMb = s.bands.map { it.levelMb },
          bassBoost = s.bassBoost,
          virtualizer = s.virtualizer,
          volumeBoostMb = s.volumeBoostMb,
          hasUnsavedChanges = s.hasUnsavedChanges,
        )
      }
  }

  private fun buildBandInfos(levelsMb: List<Int>): List<AudioBandInfo> {
    if (dynamicsProcessing != null) {
      return defaultBandInfos(levelsMb)
    }
    val eq = equalizer ?: return defaultBandInfos(levelsMb)
    return runCatching {
      val count = eq.numberOfBands.toInt().coerceAtMost(5)
      val range = eq.bandLevelRange
      val minMb = range[0].toInt()
      val maxMb = range[1].toInt()
      (0 until count).map { idx ->
        val freqHz = eq.getCenterFreq(idx.toShort()) / 1000
        AudioBandInfo(
          index = idx,
          centerFreqHz = freqHz,
          label = formatFreqLabel(freqHz),
          levelMb = levelsMb.getOrElse(idx) { 0 }.coerceIn(minMb, maxMb),
          minLevelMb = minMb,
          maxLevelMb = maxMb,
        )
      }
    }.getOrElse { defaultBandInfos(levelsMb) }
  }

  private fun formatFreqLabel(hz: Int): String =
    if (hz >= 1000) {
      val khz = hz / 1000f
      if (khz % 1f == 0f) "${khz.toInt()} kHz" else "${"%.1f".format(khz)} kHz"
    } else {
      "$hz Hz"
    }

  private fun applyCurrentStateToEffects() {
    val s = _state.value
    val enabled = s.masterEnabled

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      dynamicsProcessing?.let { dp ->
        runCatching {
          val inputGainDb = if (enabled) (s.volumeBoostMb / 100f) else 0f
          dp.setInputGainAllChannelsTo(inputGainDb)
          dp.setPreEqAllChannelsTo(buildDynamicsEq(s.bands, s.bassBoost, enabled))
          dp.setLimiterAllChannelsTo(buildDynamicsLimiter(enabled))
          dp.enabled = enabled
        }
      }
    }

    runCatching {
      equalizer?.let { eq ->
        if (enabled) {
          val count = minOf(eq.numberOfBands.toInt(), s.bands.size)
          for (i in 0 until count) {
            eq.setBandLevel(i.toShort(), s.bands[i].levelMb.toShort())
          }
        }
        eq.enabled = enabled
      }
    }

    runCatching {
      bassBoostFx?.let { bass ->
        if (enabled && s.bassBoost > 0 && bass.strengthSupported) {
          bass.setStrength(s.bassBoost.toShort())
        }
        bass.enabled = enabled && s.bassBoost > 0
      }
    }

    runCatching {
      virtualizerFx?.let { virt ->
        if (enabled && s.virtualizer > 0 && virt.strengthSupported) {
          virt.setStrength(s.virtualizer.toShort())
        }
        virt.enabled = enabled && s.virtualizer > 0
      }
    }

    runCatching {
      loudnessEnhancer?.let { le ->
        val gain = if (enabled) s.volumeBoostMb else 0
        le.setTargetGain(gain)
        le.enabled = enabled && gain > 0
        if (enabled && gain > 0) {
          le.setTargetGain(gain)
        }
      }
    }
  }

  fun notifyQuickAccessSurfaces() {
    MyEqWidgetProvider.updateAllWidgets(appContext)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
      MyEqTileService.requestTileSync(appContext)
    }
    AudioEngineService.refreshNotification(appContext)
  }

  companion object {
    private const val EFFECT_PRIORITY = Int.MAX_VALUE
    private val DP_BAND_CUTOFF_HZ = floatArrayOf(120f, 460f, 1800f, 7000f, 20000f)

    @Volatile private var instance: AudioEngineController? = null

    fun getInstance(context: Context): AudioEngineController {
      return instance
        ?: synchronized(this) {
          instance
            ?: AudioEngineController(context.applicationContext).also {
              instance = it
              it.initialize()
            }
        }
    }
  }
}
