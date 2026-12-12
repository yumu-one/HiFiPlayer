package com.example.hifiplayer.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.Handler
import android.os.Looper
import com.example.hifiplayer.library.Track
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.roundToLong

class PlayerEngine(private val ctx: Context) {

    data class State(
        val title: String = "",
        val playing: Boolean = false,
        val positionMs: Long = 0,
        val durationMs: Long = 0,
        val info: String = "未播放"
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()
    var onCompleted: (() -> Unit)? = null

    @Volatile private var stopFlag = false
    @Volatile private var paused = false
    @Volatile private var seekReqMs = -1L
    private var thread: Thread? = null
    private val main = Handler(Looper.getMainLooper())

    fun play(t: Track) {
        stop()
        stopFlag = false; paused = false; seekReqMs = -1
        _state.value = State(title = t.title, playing = true, info = "加载中…")
        thread = Thread({
            runCatching { decodeLoop(t) }.onFailure { e ->
                _state.update { it.copy(playing = false, info = "错误: ${e.message}") }
            }
        }, "hifi-player").also { it.start() }
    }

    fun stop() { stopFlag = true; thread?.join(3000); thread = null }
    fun togglePause() { paused = !paused; _state.update { it.copy(playing = !paused) } }
    fun seek(ms: Long) { seekReqMs = ms }

    private class Out(
        val track: AudioTrack, val srcEnc: Int, val dstEnc: Int, val channels: Int,
        val usb: AudioDeviceInfo?, val attrs: AudioAttributes, val bitPerfect: Boolean
    )

    private fun bytesPer(enc: Int) = when (enc) {
        AudioFormat.ENCODING_PCM_16BIT -> 2
        AudioFormat.ENCODING_PCM_24BIT_PACKED -> 3
        else -> 4 // PCM_32BIT / PCM_FLOAT
    }

    private fun openOut(sr: Int, ch: Int, srcEnc: Int): Out {
        require(ch in 1..2) { "暂只支持单/双声道($ch 声道)" }
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
        val mask = if (ch == 1) AudioFormat.CHANNEL_OUT_MONO else AudioFormat.CHANNEL_OUT_STEREO
        val usb = UsbBitPerfect.findUsbDac(am)

        var dstEnc = srcEnc
        var bitPerfect = false
        if (usb != null) {
            UsbBitPerfect.pick(am, usb, sr, mask, srcEnc)?.let { m ->
                if (UsbBitPerfect.enable(am, attrs, usb, m)) {
                    bitPerfect = true; dstEnc = m.format.encoding
                }
            }
        }
        val fmt = AudioFormat.Builder().setSampleRate(sr).setEncoding(dstEnc).setChannelMask(mask).build()
        val minBuf = AudioTrack.getMinBufferSize(sr, mask, dstEnc)
        val track = AudioTrack.Builder()
            .setAudioAttributes(attrs).setAudioFormat(fmt)
            .setBufferSizeInBytes(max(minBuf * 4, sr * ch * bytesPer(dstEnc) / 5))
            .setTransferMode(AudioTrack.MODE_STREAM).build()
        if (usb != null) track.setPreferredDevice(usb)
        track.play()

        val encName = when (dstEnc) {
            AudioFormat.ENCODING_PCM_16BIT -> "16bit"
            AudioFormat.ENCODING_PCM_24BIT_PACKED -> "24bit"
            AudioFormat.ENCODING_PCM_32BIT -> "32bit"
            else -> "Float"
        }
        val route = when {
            bitPerfect -> "USB bit-perfect 独占"
            usb != null -> "USB(系统混音,非bit-perfect)"
            else -> "系统输出(无USB DAC)"
        }
        _state.update { it.copy(info = "$route · ${sr / 1000.0}kHz · $encName") }
        return Out(track, srcEnc, dstEnc, ch, usb, attrs, bitPerfect)
    }

    /** 把解码器输出(16bit 或 Float)转成 DAC 要的编码。 */
    private fun convert(src: ByteBuffer, size: Int, from: Int, to: Int): ByteBuffer {
        val n: Int
        val get: (Int) -> Float
        val d = src.duplicate().order(ByteOrder.nativeOrder())
        if (from == AudioFormat.ENCODING_PCM_FLOAT) {
            val fb = d.asFloatBuffer(); n = size / 4; get = { fb.get(it) }
        } else {
            val sb = d.asShortBuffer(); n = size / 2; get = { sb.get(it) / 32768f }
        }
        val out = ByteBuffer.allocate(n * bytesPer(to)).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until n) {
            val x = get(i).coerceIn(-1f, 1f)
            when (to) {
                AudioFormat.ENCODING_PCM_16BIT ->
                    out.putShort((x * 32768f).roundToInt().coerceIn(-32768, 32767).toShort())
                AudioFormat.ENCODING_PCM_24BIT_PACKED -> {
                    val v = (x * 8388608f).roundToInt().coerceIn(-8388608, 8388607)
                    out.put(v.toByte()).put((v shr 8).toByte()).put((v shr 16).toByte())
                }
                AudioFormat.ENCODING_PCM_32BIT ->
                    out.putInt((x.toDouble() * 2147483648.0).roundToLong()
                        .coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong()).toInt())
                else -> out.putFloat(x)
            }
        }
        out.flip()
        return out
    }

    private fun decodeLoop(t: Track) {
        val ex = MediaExtractor()
        ex.setDataSource(ctx, t.uri, null)
        val idx = (0 until ex.trackCount).first {
            ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)!!.startsWith("audio/")
        }
        ex.selectTrack(idx)
        val inFmt = ex.getTrackFormat(idx)
        val mime = inFmt.getString(MediaFormat.KEY_MIME)!!
        val durMs = if (inFmt.containsKey(MediaFormat.KEY_DURATION)) inFmt.getLong(MediaFormat.KEY_DURATION) / 1000 else 0L
        _state.update { it.copy(durationMs = durMs) }

        // 请求 Float 输出,24bit 以上的源才不会被截成 16bit(解码器不支持时会回落到 16bit)
        inFmt.setInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_FLOAT)
        val codec = MediaCodec.createDecoderByType(mime)
        codec.configure(inFmt, null, null, 0)
        codec.start()

        val info = MediaCodec.BufferInfo()
        var out: Out? = null
        var inputDone = false
        var finished = false
        var framesWritten = 0L
        var lastPos = -1000L

        try {
            while (!stopFlag) {
                val req = seekReqMs
                if (req >= 0) {
                    seekReqMs = -1
                    ex.seekTo(req * 1000, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                    codec.flush(); codec.start()
                    out?.track?.let { it.pause(); it.flush(); if (!paused) it.play() }
                    inputDone = false
                    _state.update { it.copy(positionMs = req) }
                }
                if (paused) {
                    out?.track?.pause()
                    while (paused && !stopFlag && seekReqMs < 0) Thread.sleep(20)
                    if (!stopFlag) out?.track?.play()
                    continue
                }
                if (!inputDone) {
                    val i = codec.dequeueInputBuffer(0)
                    if (i >= 0) {
                        val buf = codec.getInputBuffer(i)!!
                        val n = ex.readSampleData(buf, 0)
                        if (n < 0) {
                            codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(i, 0, n, ex.sampleTime, 0)
                            ex.advance()
                        }
                    }
                }
                val o = codec.dequeueOutputBuffer(info, 10_000)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val of = codec.outputFormat
                    val srcEnc = if (of.containsKey(MediaFormat.KEY_PCM_ENCODING))
                        of.getInteger(MediaFormat.KEY_PCM_ENCODING) else AudioFormat.ENCODING_PCM_16BIT
                    out?.track?.release()
                    out = openOut(
                        of.getInteger(MediaFormat.KEY_SAMPLE_RATE),
                        of.getInteger(MediaFormat.KEY_CHANNEL_COUNT), srcEnc
                    )
                } else if (o >= 0) {
                    val ob = codec.getOutputBuffer(o)!!
                    val cur = out
                    if (info.size > 0 && cur != null) {
                        ob.position(info.offset); ob.limit(info.offset + info.size)
                        val data = if (cur.srcEnc == cur.dstEnc) ob else convert(ob, info.size, cur.srcEnc, cur.dstEnc)
                        val len = data.remaining()
                        cur.track.write(data, len, AudioTrack.WRITE_BLOCKING)
                        framesWritten += len / (cur.channels * bytesPer(cur.dstEnc))
                        val pos = info.presentationTimeUs / 1000
                        if (pos - lastPos >= 100 || pos < lastPos) {
                            lastPos = pos
                            _state.update { it.copy(positionMs = pos) }
                        }
                    }
                    codec.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) { finished = true; break }
                }
            }
            // 等缓冲播完
            out?.track?.let { tr ->
                if (finished && !stopFlag) {
                    tr.stop()
                    var waited = 0
                    while (!stopFlag && waited < 3000 &&
                        (tr.playbackHeadPosition.toLong() and 0xFFFFFFFFL) < framesWritten) {
                        Thread.sleep(20); waited += 20
                    }
                }
            }
        } finally {
            runCatching { codec.stop() }; codec.release(); ex.release()
            out?.let { o ->
                o.track.release()
                if (o.bitPerfect && o.usb != null) {
                    val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                    UsbBitPerfect.disable(am, o.attrs, o.usb)
                }
            }
        }
        if (finished && !stopFlag) {
            _state.update { it.copy(playing = false) }
            main.post { onCompleted?.invoke() }
        }
    }
}
