package com.example.audio

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.example.data.model.AudioDeviceCategory
import com.example.data.model.ConnectedAudioDevice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AudioDeviceMonitor(context: Context) {
  private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
  private val mainHandler = Handler(Looper.getMainLooper())

  private val _connectedOutputs = MutableStateFlow<List<ConnectedAudioDevice>>(emptyList())
  val connectedOutputs: StateFlow<List<ConnectedAudioDevice>> = _connectedOutputs.asStateFlow()

  private val _activeDevice = MutableStateFlow(defaultSpeakerDevice())
  val activeDevice: StateFlow<ConnectedAudioDevice> = _activeDevice.asStateFlow()

  private var onExternalDeviceConnected: ((ConnectedAudioDevice) -> Unit)? = null
  private var lastExternalSignature: String? = null

  private val callback =
    object : AudioDeviceCallback() {
      override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
        refreshDevices(triggerAutoMatch = true)
      }

      override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
        refreshDevices(triggerAutoMatch = true)
      }
    }

  fun start(onDeviceChanged: (ConnectedAudioDevice) -> Unit) {
    onExternalDeviceConnected = onDeviceChanged
    refreshDevices(triggerAutoMatch = false)
    audioManager.registerAudioDeviceCallback(callback, mainHandler)
  }

  fun stop() {
    runCatching { audioManager.unregisterAudioDeviceCallback(callback) }
  }

  fun refreshDevices(triggerAutoMatch: Boolean = false) {
    val outputs =
      audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).mapNotNull { info ->
        mapDeviceInfo(info)
      }.distinctBy { it.signature }

    _connectedOutputs.value = outputs

    val prioritized =
      outputs.maxByOrNull { devicePriority(it.category) } ?: defaultSpeakerDevice()

    val previousSignature = _activeDevice.value.signature
    _activeDevice.value = prioritized

    if (triggerAutoMatch && prioritized.signature != previousSignature) {
      if (prioritized.isExternal || lastExternalSignature != null) {
        lastExternalSignature = if (prioritized.isExternal) prioritized.signature else null
        onExternalDeviceConnected?.invoke(prioritized)
      }
    }
  }

  private fun mapDeviceInfo(info: AudioDeviceInfo): ConnectedAudioDevice? {
    val type = info.type
    val rawName = info.productName?.toString()?.trim().orEmpty()

    val category =
      when {
        type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
          type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
          (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            type == AudioDeviceInfo.TYPE_BLE_HEADSET) -> classifyBluetoothModel(rawName)
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
          type == AudioDeviceInfo.TYPE_BLE_SPEAKER -> AudioDeviceCategory.BLUETOOTH_SPEAKER
        type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
          type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> AudioDeviceCategory.WIRED_HEADSET
        type == AudioDeviceInfo.TYPE_USB_HEADSET ||
          type == AudioDeviceInfo.TYPE_USB_DEVICE -> AudioDeviceCategory.USB_AUDIO
        type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> AudioDeviceCategory.SPEAKER
        else -> return null
      }

    val displayName =
      when {
        rawName.isNotBlank() && !rawName.equals(Build.MODEL, ignoreCase = true) -> rawName
        category == AudioDeviceCategory.SPEAKER -> "Phone Speaker"
        category == AudioDeviceCategory.WIRED_HEADSET -> "Wired Headphones"
        category == AudioDeviceCategory.USB_AUDIO -> "USB-C Audio / DAC"
        category == AudioDeviceCategory.BLUETOOTH_SPEAKER -> "Bluetooth Speaker"
        category == AudioDeviceCategory.BLUETOOTH_OVER_EAR -> "Bluetooth Over-Ear"
        else -> "Bluetooth Headset"
      }

    val isWireless =
      category == AudioDeviceCategory.BLUETOOTH_TWS ||
        category == AudioDeviceCategory.BLUETOOTH_OVER_EAR ||
        category == AudioDeviceCategory.BLUETOOTH_SPEAKER

    val signature = "${category.name}:${displayName.lowercase().replace(Regex("[^a-z0-9]+"), "_")}"

    return ConnectedAudioDevice(
      signature = signature,
      displayName = displayName,
      category = category,
      isWireless = isWireless,
      isExternal = category != AudioDeviceCategory.SPEAKER,
    )
  }

  private fun classifyBluetoothModel(name: String): AudioDeviceCategory {
    val lower = name.lowercase()
    return when {
      lower.contains("jbl") && (lower.contains("flip") || lower.contains("charge") || lower.contains("boom")) ||
        lower.contains("speaker") ||
        lower.contains("soundlink") -> AudioDeviceCategory.BLUETOOTH_SPEAKER
      lower.contains("wh-1000") ||
        lower.contains("qc") ||
        lower.contains("bose") ||
        lower.contains("momentum") ||
        lower.contains("studio") ||
        lower.contains("max") ||
        lower.contains("over") ||
        lower.contains("sennheiser") ||
        lower.contains("sony") && !lower.contains("wf") -> AudioDeviceCategory.BLUETOOTH_OVER_EAR
      else -> AudioDeviceCategory.BLUETOOTH_TWS
    }
  }

  private fun devicePriority(category: AudioDeviceCategory): Int =
    when (category) {
      AudioDeviceCategory.BLUETOOTH_OVER_EAR -> 5
      AudioDeviceCategory.BLUETOOTH_TWS -> 5
      AudioDeviceCategory.BLUETOOTH_SPEAKER -> 4
      AudioDeviceCategory.USB_AUDIO -> 3
      AudioDeviceCategory.WIRED_HEADSET -> 2
      AudioDeviceCategory.SPEAKER -> 1
    }

  private fun defaultSpeakerDevice(): ConnectedAudioDevice =
    ConnectedAudioDevice(
      signature = "SPEAKER:phone_speaker",
      displayName = "Phone Speaker",
      category = AudioDeviceCategory.SPEAKER,
      isWireless = false,
      isExternal = false,
    )
}
