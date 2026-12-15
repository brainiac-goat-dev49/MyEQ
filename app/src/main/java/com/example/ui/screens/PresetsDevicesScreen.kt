package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.local.PresetEntity
import com.example.data.model.AudioDeviceCategory
import com.example.data.model.ConnectedAudioDevice
import com.example.data.model.EqPresetDocument
import com.example.ui.components.PresetMiniSparkline
import com.example.ui.theme.MonoNumericTextStyle
import com.example.ui.viewmodel.MyEqUiState
import com.example.ui.viewmodel.MyEqViewModel
import kotlin.math.roundToInt

@Composable
fun PresetsDevicesScreen(
  uiState: MyEqUiState,
  viewModel: MyEqViewModel,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  var pendingExportDoc by remember { mutableStateOf<EqPresetDocument?>(null) }
  var showNewPresetDialog by remember { mutableStateOf(false) }
  var renamingPreset by remember { mutableStateOf<PresetEntity?>(null) }
  var bindingDevice by remember { mutableStateOf<ConnectedAudioDevice?>(null) }

  val hasBtPermission =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  var btGranted by remember(hasBtPermission) { mutableStateOf(hasBtPermission) }

  val btPermissionLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
      btGranted = granted
      viewModel.refreshAudioDevices()
    }

  val importEqLauncher =
    rememberLauncherForActivityResult(contract = ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        viewModel.importPresetFromUri(uri)
      }
    }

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

  val customPresets = remember(uiState.presets) { uiState.presets.filter { !it.isBuiltIn } }
  val builtInPresets = remember(uiState.presets) { uiState.presets.filter { it.isBuiltIn } }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 640.dp).fillMaxSize(),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // Header + Import / New Preset Actions
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Presets & Devices",
              style = MaterialTheme.typography.headlineLarge,
              color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
              text = "Import .eq files or map presets to headphones",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Button(
            onClick = { importEqLauncher.launch(arrayOf("*/*")) },
            modifier = Modifier.weight(1f).testTag("import_eq_button"),
            shape = RoundedCornerShape(14.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.FileDownload,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Import .eq")
          }

          OutlinedButton(
            onClick = { showNewPresetDialog = true },
            modifier = Modifier.weight(1f).testTag("create_preset_button"),
            shape = RoundedCornerShape(14.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Add,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("New Preset")
          }
        }
      }

      // Connected Audio Outputs & Headphone Auto-Match Section
      item {
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(22.dp),
          color = MaterialTheme.colorScheme.surface,
          tonalElevation = 2.dp,
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "Detected Audio Devices",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
              )
              IconButton(
                onClick = { viewModel.refreshAudioDevices() },
                modifier = Modifier.size(48.dp).testTag("refresh_devices_button"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Refresh,
                  contentDescription = "Scan audio devices",
                )
              }
            }

            if (!btGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
              OutlinedButton(
                onClick = { btPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT) },
                modifier = Modifier.fillMaxWidth().testTag("grant_bluetooth_button"),
                shape = RoundedCornerShape(12.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.BluetoothAudio,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Allow Bluetooth Connect for full headset names")
              }
            }

            val outputs =
              uiState.connectedOutputs.ifEmpty { listOf(uiState.engine.connectedDevice) }

            outputs.forEach { device ->
              val rule = uiState.deviceRules.find { it.deviceSignature == device.signature }
              val boundPreset =
                rule?.let { r -> uiState.presets.find { it.id == r.presetId } }
              val isPrimary = device.signature == uiState.engine.connectedDevice.signature

              Surface(
                modifier =
                  Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { bindingDevice = device }
                    .testTag("device_row_${device.signature}"),
                shape = RoundedCornerShape(14.dp),
                color =
                  if (isPrimary) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                  else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Icon(
                    imageVector = deviceIcon(device.category),
                    contentDescription = device.category.label,
                    tint =
                      if (isPrimary) MaterialTheme.colorScheme.primary
                      else MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  Spacer(modifier = Modifier.width(12.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = device.displayName,
                      style = MaterialTheme.typography.titleMedium,
                      color = MaterialTheme.colorScheme.onSurface,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text =
                        boundPreset?.let { "Pinned: ${it.name}" }
                          ?: "${device.category.label} · Auto-match",
                      style = MaterialTheme.typography.bodyMedium,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  TextButton(onClick = { bindingDevice = device }) {
                    Text(if (boundPreset != null) "Change" else "Assign")
                  }
                }
              }
            }

            // Saved Device Rules
            if (uiState.deviceRules.isNotEmpty()) {
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = "Saved Headphone Profiles",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              uiState.deviceRules.forEach { rule ->
                val presetName =
                  uiState.presets.find { it.id == rule.presetId }?.name ?: "Custom"
                Row(
                  modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = rule.displayName,
                      style = MaterialTheme.typography.bodyLarge,
                      color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                      text = "Auto-apply: $presetName",
                      style = MaterialTheme.typography.bodyMedium,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  Switch(
                    checked = rule.autoApply,
                    onCheckedChange = {
                      viewModel.toggleDeviceRuleAutoApply(rule.deviceSignature, it)
                    },
                  )
                  IconButton(
                    onClick = { viewModel.removeDeviceRule(rule.deviceSignature) },
                    modifier = Modifier.size(48.dp),
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.DeleteOutline,
                      contentDescription = "Remove rule",
                      tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
            }
          }
        }
      }

      // Custom Presets Section
      item {
        Text(
          text = "Your Custom Presets (${customPresets.size})",
          style = MaterialTheme.typography.titleLarge,
          color = MaterialTheme.colorScheme.onBackground,
        )
      }

      if (customPresets.isEmpty()) {
        item {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
          ) {
            Column(
              modifier = Modifier.padding(20.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Text(
                text = "No custom presets saved yet",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = "Tap 'New Preset' to save your curve or 'Import .eq' to load a file.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      } else {
        items(customPresets, key = { "custom_${it.id}" }) { preset ->
          PresetLibraryCard(
            preset = preset,
            isActive = preset.id == uiState.engine.activePresetId,
            onApply = { viewModel.applyPreset(preset) },
            onExport = {
              val doc =
                EqPresetDocument(
                  name = preset.name,
                  bandsMb = preset.bandLevelsMb,
                  bassBoost = preset.bassBoost,
                  virtualizer = preset.virtualizer,
                  volumeBoostMb = preset.volumeBoostMb,
                  recommendedCategory = preset.deviceCategoryTag,
                )
              pendingExportDoc = doc
              val slug =
                preset.name
                  .lowercase()
                  .replace(Regex("[^a-z0-9]+"), "-")
                  .trim('-')
                  .ifEmpty { "preset" }
              exportEqLauncher.launch("$slug.eq")
            },
            onDuplicate = { viewModel.duplicatePreset(preset) },
            onRename = { renamingPreset = preset },
            onDelete = { viewModel.deleteCustomPreset(preset.id) },
          )
        }
      }

      // Built-in Presets Section
      item {
        Text(
          text = "Built-in & Headphone Profiles",
          style = MaterialTheme.typography.titleLarge,
          color = MaterialTheme.colorScheme.onBackground,
        )
      }

      items(builtInPresets, key = { "builtin_${it.id}" }) { preset ->
        PresetLibraryCard(
          preset = preset,
          isActive = preset.id == uiState.engine.activePresetId,
          onApply = { viewModel.applyPreset(preset) },
          onExport = {
            val doc =
              EqPresetDocument(
                name = preset.name,
                bandsMb = preset.bandLevelsMb,
                bassBoost = preset.bassBoost,
                virtualizer = preset.virtualizer,
                volumeBoostMb = preset.volumeBoostMb,
                recommendedCategory = preset.deviceCategoryTag,
              )
            pendingExportDoc = doc
            val slug =
              preset.name
                .lowercase()
                .replace(Regex("[^a-z0-9]+"), "-")
                .trim('-')
                .ifEmpty { "preset" }
            exportEqLauncher.launch("$slug.eq")
          },
          onDuplicate = { viewModel.duplicatePreset(preset) },
          onRename = null,
          onDelete = null,
        )
      }

      item { Spacer(modifier = Modifier.height(12.dp)) }
    }
  }

  if (showNewPresetDialog) {
    var name by remember { mutableStateOf("My Custom EQ") }
    AlertDialog(
      onDismissRequest = { showNewPresetDialog = false },
      title = { Text("Create Custom Preset") },
      text = {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("Preset name") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("new_preset_name_field"),
        )
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.saveCurrentAsCustomPreset(
              name = name.ifBlank { "My Custom EQ" },
              categoryTag = uiState.engine.connectedDevice.category.name,
            )
            showNewPresetDialog = false
          }
        ) {
          Text("Create from Current EQ")
        }
      },
      dismissButton = {
        TextButton(onClick = { showNewPresetDialog = false }) { Text("Cancel") }
      },
    )
  }

  renamingPreset?.let { target ->
    var newName by remember(target.id) { mutableStateOf(target.name) }
    AlertDialog(
      onDismissRequest = { renamingPreset = null },
      title = { Text("Rename Preset") },
      text = {
        OutlinedTextField(
          value = newName,
          onValueChange = { newName = it },
          label = { Text("New name") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.renameCustomPreset(target, newName)
            renamingPreset = null
          }
        ) {
          Text("Save")
        }
      },
      dismissButton = {
        TextButton(onClick = { renamingPreset = null }) { Text("Cancel") }
      },
    )
  }

  bindingDevice?.let { device ->
    AlertDialog(
      onDismissRequest = { bindingDevice = null },
      title = { Text("Assign Preset to ${device.displayName}") },
      text = {
        LazyColumn(
          modifier = Modifier.height(280.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          items(uiState.presets, key = { "bind_${it.id}" }) { preset ->
            Surface(
              modifier =
                Modifier.fillMaxWidth()
                  .clip(RoundedCornerShape(12.dp))
                  .clickable {
                    viewModel.bindDeviceToPreset(device, preset.id)
                    if (device.signature == uiState.engine.connectedDevice.signature) {
                      viewModel.applyPreset(preset)
                    }
                    bindingDevice = null
                  },
              shape = RoundedCornerShape(12.dp),
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
            ) {
              Row(
                modifier = Modifier.padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = preset.name,
                  style = MaterialTheme.typography.bodyLarge,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                PresetMiniSparkline(
                  bandsMb = preset.bandLevelsMb,
                  color = MaterialTheme.colorScheme.primary,
                )
              }
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { bindingDevice = null }) { Text("Close") }
      },
    )
  }
}

@Composable
private fun PresetLibraryCard(
  preset: PresetEntity,
  isActive: Boolean,
  onApply: () -> Unit,
  onExport: () -> Unit,
  onDuplicate: () -> Unit,
  onRename: (() -> Unit)?,
  onDelete: (() -> Unit)?,
) {
  var menuOpen by remember { mutableStateOf(false) }
  val boostPct = ((preset.volumeBoostMb / 1500f) * 100f).roundToInt()
  val bassPct = (preset.bassBoost / 10f).roundToInt()

  Surface(
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(18.dp))
        .clickable(onClick = onApply)
        .testTag("preset_card_${preset.id}"),
    shape = RoundedCornerShape(18.dp),
    color =
      if (isActive) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
      else MaterialTheme.colorScheme.surface,
    border =
      if (isActive)
        androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
      else null,
    tonalElevation = 2.dp,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      PresetMiniSparkline(
        bandsMb = preset.bandLevelsMb,
        color =
          if (isActive) MaterialTheme.colorScheme.primary
          else MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(modifier = Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = preset.name,
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
          color =
            if (isActive) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "Bass $bassPct%  •  Boost +$boostPct%",
          style = MonoNumericTextStyle,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      IconButton(
        onClick = onExport,
        modifier = Modifier.size(48.dp).testTag("export_preset_${preset.id}"),
      ) {
        Icon(
          imageVector = Icons.Rounded.FileUpload,
          contentDescription = "Export ${preset.name}.eq",
          tint = MaterialTheme.colorScheme.primary,
        )
      }

      Box {
        IconButton(
          onClick = { menuOpen = true },
          modifier = Modifier.size(48.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.MoreVert,
            contentDescription = "More actions",
          )
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
          DropdownMenuItem(
            text = { Text("Duplicate") },
            leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
            onClick = {
              menuOpen = false
              onDuplicate()
            },
          )
          if (onRename != null) {
            DropdownMenuItem(
              text = { Text("Rename") },
              leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
              onClick = {
                menuOpen = false
                onRename()
              },
            )
          }
          if (onDelete != null) {
            DropdownMenuItem(
              text = { Text("Delete") },
              leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null) },
              onClick = {
                menuOpen = false
                onDelete()
              },
            )
          }
        }
      }
    }
  }
}

private fun deviceIcon(category: AudioDeviceCategory) =
  when (category) {
    AudioDeviceCategory.BLUETOOTH_TWS,
    AudioDeviceCategory.BLUETOOTH_OVER_EAR,
    AudioDeviceCategory.BLUETOOTH_SPEAKER -> Icons.Rounded.BluetoothAudio
    AudioDeviceCategory.WIRED_HEADSET -> Icons.Rounded.Headphones
    AudioDeviceCategory.USB_AUDIO -> Icons.Rounded.Usb
    AudioDeviceCategory.SPEAKER -> Icons.Rounded.Speaker
  }
