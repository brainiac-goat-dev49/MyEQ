package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AccentPalette
import com.example.data.model.ControlStyle
import com.example.data.model.DspEngineMode
import com.example.data.model.SurfaceStyle
import com.example.data.model.ThemeMode
import com.example.data.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.myEqDataStore: DataStore<Preferences> by preferencesDataStore(name = "myeq_prefs")

class PreferencesRepository(private val context: Context) {

  private object Keys {
    val MASTER_ENABLED = booleanPreferencesKey("master_enabled")
    val ACTIVE_PRESET_ID = longPreferencesKey("active_preset_id")
    val BANDS_MB = stringPreferencesKey("bands_mb")
    val BASS_BOOST = intPreferencesKey("bass_boost")
    val VIRTUALIZER = intPreferencesKey("virtualizer")
    val VOLUME_BOOST_MB = intPreferencesKey("volume_boost_mb")
    val HAS_UNSAVED_CHANGES = booleanPreferencesKey("has_unsaved_changes")
    val AUTOSTART_ENABLED = booleanPreferencesKey("autostart_enabled")
    val AUTO_MATCH_HEADPHONES = booleanPreferencesKey("auto_match_headphones")
    val THEME_MODE = stringPreferencesKey("theme_mode")
    val ACCENT_PALETTE = stringPreferencesKey("accent_palette")
    val SURFACE_STYLE = stringPreferencesKey("surface_style")
    val CONTROL_STYLE = stringPreferencesKey("control_style")
    val GITHUB_REPO_SLUG = stringPreferencesKey("github_repo_slug")
    val SKIPPED_UPDATE_VERSION = stringPreferencesKey("skipped_update_version")
    val MAX_BOOST_CEILING_MB = intPreferencesKey("max_boost_ceiling_mb")
    val DSP_ENGINE_MODE = stringPreferencesKey("dsp_engine_mode")
  }

  val preferencesFlow: Flow<UserPreferences> =
    context.myEqDataStore.data.map { prefs -> prefs.toUserPreferences() }

  suspend fun getCurrent(): UserPreferences = context.myEqDataStore.data.first().toUserPreferences()

  suspend fun setMasterEnabled(enabled: Boolean) {
    context.myEqDataStore.edit { it[Keys.MASTER_ENABLED] = enabled }
  }

  suspend fun applyPresetState(
    presetId: Long,
    bandsMb: List<Int>,
    bassBoost: Int,
    virtualizer: Int,
    volumeBoostMb: Int,
  ) {
    context.myEqDataStore.edit {
      it[Keys.ACTIVE_PRESET_ID] = presetId
      it[Keys.BANDS_MB] = bandsMb.joinToString(",")
      it[Keys.BASS_BOOST] = bassBoost
      it[Keys.VIRTUALIZER] = virtualizer
      it[Keys.VOLUME_BOOST_MB] = volumeBoostMb
      it[Keys.HAS_UNSAVED_CHANGES] = false
    }
  }

  suspend fun updateLiveAudioControls(
    bandsMb: List<Int>,
    bassBoost: Int,
    virtualizer: Int,
    volumeBoostMb: Int,
    hasUnsavedChanges: Boolean = true,
  ) {
    context.myEqDataStore.edit {
      it[Keys.BANDS_MB] = bandsMb.joinToString(",")
      it[Keys.BASS_BOOST] = bassBoost
      it[Keys.VIRTUALIZER] = virtualizer
      it[Keys.VOLUME_BOOST_MB] = volumeBoostMb
      it[Keys.HAS_UNSAVED_CHANGES] = hasUnsavedChanges
    }
  }

  suspend fun setAutostartEnabled(enabled: Boolean) {
    context.myEqDataStore.edit { it[Keys.AUTOSTART_ENABLED] = enabled }
  }

  suspend fun setAutoMatchHeadphones(enabled: Boolean) {
    context.myEqDataStore.edit { it[Keys.AUTO_MATCH_HEADPHONES] = enabled }
  }

  suspend fun setThemeMode(mode: ThemeMode) {
    context.myEqDataStore.edit { it[Keys.THEME_MODE] = mode.name }
  }

  suspend fun setAccentPalette(palette: AccentPalette) {
    context.myEqDataStore.edit { it[Keys.ACCENT_PALETTE] = palette.name }
  }

  suspend fun setSurfaceStyle(style: SurfaceStyle) {
    context.myEqDataStore.edit { it[Keys.SURFACE_STYLE] = style.name }
  }

  suspend fun setControlStyle(style: ControlStyle) {
    context.myEqDataStore.edit { it[Keys.CONTROL_STYLE] = style.name }
  }

  suspend fun setGithubRepoSlug(slug: String) {
    context.myEqDataStore.edit { it[Keys.GITHUB_REPO_SLUG] = slug.trim() }
  }

  suspend fun setSkippedUpdateVersion(versionTag: String) {
    context.myEqDataStore.edit { it[Keys.SKIPPED_UPDATE_VERSION] = versionTag.trim() }
  }

  suspend fun setMaxBoostCeilingMb(ceilingMb: Int) {
    context.myEqDataStore.edit { it[Keys.MAX_BOOST_CEILING_MB] = ceilingMb.coerceIn(600, 2000) }
  }

  suspend fun setDspEngineMode(mode: DspEngineMode) {
    context.myEqDataStore.edit { it[Keys.DSP_ENGINE_MODE] = mode.name }
  }

  private fun Preferences.toUserPreferences(): UserPreferences {
    val bands =
      this[Keys.BANDS_MB]?.split(",")?.mapNotNull { it.trim().toIntOrNull() }?.takeIf {
        it.size == 5
      } ?: listOf(0, 0, 0, 0, 0)

    return UserPreferences(
      masterEnabled = this[Keys.MASTER_ENABLED] ?: true,
      activePresetId = this[Keys.ACTIVE_PRESET_ID] ?: 1L,
      currentBandsMb = bands,
      currentBassBoost = this[Keys.BASS_BOOST] ?: 0,
      currentVirtualizer = this[Keys.VIRTUALIZER] ?: 0,
      currentVolumeBoostMb = this[Keys.VOLUME_BOOST_MB] ?: 0,
      hasUnsavedChanges = this[Keys.HAS_UNSAVED_CHANGES] ?: false,
      autostartEnabled = this[Keys.AUTOSTART_ENABLED] ?: true,
      autoMatchHeadphones = this[Keys.AUTO_MATCH_HEADPHONES] ?: true,
      themeMode = enumOrDefault(this[Keys.THEME_MODE], ThemeMode.DARK),
      accentPalette = enumOrDefault(this[Keys.ACCENT_PALETTE], AccentPalette.ELECTRIC_CYAN),
      surfaceStyle = enumOrDefault(this[Keys.SURFACE_STYLE], SurfaceStyle.DEEP_SLATE),
      controlStyle = enumOrDefault(this[Keys.CONTROL_STYLE], ControlStyle.CURVE_SLIDERS),
      githubRepoSlug =
        this[Keys.GITHUB_REPO_SLUG]
          ?: "https://github.com/brainiac-goat-dev49/MyEQ/releases/tag/latest",
      skippedUpdateVersion = this[Keys.SKIPPED_UPDATE_VERSION] ?: "",
      maxBoostCeilingMb = this[Keys.MAX_BOOST_CEILING_MB] ?: 1500,
      dspEngineMode = enumOrDefault(this[Keys.DSP_ENGINE_MODE], DspEngineMode.AUTO),
    )
  }

  private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, fallback: T): T {
    if (raw == null) return fallback
    return runCatching { enumValueOf<T>(raw) }.getOrDefault(fallback)
  }
}
