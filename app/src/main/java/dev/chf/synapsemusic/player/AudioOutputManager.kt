package dev.chf.synapsemusic.player

import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import dev.chf.synapsemusic.model.AudioRoute
import dev.chf.synapsemusic.model.AudioRouteType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AudioOutputManager(private val context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val _currentRoute = MutableStateFlow(detectCurrentRoute())
    val currentRoute: StateFlow<AudioRoute> = _currentRoute.asStateFlow()

    private var onBecomingNoisyCallback: (() -> Unit)? = null

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                onBecomingNoisyCallback?.invoke()
            }
        }
    }

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            updateRoute()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            updateRoute()
        }
    }

    fun startListening(onBecomingNoisy: () -> Unit) {
        this.onBecomingNoisyCallback = onBecomingNoisy
        audioManager.registerAudioDeviceCallback(deviceCallback, null)
        val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        context.registerReceiver(noisyReceiver, filter)
        updateRoute()
    }

    fun stopListening() {
        try {
            audioManager.unregisterAudioDeviceCallback(deviceCallback)
            context.unregisterReceiver(noisyReceiver)
        } catch (_: Exception) {}
    }

    fun updateRoute() {
        _currentRoute.value = detectCurrentRoute()
    }

    private fun detectCurrentRoute(): AudioRoute {
        val devices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)

        // 1. Check for USB-DAC (highest Hi-Res audio priority)
        val usbDevice = devices.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
            it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
            it.type == AudioDeviceInfo.TYPE_USB_ACCESSORY
        }
        if (usbDevice != null) {
            val name = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                usbDevice.productName.toString().ifEmpty { "USB-DAC" }
            } else {
                "USB-DAC Audio"
            }
            return AudioRoute(
                type = AudioRouteType.USB_DAC,
                name = name,
                isHiResCapable = true,
                codecOrDetails = "Bit-Perfect PCM"
            )
        }

        // 2. Check for Wired Headphones (3.5mm jack / Line Out)
        val wiredDevice = devices.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
            it.type == AudioDeviceInfo.TYPE_LINE_ANALOG
        }
        if (wiredDevice != null) {
            val name = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                wiredDevice.productName.toString().ifEmpty { "Klinken-Kabel" }
            } else {
                "Kabel-Kopfhörer"
            }
            return AudioRoute(
                type = AudioRouteType.WIRED_HEADPHONES,
                name = name,
                isHiResCapable = true,
                codecOrDetails = "Direct AudioTrack"
            )
        }

        // 3. Check for Bluetooth A2DP
        val btDevice = devices.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
        }
        if (btDevice != null) {
            val name = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                btDevice.productName.toString().ifEmpty { "Bluetooth Audio" }
            } else {
                "Bluetooth Audio"
            }
            return AudioRoute(
                type = AudioRouteType.BLUETOOTH,
                name = name,
                isHiResCapable = true, // LDAC / aptX HD support
                codecOrDetails = "A2DP (LDAC/aptX/AAC)"
            )
        }

        // 4. Default: Phone Speaker
        return AudioRoute(
            type = AudioRouteType.SPEAKER,
            name = "Smartphone Lautsprecher",
            isHiResCapable = false
        )
    }
}
