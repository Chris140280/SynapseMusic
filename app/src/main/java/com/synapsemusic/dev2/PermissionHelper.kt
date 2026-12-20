package com.synapsemusic.dev2

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

/**
 * Kapselt die Laufzeit-Permission-Anfragen (Audio-Zugriff, Benachrichtigungen,
 * Bluetooth) aus der MainActivity. Nach erteilter Audio-Permission wird
 * optional ein Callback (z. B. Bibliotheks-Refresh) ausgefuehrt.
 */
class PermissionHelper(
    private val activity: ComponentActivity,
    private val onAudioPermissionGranted: () -> Unit
) {
    private var pendingRefreshAfterPermission = false

    private val permissionLauncher = activity.registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val audioGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions[Manifest.permission.READ_MEDIA_AUDIO] == true
        } else {
            permissions[Manifest.permission.READ_EXTERNAL_STORAGE] == true
        }
        if (audioGranted && pendingRefreshAfterPermission) {
            pendingRefreshAfterPermission = false
            onAudioPermissionGranted()
        }
    }

    fun checkAndRequestPermissions(onGranted: (() -> Unit)? = null) {
        val permissionsToRequest = mutableListOf<String>()

        val audioPermissionGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(activity, Manifest.permission.READ_MEDIA_AUDIO)
                != PackageManager.PERMISSION_GRANTED
            ) {
                permissionsToRequest.add(Manifest.permission.READ_MEDIA_AUDIO)
                false
            } else true
        } else {
            if (ContextCompat.checkSelfPermission(activity, Manifest.permission.READ_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED
            ) {
                permissionsToRequest.add(Manifest.permission.READ_EXTERNAL_STORAGE)
                false
            } else true
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(activity, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                permissionsToRequest.add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (ContextCompat.checkSelfPermission(activity, Manifest.permission.BLUETOOTH_CONNECT)
                != PackageManager.PERMISSION_GRANTED
            ) {
                permissionsToRequest.add(Manifest.permission.BLUETOOTH_CONNECT)
            }
        }

        if (permissionsToRequest.isNotEmpty()) {
            if (!audioPermissionGranted || permissionsToRequest.any {
                    it == Manifest.permission.READ_MEDIA_AUDIO || it == Manifest.permission.READ_EXTERNAL_STORAGE
                }) {
                pendingRefreshAfterPermission = true
            }
            permissionLauncher.launch(permissionsToRequest.toTypedArray())
        } else {
            onGranted?.invoke()
        }
    }
}
