package com.hushroom.app.utils

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.util.Log
import com.hushroom.app.data.model.AudioRoute
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AudioRouteManager(private val context: Context) {
    private val TAG = "AudioRouteManager"
    private val scope = CoroutineScope(Dispatchers.IO)
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    fun setCallAudioMode() {
        scope.launch {
            try {
                if (audioManager.mode != AudioManager.MODE_IN_COMMUNICATION) {
                    audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error setting MODE_IN_COMMUNICATION", e)
            }
        }
    }

    fun resetAudioMode() {
        scope.launch {
            try {
                if (audioManager.isSpeakerphoneOn) {
                    audioManager.isSpeakerphoneOn = false
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val currentDevice = audioManager.communicationDevice
                    if (currentDevice != null) {
                        audioManager.clearCommunicationDevice()
                    }
                }
                if (audioManager.mode != AudioManager.MODE_NORMAL) {
                    audioManager.mode = AudioManager.MODE_NORMAL
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error resetting audio mode", e)
            }
        }
    }

    fun setAudioRoute(route: AudioRoute) {
        scope.launch {
            try {
                when (route) {
                    AudioRoute.SPEAKER -> {
                        if (!audioManager.isSpeakerphoneOn) {
                            audioManager.isSpeakerphoneOn = true
                        }
                    }
                    AudioRoute.EARPIECE -> {
                        if (audioManager.isSpeakerphoneOn) {
                            audioManager.isSpeakerphoneOn = false
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            val currentDevice = audioManager.communicationDevice
                            if (currentDevice != null) {
                                audioManager.clearCommunicationDevice()
                            }
                        }
                    }
                    AudioRoute.BLUETOOTH -> {
                        if (audioManager.isSpeakerphoneOn) {
                            audioManager.isSpeakerphoneOn = false
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            val devices = audioManager.availableCommunicationDevices
                            val bluetoothDevice = devices.firstOrNull {
                                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                                it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
                            }
                            if (bluetoothDevice != null && audioManager.communicationDevice != bluetoothDevice) {
                                audioManager.setCommunicationDevice(bluetoothDevice)
                            }
                        } else {
                            @Suppress("DEPRECATION")
                            audioManager.startBluetoothSco()
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error setting audio route: $route", e)
            }
        }
    }
}
