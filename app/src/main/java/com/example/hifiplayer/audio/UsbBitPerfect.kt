package com.example.hifiplayer.audio

import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.os.Build

/**
 * Android 14+ 系统级 USB bit-perfect:
 * 向系统申请 MIXER_BEHAVIOR_BIT_PERFECT 后,该 USB DAC 的音频流绕过系统混音器和重采样,
 * 数据原样送到 DAC,同时系统其他声音不会混进来(等效于独占)。
 */
object UsbBitPerfect {

    fun findUsbDac(am: AudioManager): AudioDeviceInfo? =
        am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull {
            it.type == AudioDeviceInfo.TYPE_USB_DEVICE || it.type == AudioDeviceInfo.TYPE_USB_HEADSET
        }

    /** 在 DAC 支持的 bit-perfect 配置里,找采样率/声道一致的,编码优先与源一致,否则 32>24>16。 */
    fun pick(
        am: AudioManager, dev: AudioDeviceInfo,
        sampleRate: Int, channelMask: Int, srcEncoding: Int
    ): AudioMixerAttributes? {
        if (Build.VERSION.SDK_INT < 34) return null
        val cands = am.getSupportedMixerAttributes(dev).filter {
            it.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT &&
                it.format.sampleRate == sampleRate &&
                it.format.channelMask == channelMask
        }
        val order = listOf(
            srcEncoding,
            AudioFormat.ENCODING_PCM_32BIT,
            AudioFormat.ENCODING_PCM_24BIT_PACKED,
            AudioFormat.ENCODING_PCM_16BIT
        )
        for (enc in order) cands.firstOrNull { it.format.encoding == enc }?.let { return it }
        return null
    }

    fun enable(am: AudioManager, attrs: AudioAttributes, dev: AudioDeviceInfo, m: AudioMixerAttributes): Boolean =
        Build.VERSION.SDK_INT >= 34 && am.setPreferredMixerAttributes(attrs, dev, m)

    fun disable(am: AudioManager, attrs: AudioAttributes, dev: AudioDeviceInfo) {
        if (Build.VERSION.SDK_INT >= 34) runCatching { am.clearPreferredMixerAttributes(attrs, dev) }
    }
}
