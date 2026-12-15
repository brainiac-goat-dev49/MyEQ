package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.remote.ApkDownloadState
import com.example.data.remote.GitHubUpdateService
import com.example.data.remote.UpdateCheckResult
import com.example.ui.screens.EqualizerScreen
import com.example.ui.screens.PresetsDevicesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.MonoNumericTextStyle
import com.example.ui.theme.MyEqTheme
import com.example.ui.viewmodel.MyEqViewModel

private enum class MyEqTab(
  val route: String,
  val label: String,
  val activeIcon: ImageVector,
  val inactiveIcon: ImageVector,
) {
  EQUALIZER("equalizer", "Equalizer", Icons.Rounded.Equalizer, Icons.Outlined.Equalizer),
  PRESETS("presets", "Presets", Icons.Rounded.LibraryMusic, Icons.Outlined.LibraryMusic),
  SETTINGS("settings", "Settings", Icons.Rounded.Settings, Icons.Outlined.Settings),
}

class MainActivity : ComponentActivity() {
  private var openUpdateSignal by mutableIntStateOf(0)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    if (intent?.getBooleanExtra(GitHubUpdateService.EXTRA_OPEN_UPDATE_MODAL, false) == true) {
      openUpdateSignal++
    }
    enableEdgeToEdge()
    setContent {
      MyEqApp(openUpdateSignal = openUpdateSignal)
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    if (intent.getBooleanExtra(GitHubUpdateService.EXTRA_OPEN_UPDATE_MODAL, false)) {
      openUpdateSignal++
    }
  }
}

@Composable
fun MyEqApp(
  openUpdateSignal: Int = 0,
  viewModel: MyEqViewModel = viewModel(),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val prefs = uiState.prefs
  val context = LocalContext.current
  val snackbarHostState = remember { SnackbarHostState() }

  LaunchedEffect(openUpdateSignal) {
    if (openUpdateSignal > 0) {
      viewModel.openUpdateModal()
    }
  }

  // Request POST_NOTIFICATIONS cleanly on Android 13+ so persistent quick controls appear
  val notifPermissionLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
      if (granted) {
        viewModel.onNotificationPermissionGranted()
      }
    }

  LaunchedEffect(Unit) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val granted =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED
      if (!granted) {
        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
      }
    }
  }

  LaunchedEffect(uiState.feedbackMessage) {
    val msg = uiState.feedbackMessage ?: return@LaunchedEffect
    snackbarHostState.showSnackbar(msg)
    viewModel.clearFeedbackMessage()
  }

  MyEqTheme(
    themeMode = prefs.themeMode,
    accentPalette = prefs.accentPalette,
    surfaceStyle = prefs.surfaceStyle,
  ) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: MyEqTab.EQUALIZER.route

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
      val useRail = maxWidth >= 840.dp

      Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
          if (!useRail) {
            NavigationBar(
              containerColor = MaterialTheme.colorScheme.surface,
              tonalElevation = 4.dp,
            ) {
              MyEqTab.entries.forEach { tab ->
                val selected = currentRoute == tab.route
                NavigationBarItem(
                  selected = selected,
                  onClick = {
                    navController.navigate(tab.route) {
                      popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                      launchSingleTop = true
                      restoreState = true
                    }
                  },
                  icon = {
                    Icon(
                      imageVector = if (selected) tab.activeIcon else tab.inactiveIcon,
                      contentDescription = tab.label,
                    )
                  },
                  label = { Text(tab.label) },
                  modifier = Modifier.testTag("nav_${tab.route}"),
                )
              }
            }
          }
        },
      ) { innerPadding ->
        Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
          if (useRail) {
            NavigationRail(
              modifier = Modifier.fillMaxHeight(),
              containerColor = MaterialTheme.colorScheme.surface,
            ) {
              MyEqTab.entries.forEach { tab ->
                val selected = currentRoute == tab.route
                NavigationRailItem(
                  selected = selected,
                  onClick = {
                    navController.navigate(tab.route) {
                      popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                      launchSingleTop = true
                      restoreState = true
                    }
                  },
                  icon = {
                    Icon(
                      imageVector = if (selected) tab.activeIcon else tab.inactiveIcon,
                      contentDescription = tab.label,
                    )
                  },
                  label = { Text(tab.label) },
                  modifier = Modifier.testTag("rail_${tab.route}"),
                )
              }
            }
          }

          NavHost(
            navController = navController,
            startDestination = MyEqTab.EQUALIZER.route,
            modifier = Modifier.weight(1f).fillMaxHeight(),
          ) {
            composable(MyEqTab.EQUALIZER.route) {
              EqualizerScreen(
                uiState = uiState,
                viewModel = viewModel,
                onNavigateToDevices = {
                  navController.navigate(MyEqTab.PRESETS.route) {
                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                  }
                },
              )
            }
            composable(MyEqTab.PRESETS.route) {
              PresetsDevicesScreen(
                uiState = uiState,
                viewModel = viewModel,
              )
            }
            composable(MyEqTab.SETTINGS.route) {
              SettingsScreen(
                uiState = uiState,
                viewModel = viewModel,
              )
            }
          }
        }
      }

      val updateResult = uiState.updateCheck
      if (uiState.showUpdateModal && updateResult is UpdateCheckResult.UpdateAvailable) {
        UpdateAvailableModal(
          update = updateResult,
          downloadState = uiState.apkDownload,
          onUpdateNow = {
            val asset = updateResult.apkAsset
            if (asset != null) {
              viewModel.downloadAndInstallApk(asset.downloadUrl, asset.name)
            } else {
              viewModel.openReleaseInBrowser(updateResult.releasePageUrl)
            }
          },
          onRetryInstall = { viewModel.retryInstallReadyApk() },
          onLater = { viewModel.dismissUpdateModalForLater() },
          onSkipVersion = { viewModel.skipUpdateVersion(updateResult.latestTag) },
        )
      }
    }
  }
}

@Composable
private fun UpdateAvailableModal(
  update: UpdateCheckResult.UpdateAvailable,
  downloadState: ApkDownloadState,
  onUpdateNow: () -> Unit,
  onRetryInstall: () -> Unit,
  onLater: () -> Unit,
  onSkipVersion: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onLater,
    icon = {
      Icon(
        imageVector = Icons.Rounded.SystemUpdate,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
      )
    },
    title = {
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
          text = "Update Available",
          style = MaterialTheme.typography.titleLarge,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Surface(
          shape = RoundedCornerShape(50),
          color = MaterialTheme.colorScheme.primaryContainer,
        ) {
          Text(
            text = "v${update.currentVersion}  →  ${update.latestTag}",
            style = MonoNumericTextStyle.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
          )
        }
      }
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = update.title,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Surface(
          modifier = Modifier.fillMaxWidth().heightIn(min = 80.dp, max = 210.dp),
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        ) {
          Column(
            modifier = Modifier.padding(12.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = "Release Notes",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.primary,
            )
            Text(
              text = update.releaseNotes,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }

        when (downloadState) {
          is ApkDownloadState.Downloading -> {
            LinearProgressIndicator(
              progress = { downloadState.progressPercent / 100f },
              modifier = Modifier.fillMaxWidth(),
            )
            Text(
              text = "Downloading update... ${downloadState.progressPercent}%",
              style = MonoNumericTextStyle,
              color = MaterialTheme.colorScheme.primary,
            )
          }
          is ApkDownloadState.ReadyToInstall -> {
            Text(
              text = "Download complete — tap Install to continue.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.primary,
            )
          }
          is ApkDownloadState.Error -> {
            Text(
              text = downloadState.message,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.error,
            )
          }
          ApkDownloadState.Idle -> Unit
        }
      }
    },
    confirmButton = {
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        when (downloadState) {
          is ApkDownloadState.ReadyToInstall -> {
            Button(
              onClick = onRetryInstall,
              modifier = Modifier.fillMaxWidth().testTag("modal_install_ready_button"),
            ) {
              Text("Install Update")
            }
          }
          is ApkDownloadState.Downloading -> {
            Button(
              onClick = {},
              enabled = false,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text("Downloading...")
            }
          }
          else -> {
            Button(
              onClick = onUpdateNow,
              modifier = Modifier.fillMaxWidth().testTag("modal_update_now_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Download,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(if (update.apkAsset != null) "Update Now" else "Download Release")
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          TextButton(
            onClick = onSkipVersion,
            modifier = Modifier.testTag("modal_skip_update_button"),
          ) {
            Text("Skip Version")
          }
          TextButton(
            onClick = onLater,
            modifier = Modifier.testTag("modal_later_update_button"),
          ) {
            Text("Later")
          }
        }
      }
    },
  )
}
