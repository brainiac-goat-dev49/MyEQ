package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.EqPresetDocument
import com.example.ui.components.ConnectedDevicePill
import com.example.ui.components.EqualizerBandDeck
import com.example.ui.components.RotaryEffectDial
import com.example.ui.theme.LocalMyEqExtraColors
import com.example.ui.theme.MonoNumericTextStyle
import com.example.ui.viewmodel.MyEqUiState
import com.example.ui.viewmodel.MyEqViewModel
import kotlin.math.roundToInt

@Composable
fun EqualizerScreen(
  uiState: MyEqUiState,
  viewModel: MyEqViewModel,
  onNavigateToDevices: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val extras = LocalMyEqExtraColors.current
  val engine = uiState.engine
  var showSaveDialog by remember { mutableStateOf(false) }
  var pendingExportDoc by remember { mutableStateOf<EqPresetDocument?>(null) }

  val exportEqLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
      val doc = pendingExportDoc
      if (uri != null && doc != null) {
        viewModel.exportPresetToUri(uri, doc)
      }
      pendingExportDoc = null
    }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 640.dp).fillMaxSize(),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // Top Studio Header
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "MyEQ Studio",
              style = MaterialTheme.typography.headlineLarge,
              color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(modifier = Modifier.height(6.dp))
            ConnectedDevicePill(
              device = engine.connectedDevice,
              onClick = onNavigateToDevices,
            )
          }

          Spacer(modifier = Modifier.width(12.dp))

          // Master Bypass / Power Toggle
          Surface(
            modifier =
              Modifier.minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(18.dp))
                .clickable { viewModel.toggleMaster() }
                .testTag("master_power_toggle"),
            shape = RoundedCornerShape(18.dp),
            color =
              if (engine.masterEnabled) MaterialTheme.colorScheme.primary
              else MaterialTheme.colorScheme.surfaceVariant,
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.PowerSettingsNew,
                contentDescription = if (engine.masterEnabled) "Disable EQ" else "Enable EQ",
                tint =
                  if (engine.masterEnabled) MaterialTheme.colorScheme.onPrimary
                  else MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text = if (engine.masterEnabled) "ON" else "OFF",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color =
                  if (engine.masterEnabled) MaterialTheme.colorScheme.onPrimary
                  else MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }

      // Auto-Match Banner when Bluetooth/Headphones connect
      item {
        AnimatedVisibility(visible = engine.autoMatchBanner != null) {
          engine.autoMatchBanner?.let { notice ->
            Surface(
              modifier = Modifier.fillMaxWidth(),
              shape = RoundedCornerShape(16.dp),
              color = MaterialTheme.colorScheme.primaryContainer,
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(
                  imageVector = Icons.Rounded.GraphicEq,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                  text = notice,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurface,
                  modifier = Modifier.weight(1f),
                )
                IconButton(
                  onClick = { viewModel.dismissAutoMatchBanner() },
                  modifier = Modifier.size(48.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Dismiss notice",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }
        }
      }

      // Quick Preset Ribbon + Save / Export .eq
      item {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text =
                  if (engine.hasUnsavedChanges) "${engine.activePresetName} (Edited)"
                  else engine.activePresetName,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              OutlinedButton(
                onClick = { showSaveDialog = true },
                modifier = Modifier.testTag("save_preset_button"),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.BookmarkAdd,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Save")
              }

              OutlinedButton(
                onClick = {
                  val doc = viewModel.currentPresetDocument()
                  pendingExportDoc = doc
                  val slug =
                    doc.name
                      .lowercase()
                      .replace(Regex("[^a-z0-9]+"), "-")
                      .trim('-')
                      .ifEmpty { "my-preset" }
                  exportEqLauncher.launch("$slug.eq")
                },
                modifier = Modifier.testTag("export_eq_button"),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.FileUpload,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(".eq")
              }
            }
          }

          LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            items(uiState.presets, key = { it.id }) { preset ->
              val selected = preset.id == engine.activePresetId && !engine.hasUnsavedChanges
              Surface(
                modifier =
                  Modifier.minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { viewModel.applyPreset(preset) }
                    .testTag("quick_preset_${preset.id}"),
                shape = RoundedCornerShape(14.dp),
                color =
                  if (selected) MaterialTheme.colorScheme.primaryContainer
                  else MaterialTheme.colorScheme.surface,
                border =
                  if (selected)
                    androidx.compose.foundation.BorderStroke(
                      1.dp,
                      MaterialTheme.colorScheme.primary,
                    )
                  else null,
              ) {
                Text(
                  text = preset.name,
                  style = MaterialTheme.typography.labelLarge,
                  color =
                    if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface,
                  modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                )
              }
            }
          }
        }
      }

      // 5-Band Equalizer Studio Deck
      item {
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(24.dp),
          color = MaterialTheme.colorScheme.surface,
          tonalElevation = 2.dp,
        ) {
          Column(modifier = Modifier.padding(16.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "5-Band Equalizer",
                  style = MaterialTheme.typography.titleLarge,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text =
                    if (engine.masterEnabled) engine.dspEngineLabel
                    else "Bypassed — turn ON to apply curve",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }

              Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                TextButton(
                  onClick = { viewModel.resyncAudioEffects() },
                  modifier = Modifier.testTag("resync_dsp_button"),
                ) {
                  Text("Re-sync")
                }
                TextButton(
                  onClick = { viewModel.resetToFlat() },
                  modifier = Modifier.testTag("reset_flat_button"),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Flat")
                }
              }
            }

            Spacer(modifier = Modifier.height(14.dp))

            EqualizerBandDeck(
              bands = engine.bands,
              masterEnabled = engine.masterEnabled,
              controlStyle = uiState.prefs.controlStyle,
              onBandChanged = { idx, levelMb -> viewModel.setBandLevel(idx, levelMb) },
            )
          }
        }
      }

      // Volume Booster Card
      item {
        val ceilingMb = uiState.prefs.maxBoostCeilingMb.coerceAtLeast(600)
        val boostPct = ((engine.volumeBoostMb / 1500f) * 100f).roundToInt()
        val highGain = engine.volumeBoostMb > 900
        val boostColor =
          when {
            !engine.masterEnabled -> MaterialTheme.colorScheme.onSurfaceVariant
            engine.volumeBoostMb > 1200 -> extras.boostDanger
            else -> extras.boostAccent
          }

        Surface(
          modifier = Modifier.fillMaxWidth().testTag("volume_booster_card"),
          shape = RoundedCornerShape(24.dp),
          color = MaterialTheme.colorScheme.surface,
          tonalElevation = 2.dp,
        ) {
          Column(modifier = Modifier.padding(16.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Box(
                  modifier =
                    Modifier.size(40.dp)
                      .clip(RoundedCornerShape(12.dp))
                      .background(boostColor.copy(alpha = 0.16f)),
                  contentAlignment = Alignment.Center,
                ) {
                  Icon(
                    imageVector = Icons.Rounded.VolumeUp,
                    contentDescription = "Volume Booster",
                    tint = boostColor,
                  )
                }
                Column {
                  Text(
                    text = "Volume Booster",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  Text(
                    text = "Loudness gain beyond system limit",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }

              Text(
                text = "+$boostPct%",
                style = MaterialTheme.typography.titleLarge.merge(MonoNumericTextStyle),
                color = boostColor,
              )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Slider(
              value = engine.volumeBoostMb.toFloat(),
              onValueChange = { viewModel.setVolumeBoost(it.roundToInt()) },
              valueRange = 0f..ceilingMb.toFloat(),
              colors =
                SliderDefaults.colors(
                  thumbColor = boostColor,
                  activeTrackColor = boostColor,
                  inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
              modifier = Modifier.fillMaxWidth().testTag("volume_boost_slider"),
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              listOf(0 to "0%", 450 to "+30%", 900 to "+60%", ceilingMb to "Max").forEach {
                (gain, label) ->
                val isCurrent = kotlin.math.abs(engine.volumeBoostMb - gain) < 60
                Surface(
                  modifier =
                    Modifier.clip(RoundedCornerShape(10.dp))
                      .clickable { viewModel.setVolumeBoost(gain) }
                      .testTag("boost_step_$label"),
                  shape = RoundedCornerShape(10.dp),
                  color =
                    if (isCurrent) boostColor.copy(alpha = 0.2f)
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                ) {
                  Text(
                    text = label,
                    style = MonoNumericTextStyle,
                    color = if (isCurrent) boostColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                  )
                }
              }
            }

            if (highGain && engine.masterEnabled) {
              Spacer(modifier = Modifier.height(10.dp))
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(boostColor.copy(alpha = 0.14f))
                    .border(1.dp, boostColor.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.WarningAmber,
                  contentDescription = null,
                  tint = boostColor,
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text = "High loudness gain active — protect your hearing and speakers.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurface,
                )
              }
            }
          }
        }
      }

      // Bass Boost & Virtualizer Rotary Dials
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          RotaryEffectDial(
            title = "Bass Boost",
            valueFraction = engine.bassBoost / 1000f,
            readout = "${(engine.bassBoost / 10f).roundToInt()}%",
            accentColor = MaterialTheme.colorScheme.primary,
            enabled = engine.masterEnabled,
            onFractionChange = { viewModel.setBassBoost((it * 1000f).roundToInt()) },
            testTag = "bass_boost_dial",
            modifier = Modifier.weight(1f),
          )
          RotaryEffectDial(
            title = "Virtualizer",
            valueFraction = engine.virtualizer / 1000f,
            readout = "${(engine.virtualizer / 10f).roundToInt()}%",
            accentColor = MaterialTheme.colorScheme.secondary,
            enabled = engine.masterEnabled,
            onFractionChange = { viewModel.setVirtualizer((it * 1000f).roundToInt()) },
            testTag = "virtualizer_dial",
            modifier = Modifier.weight(1f),
          )
        }
      }

      // Bind to current headphone shortcut
      if (engine.connectedDevice.isExternal) {
        item {
          OutlinedButton(
            onClick = { viewModel.bindCurrentDeviceToActivePreset() },
            modifier = Modifier.fillMaxWidth().testTag("bind_current_device_button"),
            shape = RoundedCornerShape(16.dp),
          ) {
            Text("Always use '${engine.activePresetName}' for ${engine.connectedDevice.displayName}")
          }
        }
      }

      item { Spacer(modifier = Modifier.height(12.dp)) }
    }
  }

  if (showSaveDialog) {
    SaveCustomPresetDialog(
      defaultName =
        if (engine.hasUnsavedChanges) "${engine.activePresetName} Custom"
        else "My Studio EQ",
      onDismiss = { showSaveDialog = false },
      onSave = { name, exportEq ->
        viewModel.saveCurrentAsCustomPreset(name, engine.connectedDevice.category.name)
        showSaveDialog = false
        if (exportEq) {
          val doc = viewModel.currentPresetDocument(name)
          pendingExportDoc = doc
          val slug =
            name
              .lowercase()
              .replace(Regex("[^a-z0-9]+"), "-")
              .trim('-')
              .ifEmpty { "custom-preset" }
          exportEqLauncher.launch("$slug.eq")
        }
      },
    )
  }
}

@Composable
private fun SaveCustomPresetDialog(
  defaultName: String,
  onDismiss: () -> Unit,
  onSave: (String, Boolean) -> Unit,
) {
  var name by remember { mutableStateOf(defaultName) }
  var alsoExport by remember { mutableStateOf(true) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Save Custom Preset") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("Preset name") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("save_preset_name_input"),
        )
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .clickable { alsoExport = !alsoExport }
              .padding(vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Checkbox(checked = alsoExport, onCheckedChange = { alsoExport = it })
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = "Also export as .eq file for later import",
            style = MaterialTheme.typography.bodyMedium,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onSave(name.ifBlank { "Custom Preset" }, alsoExport) },
        modifier = Modifier.testTag("confirm_save_preset_button"),
      ) {
        Text("Save Preset")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}
