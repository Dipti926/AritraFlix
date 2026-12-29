package com.aritraflix.app.engine.player

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.aritraflix.app.domain.model.AudioOutputRoute
import com.aritraflix.app.domain.model.IemStereoMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AudiophileAudioStatus(
    val route: AudioOutputRoute = AudioOutputRoute.SPEAKER_PCM,
    val deviceName: String = "Device Speakers",
    val hasUsbDac: Boolean = false,
    val hasWiredIem: Boolean = false,
    val hasHdmiOutput: Boolean = false,
    val bitPerfectUsbActive: Boolean = false,
    val passthroughEffective: Boolean = false,
    val passthroughSuppressedForSafety: Boolean = false,
    val spatializerAvailable: Boolean = false,
    val activeSampleRateHz: Int = 0
) {
    val badgeLabel: String get() = route.badgeLabel
}

/**
 * Manages AritraFlix's Audiophile / Bit-Perfect IEM Audio & HDMI Passthrough pipeline:
 *
 * - Detects USB-C DACs (`TYPE_USB_DEVICE` / `TYPE_USB_HEADSET`), wired IEMs, Bluetooth, and HDMI/AVR.
 * - On Android 14+ (API 34+), requests `AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT` for
 *   connected USB DACs using `USAGE_MEDIA` + `CONTENT_TYPE_MOVIE` and cleanly restores defaults
 *   on disconnect or `dispose()`.
 * - Auto-protects wired IEMs/headphones & USB DACs: suppresses HDMI bitstream passthrough whenever
 *   headphones or a USB DAC are attached so loud static bursts never reach the user's ears.
 * - Checks Android `Spatializer` availability for Binaural / Headphone Spatial mode.
 */
class AudiophileAudioEngine(context: Context) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private val movieAudioAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
        .build()

    @Volatile
    private var bitPerfectUsbRequested: Boolean = true

    @Volatile
    private var passthroughRequested: Boolean = false

    @Volatile
    private var stereoMode: IemStereoMode = IemStereoMode.PURE_STEREO

    private var activeBitPerfectDevice: AudioDeviceInfo? = null
    private var callbackRegistered: Boolean = false

    private val _status = MutableStateFlow(AudiophileAudioStatus())
    val status: StateFlow<AudiophileAudioStatus> = _status.asStateFlow()

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            refreshAndApply()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            val removedIds = removedDevices?.map { it.id }?.toSet().orEmpty()
            if (activeBitPerfectDevice != null && activeBitPerfectDevice?.id in removedIds) {
                clearPreferredMixerSafely()
            }
            refreshAndApply()
        }
    }

    fun start(
        bitPerfectUsbEnabled: Boolean,
        audioPassthroughRequested: Boolean,
        iemStereoMode: IemStereoMode
    ) {
        this.bitPerfectUsbRequested = bitPerfectUsbEnabled
        this.passthroughRequested = audioPassthroughRequested
        this.stereoMode = iemStereoMode
        if (!callbackRegistered) {
            runCatching {
                audioManager.registerAudioDeviceCallback(deviceCallback, mainHandler)
                callbackRegistered = true
            }
        }
        refreshAndApply()
    }

    fun updatePreferences(
        bitPerfectUsbEnabled: Boolean,
        audioPassthroughRequested: Boolean,
        iemStereoMode: IemStereoMode
    ) {
        this.bitPerfectUsbRequested = bitPerfectUsbEnabled
        this.passthroughRequested = audioPassthroughRequested
        this.stereoMode = iemStereoMode
        refreshAndApply()
    }

    fun refreshAndApply(): AudiophileAudioStatus {
        val outputs = runCatching {
            audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList()
        }.getOrDefault(emptyList())

        val usbDevice = outputs.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_USB_DEVICE || it.type == AudioDeviceInfo.TYPE_USB_HEADSET
        }
        val wiredDevice = outputs.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET || it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES
        }
        val btDevice = outputs.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
        }
        val hdmiDevice = outputs.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_HDMI ||
                it.type == AudioDeviceInfo.TYPE_HDMI_ARC ||
                it.type == AudioDeviceInfo.TYPE_HDMI_EARC
        }

        val hasUsb = usbDevice != null
        val hasWired = wiredDevice != null
        val hasBt = btDevice != null
        val hasHdmi = hdmiDevice != null

        var bitPerfectActive = false
        var activeRate = 0

        if (usbDevice != null && bitPerfectUsbRequested && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val applied = tryApplyBitPerfectMixer(usbDevice)
            bitPerfectActive = applied.first
            activeRate = applied.second
        } else {
            clearPreferredMixerSafely()
        }

        val resolved = resolveOutputRoute(
            hasUsbDac = hasUsb,
            usbBitPerfectActive = bitPerfectActive,
            hasWiredHeadset = hasWired,
            hasBluetooth = hasBt,
            hasHdmi = hasHdmi,
            passthroughRequested = passthroughRequested
        )

        val primaryDevice = usbDevice ?: wiredDevice ?: btDevice ?: hdmiDevice
        val deviceName = primaryDevice?.productName?.toString()?.takeIf { it.isNotBlank() }
            ?: when (resolved.route) {
                AudioOutputRoute.USB_DAC_BIT_PERFECT, AudioOutputRoute.USB_DAC_PCM -> "USB-C DAC"
                AudioOutputRoute.WIRED_IEM_PCM -> "Wired IEM / Headphones"
                AudioOutputRoute.BLUETOOTH_PCM -> "Bluetooth Audio"
                AudioOutputRoute.HDMI_PASSTHROUGH -> "HDMI / AVR"
                AudioOutputRoute.SPEAKER_PCM -> "Device Speakers"
            }

        val spatialAvailable = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S_V2) {
                audioManager.spatializer.isAvailable && audioManager.spatializer.isEnabled
            } else {
                false
            }
        }.getOrDefault(false)

        val next = AudiophileAudioStatus(
            route = resolved.route,
            deviceName = deviceName,
            hasUsbDac = hasUsb,
            hasWiredIem = hasWired,
            hasHdmiOutput = hasHdmi,
            bitPerfectUsbActive = bitPerfectActive,
            passthroughEffective = resolved.passthroughEffective,
            passthroughSuppressedForSafety = resolved.passthroughSuppressedForSafety,
            spatializerAvailable = spatialAvailable,
            activeSampleRateHz = activeRate
        )
        _status.value = next
        return next
    }

    private fun tryApplyBitPerfectMixer(device: AudioDeviceInfo): Pair<Boolean, Int> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return false to 0
        return runCatching {
            val supported: List<AudioMixerAttributes> = audioManager.getSupportedMixerAttributes(device)
            val best = supported
                .filter { it.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT }
                .maxByOrNull { it.format.sampleRate }
                ?: return@runCatching false to 0

            val ok = audioManager.setPreferredMixerAttributes(movieAudioAttributes, device, best)
            if (ok) {
                activeBitPerfectDevice = device
                true to best.format.sampleRate
            } else {
                false to 0
            }
        }.getOrDefault(false to 0)
    }

    private fun clearPreferredMixerSafely() {
        val dev = activeBitPerfectDevice ?: return
        activeBitPerfectDevice = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            runCatching {
                audioManager.clearPreferredMixerAttributes(movieAudioAttributes, dev)
            }
        }
    }

    fun dispose() {
        if (callbackRegistered) {
            runCatching { audioManager.unregisterAudioDeviceCallback(deviceCallback) }
            callbackRegistered = false
        }
        clearPreferredMixerSafely()
    }

    data class RouteResolution(
        val route: AudioOutputRoute,
        val passthroughEffective: Boolean,
        val passthroughSuppressedForSafety: Boolean
    )

    companion object {
        /**
         * Pure, unit-testable routing classifier with wired-IEM / USB-DAC safety override.
         * Never allows IEC61937/HDMI bitstream passthrough while wired headphones or a USB DAC are attached.
         */
        fun resolveOutputRoute(
            hasUsbDac: Boolean,
            usbBitPerfectActive: Boolean,
            hasWiredHeadset: Boolean,
            hasBluetooth: Boolean,
            hasHdmi: Boolean,
            passthroughRequested: Boolean
        ): RouteResolution {
            val headphonesOrUsb = hasUsbDac || hasWiredHeadset || hasBluetooth
            val suppressed = passthroughRequested && headphonesOrUsb
            val passthroughEffective = passthroughRequested && !headphonesOrUsb

            val route = when {
                hasUsbDac && usbBitPerfectActive -> AudioOutputRoute.USB_DAC_BIT_PERFECT
                hasUsbDac -> AudioOutputRoute.USB_DAC_PCM
                hasWiredHeadset -> AudioOutputRoute.WIRED_IEM_PCM
                hasBluetooth -> AudioOutputRoute.BLUETOOTH_PCM
                passthroughEffective && hasHdmi -> AudioOutputRoute.HDMI_PASSTHROUGH
                passthroughEffective -> AudioOutputRoute.HDMI_PASSTHROUGH
                else -> AudioOutputRoute.SPEAKER_PCM
            }
            return RouteResolution(
                route = route,
                passthroughEffective = passthroughEffective,
                passthroughSuppressedForSafety = suppressed
            )
        }
    }
}
