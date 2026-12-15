package com.example.audio

import android.content.Context
import android.content.Intent
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.data.local.MyEqDatabase
import com.example.data.local.MyEqRepository
import com.example.data.local.PreferencesRepository
import com.example.data.local.PresetEntity
import com.example.data.model.AudioBandInfo
import com.example.data.model.ConnectedAudioDevice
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

  private var equalizer: Equalizer? = null
  private var bassBoostFx: BassBoost? = null
  private var virtualizerFx: Virtualizer? = null
  private var loudnessEnhancer: LoudnessEnhancer? = null
  private var currentSessionId: Int = 0
  private var persistJob: Job? = null
  private var initialized = false
  private var prefsLoaded = false
  private var pendingForegroundStart = false

  fun initialize() {
    if (initialized) return
    initialized = true

    deviceMonitor.start { newDevice ->
      handleConnectedDeviceChange(newDevice)
    }

    scope.launch {
      deviceMonitor.activeDevice.collect { device ->
        _state.update { it.copy(connectedDevice = device) }
      }
    }

    scope.launch {
      repository.ensureSeeded()
      val prefs = repository.prefs.getCurrent()
      val preset = repository.getPresetById(prefs.activePresetId)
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
        )
      }
      prefsLoaded = true
      attachAudioEffects(0)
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

  fun attachAudioEffects(sessionId: Int) {
    if (equalizer != null && currentSessionId == sessionId) return
    releaseEffects()
    currentSessionId = sessionId

    var anySuccess = false
    runCatching {
      Equalizer(100, sessionId).apply {
        equalizer = this
        anySuccess = true
      }
    }
    runCatching {
      BassBoost(100, sessionId).apply {
        bassBoostFx = this
        anySuccess = true
      }
    }
    runCatching {
      Virtualizer(100, sessionId).apply {
        virtualizerFx = this
        anySuccess = true
      }
    }
    runCatching {
      LoudnessEnhancer(sessionId).apply {
        loudnessEnhancer = this
        anySuccess = true
      }
    }

    _state.update {
      it.copy(
        bands = buildBandInfos(it.bands.map { b -> b.levelMb }),
        hardwareReady = anySuccess,
        activeSessionId = sessionId,
      )
    }
    applyCurrentStateToEffects()
  }

  fun releaseEffects() {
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
    applyCurrentStateToEffects()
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
    val eq = equalizer
    if (eq == null) return defaultBandInfos(levelsMb)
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

    runCatching {
      equalizer?.let { eq ->
        eq.enabled = enabled
        if (enabled) {
          val count = minOf(eq.numberOfBands.toInt(), s.bands.size)
          for (i in 0 until count) {
            eq.setBandLevel(i.toShort(), s.bands[i].levelMb.toShort())
          }
        }
      }
    }

    runCatching {
      bassBoostFx?.let { bass ->
        bass.enabled = enabled && s.bassBoost > 0
        if (bass.strengthSupported && enabled) {
          bass.setStrength(s.bassBoost.toShort())
        }
      }
    }

    runCatching {
      virtualizerFx?.let { virt ->
        virt.enabled = enabled && s.virtualizer > 0
        if (virt.strengthSupported && enabled) {
          virt.setStrength(s.virtualizer.toShort())
        }
      }
    }

    runCatching {
      loudnessEnhancer?.let { le ->
        le.enabled = enabled && s.volumeBoostMb > 0
        le.setTargetGain(if (enabled) s.volumeBoostMb else 0)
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
