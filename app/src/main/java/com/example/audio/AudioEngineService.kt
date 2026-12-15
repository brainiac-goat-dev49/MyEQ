package com.example.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.audiofx.AudioEffect
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R

class AudioEngineService : Service() {

  private lateinit var controller: AudioEngineController

  private val audioSessionReceiver =
    object : BroadcastReceiver() {
      override fun onReceive(context: Context?, intent: Intent?) {
        if (intent == null) return
        val sessionId = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, 0)
        val pkg = intent.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME).orEmpty()
        when (intent.action) {
          AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION -> {
            if (sessionId > 0) {
              controller.onAudioSessionOpened(sessionId, pkg)
            }
          }
          AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION -> {
            if (sessionId > 0) {
              controller.onAudioSessionClosed(sessionId)
            }
          }
        }
      }
    }

  override fun onCreate() {
    super.onCreate()
    controller = AudioEngineController.getInstance(this)
    createNotificationChannel(this)

    val filter =
      IntentFilter().apply {
        addAction(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION)
        addAction(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION)
      }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      registerReceiver(audioSessionReceiver, filter, RECEIVER_EXPORTED)
    } else {
      @Suppress("UnspecifiedRegisterReceiverFlag")
      registerReceiver(audioSessionReceiver, filter)
    }
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_TOGGLE_MASTER -> controller.toggleMaster()
      ACTION_NEXT_PRESET -> controller.cycleNextPreset()
      ACTION_TOGGLE_BOOST -> controller.toggleQuickBoost()
      ACTION_REFRESH -> Unit
    }

    val notification = buildNotification(this, controller.state.value)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      startForeground(
        NOTIFICATION_ID,
        notification,
        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
      )
    } else {
      startForeground(NOTIFICATION_ID, notification)
    }
    return START_STICKY
  }

  override fun onDestroy() {
    runCatching { unregisterReceiver(audioSessionReceiver) }
    super.onDestroy()
  }

  override fun onBind(intent: Intent?): IBinder? = null

  companion object {
    const val CHANNEL_ID = "myeq_audio_engine"
    const val NOTIFICATION_ID = 1042
    const val ACTION_TOGGLE_MASTER = "com.example.action.TOGGLE_MASTER"
    const val ACTION_NEXT_PRESET = "com.example.action.NEXT_PRESET"
    const val ACTION_TOGGLE_BOOST = "com.example.action.TOGGLE_BOOST"
    const val ACTION_REFRESH = "com.example.action.REFRESH"

    private fun createNotificationChannel(context: Context) {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel =
          NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW,
          ).apply {
            description = context.getString(R.string.notification_channel_desc)
            setShowBadge(false)
          }
        manager.createNotificationChannel(channel)
      }
    }

    private fun buildNotification(context: Context, s: AudioEngineState): Notification {
      val statusText = if (s.masterEnabled) "Active" else "Bypassed"
      val boostPct = ((s.volumeBoostMb / 1500f) * 100).toInt().coerceIn(0, 133)
      val contentTitle = "MyEQ · $statusText · ${s.activePresetName}"
      val contentSubtitle =
        "${s.connectedDevice.displayName}  •  Boost +$boostPct%"

      val openIntent =
        PendingIntent.getActivity(
          context,
          0,
          Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
          PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

      val toggleIntent =
        PendingIntent.getService(
          context,
          1,
          Intent(context, AudioEngineService::class.java).setAction(ACTION_TOGGLE_MASTER),
          PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

      val nextPresetIntent =
        PendingIntent.getService(
          context,
          2,
          Intent(context, AudioEngineService::class.java).setAction(ACTION_NEXT_PRESET),
          PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

      val toggleBoostIntent =
        PendingIntent.getService(
          context,
          3,
          Intent(context, AudioEngineService::class.java).setAction(ACTION_TOGGLE_BOOST),
          PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

      return NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_eq_notification)
        .setContentTitle(contentTitle)
        .setContentText(contentSubtitle)
        .setContentIntent(openIntent)
        .setOngoing(s.masterEnabled)
        .setSilent(true)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .addAction(0, if (s.masterEnabled) "Bypass" else "Turn On", toggleIntent)
        .addAction(0, "Next Preset", nextPresetIntent)
        .addAction(0, if (s.volumeBoostMb > 100) "Boost Off" else "+Boost", toggleBoostIntent)
        .build()
    }

    fun refreshNotification(context: Context) {
      val manager = context.getSystemService(NotificationManager::class.java) ?: return
      val isShowing =
        runCatching {
          manager.activeNotifications.any { it.id == NOTIFICATION_ID }
        }.getOrDefault(false)
      if (!isShowing) return

      createNotificationChannel(context)
      val state = AudioEngineController.getInstance(context).state.value
      runCatching {
        manager.notify(NOTIFICATION_ID, buildNotification(context, state))
      }
    }
  }
}
