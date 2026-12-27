package com.vaak.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

class AudioEngine(
    private val context: Context,
    private val playbackSampleRate: Int = 24000,
    private val onPcmFrameCaptured: (ByteArray) -> Unit = {}
) {
    companion object {
        const val CAPTURE_SAMPLE_RATE = 16000
        private const val CHANNEL_IN = AudioFormat.CHANNEL_IN_MONO
        private const val CHANNEL_OUT = AudioFormat.CHANNEL_OUT_MONO
        private const val ENCODING = AudioFormat.ENCODING_PCM_16BIT
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private var recordJob: Job? = null
    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null
    private var focusRequest: AudioFocusRequest? = null

    private val running = AtomicBoolean(false)
    @Volatile var isMuted: Boolean = false

    fun hasRecordPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun start(): Result<Unit> {
        if (running.get()) return Result.success(Unit)
        if (!hasRecordPermission()) {
            return Result.failure(SecurityException("RECORD_AUDIO permission not granted"))
        }

        val minRecBuf = AudioRecord.getMinBufferSize(CAPTURE_SAMPLE_RATE, CHANNEL_IN, ENCODING)
        if (minRecBuf <= 0) {
            return Result.failure(IllegalStateException("Invalid AudioRecord buffer size: $minRecBuf"))
        }

        val recBufferSize = minRecBuf * 2
        val recorder = AudioRecord.Builder()
            .setAudioSource(MediaRecorder.AudioSource.VOICE_COMMUNICATION)
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(ENCODING)
                    .setSampleRate(CAPTURE_SAMPLE_RATE)
                    .setChannelMask(CHANNEL_IN)
                    .build()
            )
            .setBufferSizeInBytes(recBufferSize)
            .build()

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            return Result.failure(IllegalStateException("AudioRecord failed to initialize"))
        }

        val minPlayBuf = AudioTrack.getMinBufferSize(playbackSampleRate, CHANNEL_OUT, ENCODING)
        if (minPlayBuf <= 0) {
            recorder.release()
            return Result.failure(IllegalStateException("Invalid AudioTrack buffer size: $minPlayBuf"))
        }

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(ENCODING)
                    .setSampleRate(playbackSampleRate)
                    .setChannelMask(CHANNEL_OUT)
                    .build()
            )
            .setBufferSizeInBytes(minPlayBuf * 2)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        if (track.state != AudioTrack.STATE_INITIALIZED) {
            recorder.release()
            track.release()
            return Result.failure(IllegalStateException("AudioTrack failed to initialize"))
        }

        requestVoiceAudioFocus()

        audioRecord = recorder
        audioTrack = track
        running.set(true)

        recorder.startRecording()
        track.play()

        recordJob = scope.launch {
            val frameBuffer = ByteArray(recBufferSize)
            while (isActive && running.get()) {
                val read = recorder.read(frameBuffer, 0, frameBuffer.size)
                if (read > 0 && !isMuted) {
                    onPcmFrameCaptured(frameBuffer.copyOf(read))
                }
            }
        }

        return Result.success(Unit)
    }

    fun playPcmChunk(pcmBytes: ByteArray) {
        if (!running.get() || pcmBytes.isEmpty()) return
        val track = audioTrack ?: return
        scope.launch {
            var offset = 0
            while (offset < pcmBytes.size && running.get()) {
                val written = track.write(
                    pcmBytes,
                    offset,
                    pcmBytes.size - offset,
                    AudioTrack.WRITE_BLOCKING
                )
                if (written <= 0) break
                offset += written
            }
        }
    }

    fun stop() {
        running.set(false)
        recordJob?.cancel()
        recordJob = null

        audioRecord?.let {
            runCatching { it.stop() }
            runCatching { it.release() }
        }
        audioRecord = null

        audioTrack?.let {
            runCatching { it.pause() }
            runCatching { it.flush() }
            runCatching { it.stop() }
            runCatching { it.release() }
        }
        audioTrack = null

        releaseVoiceAudioFocus()
    }

    fun release() {
        stop()
        scope.cancel()
    }

    private fun requestVoiceAudioFocus() {
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .build()
        focusRequest = req
        audioManager.requestAudioFocus(req)
    }

    private fun releaseVoiceAudioFocus() {
        focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        focusRequest = null
    }
}