package com.example.quickaccess

import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import com.example.R
import com.example.audio.AudioEngineController

@RequiresApi(Build.VERSION_CODES.N)
class MyEqTileService : TileService() {

  override fun onStartListening() {
    super.onStartListening()
    syncTileState()
  }

  override fun onTileAdded() {
    super.onTileAdded()
    syncTileState()
  }

  override fun onClick() {
    super.onClick()
    val controller = AudioEngineController.getInstance(applicationContext)
    controller.toggleMaster()
    syncTileState()
  }

  private fun syncTileState() {
    val tile = qsTile ?: return
    val state = AudioEngineController.getInstance(applicationContext).state.value
    tile.icon = Icon.createWithResource(this, R.drawable.ic_eq_notification)
    tile.label = getString(R.string.qs_tile_label)
    tile.state = if (state.masterEnabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val boostPct = ((state.volumeBoostMb / 1500f) * 100).toInt().coerceIn(0, 133)
      tile.subtitle =
        if (state.masterEnabled) {
          if (boostPct > 0) "${state.activePresetName} · +$boostPct%" else state.activePresetName
        } else {
          getString(R.string.power_off)
        }
    }
    tile.updateTile()
  }

  companion object {
    @RequiresApi(Build.VERSION_CODES.N)
    fun requestTileSync(context: Context) {
      runCatching {
        requestListeningState(
          context,
          ComponentName(context, MyEqTileService::class.java),
        )
      }
    }
  }
}
