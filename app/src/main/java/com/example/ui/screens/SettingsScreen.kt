package com.example.ui.screens

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.BuildConfig
import com.example.data.model.AccentPalette
import com.example.data.model.ControlStyle
import com.example.data.model.SurfaceStyle
import com.example.data.model.ThemeMode
import com.example.data.remote.ApkDownloadState
import com.example.data.remote.UpdateCheckResult
import com.example.quickaccess.MyEqWidgetProvider
import com.example.ui.theme.AmberSecondaryDark
import com.example.ui.theme.CrimsonPrimaryDark
import com.example.ui.theme.CyanPrimaryDark
import com.example.ui.theme.EmeraldPrimaryDark
import com.example.ui.theme.MonoNumericTextStyle
import com.example.ui.theme.VioletPrimaryDark
import com.example.ui.viewmodel.MyEqUiState
import com.example.ui.viewmodel.MyEqViewModel
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
  uiState: MyEqUiState,
  viewModel: MyEqViewModel,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val prefs = uiState.prefs

  var showUninstallModal by remember { mutableStateOf(false) }
  var uninstallAfterBackup by remember { mutableStateOf(false) }

  val notifGrantedInit =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  var notifGranted by remember(notifGrantedInit) { mutableStateOf(notifGrantedInit) }

  val powerManager = remember { context.getSystemService(Context.POWER_SERVICE) as PowerManager }
  var ignoringBatteryOpt by remember {
    mutableStateOf(powerManager.isIgnoringBatteryOptimizations(context.packageName))
  }
  val lifecycleOwner = LocalLifecycleOwner.current
  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        ignoringBatteryOpt = powerManager.isIgnoringBatteryOptimizations(context.packageName)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          notifGranted =
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
              PackageManager.PERMISSION_GRANTED
        }
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  val notifLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
      notifGranted = granted
    }

  val backupExportLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
      if (uri != null) {
        viewModel.exportBackupToUri(uri, launchUninstallAfter = uninstallAfterBackup)
      }
      uninstallAfterBackup = false
    }

  val backupRestoreLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
      if (uri != null) {
        viewModel.importBackupFromUri(uri)
      }
    }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 640.dp).fillMaxSize(),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      item {
        Column {
          Text(
            text = "Settings",
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground,
          )
          Text(
            text = "Customize design, audio engine, updates, and app data",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      // 1. Appearance & Design Studio
      item {
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(22.dp),
          color = MaterialTheme.colorScheme.surface,
          tonalElevation = 2.dp,
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Palette,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
              )
              Text(
                text = "Appearance & Design Studio",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }

            // Theme Mode
            Text(
              text = "Theme Mode",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              ThemeMode.entries.forEach { mode ->
                val selected = prefs.themeMode == mode
                Surface(
                  modifier =
                    Modifier.weight(1f)
                      .clip(RoundedCornerShape(12.dp))
                      .clickable { viewModel.setThemeMode(mode) }
                      .testTag("theme_mode_${mode.name}"),
                  shape = RoundedCornerShape(12.dp),
                  color =
                    if (selected) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                ) {
                  Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                  ) {
                    Text(
                      text = mode.label,
                      style = MaterialTheme.typography.labelLarge,
                      color =
                        if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface,
                    )
                  }
                }
              }
            }

            // Accent Color Palette
            Text(
              text = "Accent Color",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              AccentPalette.entries.forEach { palette ->
                val selected = prefs.accentPalette == palette
                val swatchColor = previewAccentColor(palette, MaterialTheme.colorScheme.primary)
                Surface(
                  modifier =
                    Modifier.clip(RoundedCornerShape(14.dp))
                      .clickable { viewModel.setAccentPalette(palette) }
                      .testTag("accent_${palette.name}"),
                  shape = RoundedCornerShape(14.dp),
                  color =
                    if (selected) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                  border =
                    if (selected)
                      androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                    else null,
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Box(
                      modifier =
                        Modifier.size(16.dp)
                          .clip(CircleShape)
                          .background(swatchColor),
                      contentAlignment = Alignment.Center,
                    ) {
                      if (selected) {
                        Icon(
                          imageVector = Icons.Rounded.Check,
                          contentDescription = null,
                          tint = Color.Black,
                          modifier = Modifier.size(11.dp),
                        )
                      }
                    }
                    Text(
                      text = palette.label,
                      style = MaterialTheme.typography.labelLarge,
                      color = MaterialTheme.colorScheme.onSurface,
                    )
                  }
                }
              }
            }

            // Surface Contrast
            Text(
              text = "Dark Surface Style",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              listOf(SurfaceStyle.DEEP_SLATE, SurfaceStyle.OLED_BLACK).forEach { style ->
                val selected = prefs.surfaceStyle == style
                Surface(
                  modifier =
                    Modifier.weight(1f)
                      .clip(RoundedCornerShape(12.dp))
                      .clickable { viewModel.setSurfaceStyle(style) }
                      .testTag("surface_${style.name}"),
                  shape = RoundedCornerShape(12.dp),
                  color =
                    if (selected) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                ) {
                  Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                  ) {
                    Text(
                      text = style.label,
                      style = MaterialTheme.typography.labelLarge,
                      color =
                        if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface,
                    )
                  }
                }
              }
            }

            // Equalizer Control Style
            Text(
              text = "Equalizer Fader Style",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              ControlStyle.entries.forEach { style ->
                val selected = prefs.controlStyle == style
                Surface(
                  modifier =
                    Modifier.weight(1f)
                      .clip(RoundedCornerShape(12.dp))
                      .clickable { viewModel.setControlStyle(style) }
                      .testTag("control_${style.name}"),
                  shape = RoundedCornerShape(12.dp),
                  color =
                    if (selected) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                ) {
                  Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                  ) {
                    Text(
                      text = style.label,
                      style = MaterialTheme.typography.labelLarge,
                      color =
                        if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface,
                    )
                  }
                }
              }
            }
          }
        }
      }

      // 2. Audio Engine & Quick Access
      item {
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(22.dp),
          color = MaterialTheme.colorScheme.surface,
          tonalElevation = 2.dp,
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Text(
              text = "Audio Engine & Automation",
              style = MaterialTheme.typography.titleLarge,
              color = MaterialTheme.colorScheme.onSurface,
            )

            SettingSwitchRow(
              title = "Autostart Audio Engine",
              subtitle = "Start equalizer automatically on boot and playback",
              checked = prefs.autostartEnabled,
              onCheckedChange = { viewModel.setAutostartEnabled(it) },
              testTag = "autostart_switch",
            )

            SettingSwitchRow(
              title = "Auto-Match Headphones",
              subtitle = "Apply best preset instantly when Bluetooth or wired audio connects",
              checked = prefs.autoMatchHeadphones,
              onCheckedChange = { viewModel.setAutoMatchHeadphones(it) },
              testTag = "automatch_switch",
            )

            Column {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = "Max Safe Boost Ceiling",
                  style = MaterialTheme.typography.bodyLarge,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text = "+${((prefs.maxBoostCeilingMb / 1500f) * 100f).roundToInt()}%",
                  style = MonoNumericTextStyle,
                  color = MaterialTheme.colorScheme.primary,
                )
              }
              Slider(
                value = prefs.maxBoostCeilingMb.toFloat(),
                onValueChange = { viewModel.setMaxBoostCeilingMb(it.roundToInt()) },
                valueRange = 600f..2000f,
                modifier = Modifier.fillMaxWidth(),
              )
            }

            // Quick Access & Notification Shortcuts Card
            Surface(
              modifier = Modifier.fillMaxWidth(),
              shape = RoundedCornerShape(16.dp),
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            ) {
              Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Widgets,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                  Text(
                    text = "Quick Access Shortcuts",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                }
                Text(
                  text =
                    "Edit your notification Quick Settings panel to add the 'MyEQ' tile, or add the MyEQ widget to your home screen.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val widgetManager = AppWidgetManager.getInstance(context)
                    if (widgetManager.isRequestPinAppWidgetSupported) {
                      OutlinedButton(
                        onClick = {
                          widgetManager.requestPinAppWidget(
                            ComponentName(context, MyEqWidgetProvider::class.java),
                            null,
                            null,
                          )
                        },
                        modifier = Modifier.testTag("pin_widget_button"),
                      ) {
                        Text("Pin Widget")
                      }
                    }
                  }
                  if (!notifGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    OutlinedButton(
                      onClick = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                      modifier = Modifier.testTag("grant_notifications_button"),
                    ) {
                      Icon(
                        imageVector = Icons.Rounded.NotificationsActive,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                      )
                      Spacer(modifier = Modifier.width(6.dp))
                      Text("Enable Notification")
                    }
                  }
                }
              }
            }

            // Battery Optimization (Optional for OEM devices)
            Surface(
              modifier = Modifier.fillMaxWidth(),
              shape = RoundedCornerShape(16.dp),
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            ) {
              Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.BatteryChargingFull,
                    contentDescription = null,
                    tint =
                      if (ignoringBatteryOpt) MaterialTheme.colorScheme.primary
                      else MaterialTheme.colorScheme.secondary,
                  )
                  Text(
                    text =
                      if (ignoringBatteryOpt) "Battery: Unrestricted"
                      else "Battery: Optimized (Recommended: Unrestricted)",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                }
                Text(
                  text =
                    "MyEQ does not need Accessibility or Display Over Other Apps. Setting battery usage to Unrestricted prevents OEM phones from pausing EQ in the background.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                  onClick = {
                    val intent =
                      Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                      }
                    runCatching { context.startActivity(intent) }.onFailure {
                      context.startActivity(
                        Intent(
                          Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                          Uri.parse("package:${context.packageName}"),
                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                      )
                    }
                  },
                  modifier = Modifier.testTag("battery_optimization_button"),
                ) {
                  Text(
                    if (ignoringBatteryOpt) "Review Battery Settings"
                    else "Open Battery Optimization"
                  )
                }
              }
            }
          }
        }
      }

      // 3. Public Repo & In-App Updates
      item {
        Surface(
          modifier = Modifier.fillMaxWidth().testTag("updates_section_card"),
          shape = RoundedCornerShape(22.dp),
          color = MaterialTheme.colorScheme.surface,
          tonalElevation = 2.dp,
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.SystemUpdate,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
              )
              Column {
                Text(
                  text = "App Updates",
                  style = MaterialTheme.typography.titleLarge,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text = "Installed: v${BuildConfig.VERSION_NAME}  •  Auto-checks GitHub Releases",
                  style = MonoNumericTextStyle,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }

            Button(
              onClick = { viewModel.checkForUpdates(userInitiated = true) },
              enabled = uiState.updateCheck !is UpdateCheckResult.Checking,
              modifier = Modifier.fillMaxWidth().testTag("check_updates_button"),
              shape = RoundedCornerShape(14.dp),
            ) {
              if (uiState.updateCheck is UpdateCheckResult.Checking) {
                CircularProgressIndicator(
                  modifier = Modifier.size(18.dp),
                  strokeWidth = 2.dp,
                  color = MaterialTheme.colorScheme.onPrimary,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Checking for Updates...")
              } else {
                Text("Check for Updates")
              }
            }

            when (val result = uiState.updateCheck) {
              is UpdateCheckResult.UpToDate -> {
                Text(
                  text = "You're up to date (v${result.currentVersion} / ${result.latestTag}).",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.primary,
                )
              }
              is UpdateCheckResult.Error -> {
                Text(
                  text = result.message,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.error,
                )
              }
              is UpdateCheckResult.UpdateAvailable -> {
                Surface(
                  modifier = Modifier.fillMaxWidth(),
                  shape = RoundedCornerShape(16.dp),
                  color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                ) {
                  Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Text(
                      text = "Update available: ${result.title} (${result.latestTag})",
                      style = MaterialTheme.typography.titleMedium,
                      color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                      text = result.releaseNotes,
                      style = MaterialTheme.typography.bodyMedium,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 4,
                    )

                    when (val dl = uiState.apkDownload) {
                      is ApkDownloadState.Downloading -> {
                        LinearProgressIndicator(
                          progress = { dl.progressPercent / 100f },
                          modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                          text = "Downloading APK... ${dl.progressPercent}%",
                          style = MonoNumericTextStyle,
                        )
                      }
                      is ApkDownloadState.ReadyToInstall -> {
                        Button(
                          onClick = { viewModel.retryInstallReadyApk() },
                          modifier = Modifier.fillMaxWidth(),
                        ) {
                          Text("Install Downloaded APK")
                        }
                      }
                      is ApkDownloadState.Error -> {
                        Text(
                          text = dl.message,
                          style = MaterialTheme.typography.bodyMedium,
                          color = MaterialTheme.colorScheme.error,
                        )
                      }
                      ApkDownloadState.Idle -> Unit
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                      result.apkAsset?.let { asset ->
                        Button(
                          onClick = {
                            viewModel.downloadAndInstallApk(asset.downloadUrl, asset.name)
                          },
                          modifier = Modifier.weight(1f).testTag("install_update_apk_button"),
                        ) {
                          Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                          )
                          Spacer(modifier = Modifier.width(6.dp))
                          Text("Update Now")
                        }
                      }
                      OutlinedButton(
                        onClick = { viewModel.openUpdateModal() },
                        modifier = Modifier.weight(1f).testTag("open_release_notes_button"),
                      ) {
                        Text("Release Notes")
                      }
                    }
                  }
                }
              }
              else -> Unit
            }
          }
        }
      }

      // 4. Backup & Uninstall MyEQ
      item {
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(22.dp),
          color = MaterialTheme.colorScheme.surface,
          tonalElevation = 2.dp,
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Text(
              text = "Backup & App Management",
              style = MaterialTheme.typography.titleLarge,
              color = MaterialTheme.colorScheme.onSurface,
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              OutlinedButton(
                onClick = {
                  uninstallAfterBackup = false
                  backupExportLauncher.launch("myeq-backup.json")
                },
                modifier = Modifier.weight(1f).testTag("export_backup_button"),
                shape = RoundedCornerShape(14.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Backup,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Backup")
              }

              OutlinedButton(
                onClick = { backupRestoreLauncher.launch(arrayOf("application/json", "*/*")) },
                modifier = Modifier.weight(1f).testTag("restore_backup_button"),
                shape = RoundedCornerShape(14.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Restore,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Restore")
              }
            }

            Button(
              onClick = { showUninstallModal = true },
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.16f),
                  contentColor = MaterialTheme.colorScheme.error,
                ),
              modifier = Modifier.fillMaxWidth().testTag("uninstall_app_button"),
              shape = RoundedCornerShape(14.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.DeleteForever,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text("Uninstall MyEQ")
            }
          }
        }
      }

      // 5. Developer & Brand Attribution
      item {
        Surface(
          modifier = Modifier.fillMaxWidth().testTag("developer_brand_card"),
          shape = RoundedCornerShape(22.dp),
          color = MaterialTheme.colorScheme.surface,
          tonalElevation = 2.dp,
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Code,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
              )
              Text(
                text = "Developer & Brand",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }

            Surface(
              modifier =
                Modifier.fillMaxWidth()
                  .clip(RoundedCornerShape(14.dp))
                  .clickable {
                    runCatching {
                      context.startActivity(
                        Intent(
                          Intent.ACTION_VIEW,
                          Uri.parse("https://brainiac-goat-dev.vercel.app"),
                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                      )
                    }
                  }
                  .testTag("developer_website_row"),
              shape = RoundedCornerShape(14.dp),
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            ) {
              Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = "Brainiac-Goat-Dev",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  Text(
                    text = "https://brainiac-goat-dev.vercel.app",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                  )
                }
                Icon(
                  imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                  contentDescription = "Open developer website",
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(18.dp),
                )
              }
            }

            Surface(
              modifier = Modifier.fillMaxWidth().testTag("brand_attribution_row"),
              shape = RoundedCornerShape(14.dp),
              color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
            ) {
              Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Verified,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(20.dp),
                )
                Column {
                  Text(
                    text = "A product of Plug-and-Play",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  Text(
                    text = "${BuildConfig.APPLICATION_ID}  •  v${BuildConfig.VERSION_NAME}",
                    style = MonoNumericTextStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }
        }
      }

      item { Spacer(modifier = Modifier.height(16.dp)) }
    }
  }

  if (showUninstallModal) {
    AlertDialog(
      onDismissRequest = { showUninstallModal = false },
      title = {
        Text(
          text = "Keep App Data Before Uninstalling?",
          style = MaterialTheme.typography.titleLarge,
        )
      },
      text = {
        Text(
          text =
            "Before Android uninstalls MyEQ, would you like to keep your custom presets, headphone profiles, and theme settings by saving a backup file?",
          style = MaterialTheme.typography.bodyLarge,
        )
      },
      confirmButton = {
        Column(
          modifier = Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Button(
            onClick = {
              showUninstallModal = false
              uninstallAfterBackup = true
              backupExportLauncher.launch("myeq-backup.json")
            },
            modifier = Modifier.fillMaxWidth().testTag("uninstall_keep_data_button"),
          ) {
            Text("Keep Data (Save Backup & Uninstall)")
          }
          OutlinedButton(
            onClick = {
              showUninstallModal = false
              viewModel.launchSystemUninstall()
            },
            colors =
              ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.fillMaxWidth().testTag("uninstall_clear_data_button"),
          ) {
            Text("Uninstall & Delete App Data")
          }
          TextButton(
            onClick = { showUninstallModal = false },
            modifier = Modifier.align(Alignment.End),
          ) {
            Text("Cancel")
          }
        }
      },
    )
  }
}

@Composable
private fun SettingSwitchRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  testTag: String,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .clickable { onCheckedChange(!checked) }
        .padding(vertical = 4.dp)
        .testTag(testTag),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Spacer(modifier = Modifier.width(12.dp))
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}

private fun previewAccentColor(palette: AccentPalette, fallback: Color): Color =
  when (palette) {
    AccentPalette.ELECTRIC_CYAN -> CyanPrimaryDark
    AccentPalette.AMBER_STUDIO -> AmberSecondaryDark
    AccentPalette.EMERALD_PULSE -> EmeraldPrimaryDark
    AccentPalette.CRIMSON_SYNTH -> CrimsonPrimaryDark
    AccentPalette.VIOLET_WAVE -> VioletPrimaryDark
    AccentPalette.DYNAMIC_YOU -> fallback
  }
