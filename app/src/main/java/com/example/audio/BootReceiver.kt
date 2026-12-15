package com.example.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.local.PreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val action = intent.action ?: return
    if (
      action == Intent.ACTION_BOOT_COMPLETED ||
        action == Intent.ACTION_MY_PACKAGE_REPLACED
    ) {
      val pendingResult = goAsync()
      CoroutineScope(Dispatchers.IO).launch {
        runCatching {
          val prefs = PreferencesRepository(context).getCurrent()
          if (prefs.autostartEnabled && prefs.masterEnabled) {
            AudioEngineController.getInstance(context).startForegroundServiceIfAllowed()
          }
        }
        pendingResult.finish()
      }
    }
  }
}
