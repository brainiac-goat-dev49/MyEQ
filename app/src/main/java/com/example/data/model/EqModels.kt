package com.example.data.model

import com.squareup.moshi.JsonClass

enum class ThemeMode(val label: String) {
  SYSTEM("System"),
  DARK("Dark"),
  LIGHT("Light"),
}

enum class AccentPalette(val label: String) {
  ELECTRIC_CYAN("Electric Cyan"),
  AMBER_STUDIO("Amber Studio"),
  EMERALD_PULSE("Emerald Pulse"),
  CRIMSON_SYNTH("Crimson Synth"),
  VIOLET_WAVE("Violet Wave"),
  DYNAMIC_YOU("Dynamic You"),
}

enum class SurfaceStyle(val label: String) {
  OLED_BLACK("OLED Pitch"),
  DEEP_SLATE("Deep Slate"),
  CRISP_LIGHT("Crisp Minimal"),
}

enum class ControlStyle(val label: String) {
  CURVE_SLIDERS("Curve + Faders"),
  SEGMENTED_BARS("Segmented Bars"),
}

enum class DspEngineMode(val label: String) {
  AUTO("Auto (Smart DSP)"),
  GLOBAL_MIX("Global Mix (Session 0)"),
  LEGACY_AUDIOFX("Legacy AudioFX"),
}

enum class AudioDeviceCategory(val label: String) {
  SPEAKER("Built-in Speaker"),
  WIRED_HEADSET("Wired Headphones"),
  USB_AUDIO("USB Audio / DAC"),
  BLUETOOTH_TWS("Bluetooth Earbuds / Headset"),
  BLUETOOTH_OVER_EAR("Bluetooth Headphones"),
  BLUETOOTH_SPEAKER("Bluetooth Speaker"),
}

data class ConnectedAudioDevice(
  val signature: String,
  val displayName: String,
  val category: AudioDeviceCategory,
  val isWireless: Boolean,
  val isExternal: Boolean,
)

data class AudioBandInfo(
  val index: Int,
  val centerFreqHz: Int,
  val label: String,
  val levelMb: Int,
  val minLevelMb: Int,
  val maxLevelMb: Int,
)

@JsonClass(generateAdapter = true)
data class EqPresetDocument(
  val format: String = "myeq-preset",
  val version: Int = 1,
  val name: String,
  val bandsMb: List<Int>,
  val bassBoost: Int,
  val virtualizer: Int,
  val volumeBoostMb: Int,
  val recommendedCategory: String = "BALANCED",
)

@JsonClass(generateAdapter = true)
data class BackupDeviceRuleDto(
  val deviceSignature: String,
  val displayName: String,
  val deviceCategory: String,
  val presetName: String,
  val autoApply: Boolean,
)

@JsonClass(generateAdapter = true)
data class BackupPreferencesDto(
  val themeMode: String,
  val accentPalette: String,
  val surfaceStyle: String,
  val controlStyle: String,
  val autostartEnabled: Boolean,
  val autoMatchHeadphones: Boolean,
  val githubRepoSlug: String,
  val maxBoostCeilingMb: Int,
)

@JsonClass(generateAdapter = true)
data class BackupDocument(
  val format: String = "myeq-backup",
  val version: Int = 1,
  val exportedAt: Long,
  val presets: List<EqPresetDocument>,
  val deviceRules: List<BackupDeviceRuleDto>,
  val preferences: BackupPreferencesDto,
)

data class UserPreferences(
  val masterEnabled: Boolean = true,
  val activePresetId: Long = 1L,
  val currentBandsMb: List<Int> = listOf(0, 0, 0, 0, 0),
  val currentBassBoost: Int = 0,
  val currentVirtualizer: Int = 0,
  val currentVolumeBoostMb: Int = 0,
  val hasUnsavedChanges: Boolean = false,
  val autostartEnabled: Boolean = true,
  val autoMatchHeadphones: Boolean = true,
  val themeMode: ThemeMode = ThemeMode.DARK,
  val accentPalette: AccentPalette = AccentPalette.ELECTRIC_CYAN,
  val surfaceStyle: SurfaceStyle = SurfaceStyle.DEEP_SLATE,
  val controlStyle: ControlStyle = ControlStyle.CURVE_SLIDERS,
  val githubRepoSlug: String = "https://github.com/brainiac-goat-dev49/MyEQ/releases/tag/latest",
  val skippedUpdateVersion: String = "",
  val maxBoostCeilingMb: Int = 1500,
  val dspEngineMode: DspEngineMode = DspEngineMode.AUTO,
)
