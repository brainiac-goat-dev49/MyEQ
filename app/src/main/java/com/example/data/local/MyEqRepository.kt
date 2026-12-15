package com.example.data.local

import android.content.Context
import android.net.Uri
import com.example.data.model.AccentPalette
import com.example.data.model.AudioDeviceCategory
import com.example.data.model.BackupDeviceRuleDto
import com.example.data.model.BackupDocument
import com.example.data.model.BackupPreferencesDto
import com.example.data.model.ConnectedAudioDevice
import com.example.data.model.ControlStyle
import com.example.data.model.EqPresetDocument
import com.example.data.model.SurfaceStyle
import com.example.data.model.ThemeMode
import com.example.data.model.UserPreferences
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class MyEqRepository(
  private val context: Context,
  private val db: MyEqDatabase,
  val prefs: PreferencesRepository,
) {
  private val presetDao = db.presetDao()
  private val ruleDao = db.deviceRuleDao()

  private val moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
  private val eqAdapter = moshi.adapter(EqPresetDocument::class.java).indent("  ")
  private val backupAdapter = moshi.adapter(BackupDocument::class.java).indent("  ")

  val presetsFlow: Flow<List<PresetEntity>> = presetDao.observeAllPresets()
  val deviceRulesFlow: Flow<List<DeviceRuleEntity>> = ruleDao.observeAllRules()
  val userPrefsFlow: Flow<UserPreferences> = prefs.preferencesFlow

  suspend fun ensureSeeded() {
    if (presetDao.getAllPresets().isEmpty()) {
      presetDao.insertPresets(BuiltInPresets.defaults)
    }
  }

  suspend fun getAllPresets(): List<PresetEntity> {
    ensureSeeded()
    return presetDao.getAllPresets()
  }

  suspend fun getPresetById(id: Long): PresetEntity? {
    ensureSeeded()
    return presetDao.getPresetById(id)
  }

  suspend fun saveCustomPreset(
    name: String,
    bandsMb: List<Int>,
    bassBoost: Int,
    virtualizer: Int,
    volumeBoostMb: Int,
    categoryTag: String = "BALANCED",
  ): PresetEntity {
    val cleanName = name.trim().ifEmpty { "Custom Preset" }
    val entity =
      PresetEntity(
        name = cleanName,
        bandLevelsMb = normalizeBands(bandsMb),
        bassBoost = bassBoost.coerceIn(0, 1000),
        virtualizer = virtualizer.coerceIn(0, 1000),
        volumeBoostMb = volumeBoostMb.coerceIn(0, 2000),
        isBuiltIn = false,
        deviceCategoryTag = categoryTag,
        createdAt = System.currentTimeMillis(),
      )
    val insertedId = presetDao.insertPreset(entity)
    return entity.copy(id = insertedId)
  }

  suspend fun renameCustomPreset(preset: PresetEntity, newName: String) {
    if (preset.isBuiltIn) return
    val clean = newName.trim()
    if (clean.isEmpty()) return
    presetDao.updatePreset(preset.copy(name = clean))
  }

  suspend fun updateCustomPreset(preset: PresetEntity) {
    if (preset.isBuiltIn) return
    presetDao.updatePreset(preset)
  }

  suspend fun deleteCustomPreset(presetId: Long) {
    presetDao.deleteCustomPreset(presetId)
  }

  suspend fun bindDeviceToPreset(device: ConnectedAudioDevice, presetId: Long, autoApply: Boolean = true) {
    ruleDao.upsertRule(
      DeviceRuleEntity(
        deviceSignature = device.signature,
        displayName = device.displayName,
        deviceCategory = device.category.name,
        presetId = presetId,
        autoApply = autoApply,
        lastConnectedAt = System.currentTimeMillis(),
      )
    )
  }

  suspend fun updateRuleAutoApply(signature: String, autoApply: Boolean) {
    val existing = ruleDao.getRule(signature) ?: return
    ruleDao.upsertRule(existing.copy(autoApply = autoApply))
  }

  suspend fun removeDeviceRule(signature: String) {
    ruleDao.deleteRule(signature)
  }

  suspend fun resolvePresetForDevice(device: ConnectedAudioDevice): Pair<PresetEntity, Boolean>? {
    ensureSeeded()
    val allPresets = presetDao.getAllPresets()
    val rule = ruleDao.getRule(device.signature)
    if (rule != null) {
      ruleDao.upsertRule(rule.copy(lastConnectedAt = System.currentTimeMillis()))
      if (!rule.autoApply) return null
      val bound = allPresets.find { it.id == rule.presetId }
      if (bound != null) return bound to true
    }

    val lowerName = device.displayName.lowercase()
    val targetPresetName =
      when {
        lowerName.contains("wh-1000") ||
          lowerName.contains("qc") ||
          lowerName.contains("bose") ||
          lowerName.contains("sennheiser") ||
          lowerName.contains("momentum") ||
          lowerName.contains("studio") ||
          device.category == AudioDeviceCategory.BLUETOOTH_OVER_EAR -> "Over-Ear Hi-Fi"
        lowerName.contains("airpods") ||
          lowerName.contains("buds") ||
          lowerName.contains("wf-1000") ||
          lowerName.contains("ear") ||
          lowerName.contains("tws") ||
          device.category == AudioDeviceCategory.BLUETOOTH_TWS -> "TWS Crisp"
        lowerName.contains("jbl") ||
          lowerName.contains("boom") ||
          lowerName.contains("soundlink") ||
          device.category == AudioDeviceCategory.BLUETOOTH_SPEAKER -> "Electronic Club"
        device.category == AudioDeviceCategory.USB_AUDIO -> "Acoustic Warmth"
        device.category == AudioDeviceCategory.WIRED_HEADSET -> "Vocal Clarity"
        else -> "Flat"
      }

    val matched =
      allPresets.find { it.name.equals(targetPresetName, ignoreCase = true) }
        ?: allPresets.find { it.deviceCategoryTag == device.category.name }
        ?: allPresets.firstOrNull()

    return matched?.let { it to false }
  }

  suspend fun exportPresetToUri(uri: Uri, preset: EqPresetDocument): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val json = eqAdapter.toJson(preset)
        context.contentResolver.openOutputStream(uri)?.use { stream ->
          stream.write(json.toByteArray(Charsets.UTF_8))
          stream.flush()
        } ?: error("Unable to open destination file")
      }
    }

  suspend fun importPresetFromUri(uri: Uri): Result<PresetEntity> =
    withContext(Dispatchers.IO) {
      runCatching {
        val raw =
          context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
            it.readText()
          } ?: error("Unable to read selected .eq file")

        val doc = parseEqDocument(raw)
        saveCustomPreset(
          name = doc.name,
          bandsMb = doc.bandsMb,
          bassBoost = doc.bassBoost,
          virtualizer = doc.virtualizer,
          volumeBoostMb = doc.volumeBoostMb,
          categoryTag = doc.recommendedCategory,
        )
      }
    }

  internal fun parseEqDocument(raw: String): EqPresetDocument {
    val parsed =
      runCatching { eqAdapter.fromJson(raw) }.getOrNull()
        ?: error("Invalid .eq file format. Expected MyEQ JSON preset.")
    require(parsed.bandsMb.isNotEmpty()) { "Preset contains no equalizer bands." }
    return parsed.copy(bandsMb = normalizeBands(parsed.bandsMb))
  }

  suspend fun exportBackupToUri(uri: Uri): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        ensureSeeded()
        val allPresets = presetDao.getAllPresets()
        val customPresets = allPresets.filter { !it.isBuiltIn }
        val rules = ruleDao.getAllRules()
        val currentPrefs = prefs.getCurrent()

        val presetNameById = allPresets.associateBy({ it.id }, { it.name })
        val backup =
          BackupDocument(
            exportedAt = System.currentTimeMillis(),
            presets =
              customPresets.map {
                EqPresetDocument(
                  name = it.name,
                  bandsMb = it.bandLevelsMb,
                  bassBoost = it.bassBoost,
                  virtualizer = it.virtualizer,
                  volumeBoostMb = it.volumeBoostMb,
                  recommendedCategory = it.deviceCategoryTag,
                )
              },
            deviceRules =
              rules.mapNotNull { rule ->
                val pName = presetNameById[rule.presetId] ?: return@mapNotNull null
                BackupDeviceRuleDto(
                  deviceSignature = rule.deviceSignature,
                  displayName = rule.displayName,
                  deviceCategory = rule.deviceCategory,
                  presetName = pName,
                  autoApply = rule.autoApply,
                )
              },
            preferences =
              BackupPreferencesDto(
                themeMode = currentPrefs.themeMode.name,
                accentPalette = currentPrefs.accentPalette.name,
                surfaceStyle = currentPrefs.surfaceStyle.name,
                controlStyle = currentPrefs.controlStyle.name,
                autostartEnabled = currentPrefs.autostartEnabled,
                autoMatchHeadphones = currentPrefs.autoMatchHeadphones,
                githubRepoSlug = currentPrefs.githubRepoSlug,
                maxBoostCeilingMb = currentPrefs.maxBoostCeilingMb,
              ),
          )

        val json = backupAdapter.toJson(backup)
        context.contentResolver.openOutputStream(uri)?.use { stream ->
          stream.write(json.toByteArray(Charsets.UTF_8))
          stream.flush()
        } ?: error("Unable to open backup destination")
      }
    }

  suspend fun importBackupFromUri(uri: Uri): Result<Int> =
    withContext(Dispatchers.IO) {
      runCatching {
        ensureSeeded()
        val raw =
          context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
            it.readText()
          } ?: error("Unable to read backup file")
        val backup = backupAdapter.fromJson(raw) ?: error("Invalid MyEQ backup file")

        var restoredCount = 0
        for (doc in backup.presets) {
          val existing = presetDao.getPresetByName(doc.name)
          if (existing == null) {
            saveCustomPreset(
              name = doc.name,
              bandsMb = doc.bandsMb,
              bassBoost = doc.bassBoost,
              virtualizer = doc.virtualizer,
              volumeBoostMb = doc.volumeBoostMb,
              categoryTag = doc.recommendedCategory,
            )
            restoredCount++
          }
        }

        val allPresets = presetDao.getAllPresets()
        for (ruleDto in backup.deviceRules) {
          val preset = allPresets.find { it.name.equals(ruleDto.presetName, ignoreCase = true) }
          if (preset != null) {
            ruleDao.upsertRule(
              DeviceRuleEntity(
                deviceSignature = ruleDto.deviceSignature,
                displayName = ruleDto.displayName,
                deviceCategory = ruleDto.deviceCategory,
                presetId = preset.id,
                autoApply = ruleDto.autoApply,
                lastConnectedAt = System.currentTimeMillis(),
              )
            )
          }
        }

        prefs.setThemeMode(runCatching { ThemeMode.valueOf(backup.preferences.themeMode) }.getOrDefault(ThemeMode.DARK))
        prefs.setAccentPalette(runCatching { AccentPalette.valueOf(backup.preferences.accentPalette) }.getOrDefault(AccentPalette.ELECTRIC_CYAN))
        prefs.setSurfaceStyle(runCatching { SurfaceStyle.valueOf(backup.preferences.surfaceStyle) }.getOrDefault(SurfaceStyle.DEEP_SLATE))
        prefs.setControlStyle(runCatching { ControlStyle.valueOf(backup.preferences.controlStyle) }.getOrDefault(ControlStyle.CURVE_SLIDERS))
        prefs.setAutostartEnabled(backup.preferences.autostartEnabled)
        prefs.setAutoMatchHeadphones(backup.preferences.autoMatchHeadphones)
        prefs.setGithubRepoSlug(backup.preferences.githubRepoSlug)
        prefs.setMaxBoostCeilingMb(backup.preferences.maxBoostCeilingMb)

        restoredCount
      }
    }

  private fun normalizeBands(bands: List<Int>): List<Int> {
    val result = MutableList(5) { 0 }
    for (i in 0 until minOf(5, bands.size)) {
      result[i] = bands[i].coerceIn(-1500, 1500)
    }
    return result
  }
}
