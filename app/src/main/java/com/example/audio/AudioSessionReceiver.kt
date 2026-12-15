package com.example.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.audiofx.AudioEffect

class AudioSessionReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val sessionId = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, 0)
    val packageName = intent.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME).orEmpty()
    val controller = AudioEngineController.getInstance(context)

    when (intent.action) {
      AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION -> {
        if (sessionId > 0) {
          controller.onAudioSessionOpened(sessionId, packageName)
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
