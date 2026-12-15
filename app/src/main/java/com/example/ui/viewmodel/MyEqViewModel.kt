package com.example.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.audio.AudioEngineController
import com.example.audio.AudioEngineState
import com.example.data.local.DeviceRuleEntity
import com.example.data.local.PresetEntity
import com.example.data.model.AccentPalette
import com.example.data.model.ConnectedAudioDevice
import com.example.data.model.ControlStyle
import com.example.data.model.EqPresetDocument
import com.example.data.model.SurfaceStyle
import com.example.data.model.ThemeMode
import com.example.data.model.UserPreferences
import com.example.data.remote.ApkDownloadState
import com.example.data.remote.GitHubUpdateService
import com.example.data.remote.UpdateCheckResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MyEqUiState(
  val engine: AudioEngineState,
  val presets: List<PresetEntity> = emptyList(),
  val deviceRules: List<DeviceRuleEntity> = emptyList(),
  val connectedOutputs: List<ConnectedAudioDevice> = emptyList(),
  val prefs: UserPreferences = UserPreferences(),
  val updateCheck: UpdateCheckResult = UpdateCheckResult.Idle,
  val apkDownload: ApkDownloadState = ApkDownloadState.Idle,
  val showUpdateModal: Boolean = false,
  val feedbackMessage: String? = null,
)

class MyEqViewModel(application: Application) : AndroidViewModel(application) {
  private val controller = AudioEngineController.getInstance(application)
  private val repository = controller.repository
  private val updateService = GitHubUpdateService(application)

  private val _updateCheck = MutableStateFlow<UpdateCheckResult>(UpdateCheckResult.Idle)
  private val _apkDownload = MutableStateFlow<ApkDownloadState>(ApkDownloadState.Idle)
  private val _showUpdateModal = MutableStateFlow(false)
  private val _feedbackMessage = MutableStateFlow<String?>(null)

  val uiState: StateFlow<MyEqUiState> =
    combine(
      controller.state,
      repository.presetsFlow,
      repository.deviceRulesFlow,
      controller.deviceMonitor.connectedOutputs,
      repository.userPrefsFlow,
    ) { engine, presets, rules, outputs, prefs ->
      MyEqUiState(
        engine = engine,
        presets = presets,
        deviceRules = rules,
        connectedOutputs = outputs,
        prefs = prefs,
      )
    }
      .combine(_updateCheck) { state, check -> state.copy(updateCheck = check) }
      .combine(_apkDownload) { state, dl -> state.copy(apkDownload = dl) }
      .combine(_showUpdateModal) { state, showModal -> state.copy(showUpdateModal = showModal) }
      .combine(_feedbackMessage) { state, msg -> state.copy(feedbackMessage = msg) }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MyEqUiState(engine = controller.state.value),
      )

  init {
    controller.startServiceOnAppLaunch()
    controller.deviceMonitor.refreshDevices(triggerAutoMatch = false)
    checkForUpdates(userInitiated = false)
  }

  fun onNotificationPermissionGranted() = controller.onNotificationPermissionGranted()

  fun toggleMaster() = controller.toggleMaster()

  fun setBandLevel(index: Int, levelMb: Int) = controller.setBandLevel(index, levelMb)

  fun setBassBoost(strength: Int) = controller.setBassBoost(strength)

  fun setVirtualizer(strength: Int) = controller.setVirtualizer(strength)

  fun setVolumeBoost(gainMb: Int) {
    val ceiling = uiState.value.prefs.maxBoostCeilingMb
    controller.setVolumeBoost(gainMb, ceiling)
  }

  fun resetToFlat() {
    val flat = uiState.value.presets.firstOrNull { it.name.equals("Flat", ignoreCase = true) }
    if (flat != null) {
      controller.applyPreset(flat)
    }
  }

  fun applyPreset(preset: PresetEntity) = controller.applyPreset(preset)

  fun dismissAutoMatchBanner() = controller.dismissAutoMatchBanner()

  fun bindCurrentDeviceToActivePreset() = controller.bindCurrentDeviceToActivePreset()

  fun bindDeviceToPreset(device: ConnectedAudioDevice, presetId: Long) {
    viewModelScope.launch {
      repository.bindDeviceToPreset(device, presetId, autoApply = true)
      showMessage("Bound '${device.displayName}' to selected preset")
    }
  }

  fun toggleDeviceRuleAutoApply(signature: String, enabled: Boolean) {
    viewModelScope.launch { repository.updateRuleAutoApply(signature, enabled) }
  }

  fun removeDeviceRule(signature: String) {
    viewModelScope.launch { repository.removeDeviceRule(signature) }
  }

  fun saveCurrentAsCustomPreset(name: String, categoryTag: String = "BALANCED") {
    val eng = controller.state.value
    viewModelScope.launch {
      val saved =
        repository.saveCustomPreset(
          name = name,
          bandsMb = eng.bands.map { it.levelMb },
          bassBoost = eng.bassBoost,
          virtualizer = eng.virtualizer,
          volumeBoostMb = eng.volumeBoostMb,
          categoryTag = categoryTag,
        )
      controller.applyPreset(saved)
      showMessage("Saved preset '${saved.name}'")
    }
  }

  fun renameCustomPreset(preset: PresetEntity, newName: String) {
    viewModelScope.launch {
      repository.renameCustomPreset(preset, newName)
      if (controller.state.value.activePresetId == preset.id) {
        controller.applyPreset(preset.copy(name = newName.trim()))
      }
      showMessage("Renamed preset")
    }
  }

  fun duplicatePreset(preset: PresetEntity) {
    viewModelScope.launch {
      val copy =
        repository.saveCustomPreset(
          name = "${preset.name} Copy",
          bandsMb = preset.bandLevelsMb,
          bassBoost = preset.bassBoost,
          virtualizer = preset.virtualizer,
          volumeBoostMb = preset.volumeBoostMb,
          categoryTag = preset.deviceCategoryTag,
        )
      showMessage("Duplicated '${copy.name}'")
    }
  }

  fun deleteCustomPreset(presetId: Long) {
    viewModelScope.launch {
      repository.deleteCustomPreset(presetId)
      if (controller.state.value.activePresetId == presetId) {
        resetToFlat()
      }
      showMessage("Deleted custom preset")
    }
  }

  fun currentPresetDocument(customName: String? = null): EqPresetDocument {
    val eng = controller.state.value
    return EqPresetDocument(
      name = customName?.trim()?.takeIf { it.isNotEmpty() } ?: eng.activePresetName,
      bandsMb = eng.bands.map { it.levelMb },
      bassBoost = eng.bassBoost,
      virtualizer = eng.virtualizer,
      volumeBoostMb = eng.volumeBoostMb,
      recommendedCategory = eng.connectedDevice.category.name,
    )
  }

  fun exportPresetToUri(uri: Uri, presetDoc: EqPresetDocument) {
    viewModelScope.launch {
      repository.exportPresetToUri(uri, presetDoc).fold(
        onSuccess = { showMessage("Exported '${presetDoc.name}.eq'") },
        onFailure = { showMessage("Export failed: ${it.message}") },
      )
    }
  }

  fun importPresetFromUri(uri: Uri) {
    viewModelScope.launch {
      repository.importPresetFromUri(uri).fold(
        onSuccess = { preset ->
          controller.applyPreset(preset)
          showMessage("Imported & applied '${preset.name}'")
        },
        onFailure = { showMessage("Import failed: ${it.message}") },
      )
    }
  }

  fun exportBackupToUri(uri: Uri, launchUninstallAfter: Boolean) {
    viewModelScope.launch {
      repository.exportBackupToUri(uri).fold(
        onSuccess = {
          showMessage("Backup saved safely")
          if (launchUninstallAfter) launchSystemUninstall()
        },
        onFailure = { showMessage("Backup failed: ${it.message}") },
      )
    }
  }

  fun importBackupFromUri(uri: Uri) {
    viewModelScope.launch {
      repository.importBackupFromUri(uri).fold(
        onSuccess = { count ->
          showMessage("Restored settings & $count custom preset(s)")
        },
        onFailure = { showMessage("Restore failed: ${it.message}") },
      )
    }
  }

  fun launchSystemUninstall() {
    val app = getApplication<Application>()
    val intent =
      Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.packageName}")).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    app.startActivity(intent)
  }

  fun setAutostartEnabled(enabled: Boolean) {
    viewModelScope.launch { repository.prefs.setAutostartEnabled(enabled) }
  }

  fun setAutoMatchHeadphones(enabled: Boolean) {
    viewModelScope.launch { repository.prefs.setAutoMatchHeadphones(enabled) }
  }

  fun setThemeMode(mode: ThemeMode) {
    viewModelScope.launch { repository.prefs.setThemeMode(mode) }
  }

  fun setAccentPalette(palette: AccentPalette) {
    viewModelScope.launch { repository.prefs.setAccentPalette(palette) }
  }

  fun setSurfaceStyle(style: SurfaceStyle) {
    viewModelScope.launch { repository.prefs.setSurfaceStyle(style) }
  }

  fun setControlStyle(style: ControlStyle) {
    viewModelScope.launch { repository.prefs.setControlStyle(style) }
  }

  fun setGithubRepoSlug(slug: String) {
    viewModelScope.launch { repository.prefs.setGithubRepoSlug(slug) }
  }

  fun setMaxBoostCeilingMb(ceilingMb: Int) {
    viewModelScope.launch {
      repository.prefs.setMaxBoostCeilingMb(ceilingMb)
      if (controller.state.value.volumeBoostMb > ceilingMb) {
        controller.setVolumeBoost(ceilingMb, ceilingMb)
      }
    }
  }

  fun checkForUpdates(userInitiated: Boolean = true) {
    viewModelScope.launch {
      if (userInitiated) {
        _updateCheck.value = UpdateCheckResult.Checking
      }
      val result =
        updateService.checkForUpdate(
          GitHubUpdateService.OFFICIAL_RELEASE_URL,
          BuildConfig.VERSION_NAME,
        )
      if (result is UpdateCheckResult.UpdateAvailable) {
        _updateCheck.value = result
        val skippedTag = repository.prefs.getCurrent().skippedUpdateVersion
        if (userInitiated || result.latestTag != skippedTag) {
          updateService.showUpdateAvailableNotification(result)
          _showUpdateModal.value = true
        }
      } else if (userInitiated) {
        _updateCheck.value = result
      }
    }
  }

  fun openUpdateModal() {
    if (_updateCheck.value is UpdateCheckResult.UpdateAvailable) {
      _showUpdateModal.value = true
    } else {
      checkForUpdates(userInitiated = true)
    }
  }

  fun dismissUpdateModalForLater() {
    _showUpdateModal.value = false
  }

  fun skipUpdateVersion(versionTag: String) {
    _showUpdateModal.value = false
    updateService.cancelUpdateNotification()
    viewModelScope.launch {
      repository.prefs.setSkippedUpdateVersion(versionTag)
      showMessage("Skipped $versionTag — you can still update anytime in Settings")
    }
  }

  fun downloadAndInstallApk(downloadUrl: String, fileName: String) {
    viewModelScope.launch {
      updateService.downloadApk(downloadUrl, fileName).collect { state ->
        _apkDownload.value = state
        if (state is ApkDownloadState.ReadyToInstall) {
          if (updateService.canRequestPackageInstalls()) {
            updateService.installApk(state.apkFile).onFailure {
              showMessage("Installer error: ${it.message}")
            }
          } else {
            showMessage("Enable 'Install unknown apps' for MyEQ, then tap Install")
            updateService.launchUnknownSourcesSettings()
          }
        }
      }
    }
  }

  fun retryInstallReadyApk() {
    val ready = _apkDownload.value as? ApkDownloadState.ReadyToInstall ?: return
    if (updateService.canRequestPackageInstalls()) {
      updateService.installApk(ready.apkFile)
    } else {
      updateService.launchUnknownSourcesSettings()
    }
  }

  fun openReleaseInBrowser(url: String) {
    val app = getApplication<Application>()
    runCatching {
      app.startActivity(
        Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      )
    }
  }

  fun clearFeedbackMessage() {
    _feedbackMessage.value = null
  }

  fun refreshAudioDevices() {
    controller.deviceMonitor.refreshDevices(triggerAutoMatch = true)
  }

  private fun showMessage(msg: String) {
    _feedbackMessage.value = msg
  }
}
