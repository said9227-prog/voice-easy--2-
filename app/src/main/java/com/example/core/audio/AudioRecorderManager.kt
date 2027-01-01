package com.example.core.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Captures mono 16 kHz PCM 16-bit audio from Android AudioRecord, matching the exact format
 * required by TinyASR (mono float PCM at 16,000 Hz normalized to [-1.0, 1.0]).
 *
 * Uses reusable buffers, bounded channel backpressure, AudioFocus management, and optional
 * streaming WAV persistence in app-private storage (no full audio held in RAM).
 */
class AudioRecorderManager(private val context: Context) {

    companion object {
        const val SAMPLE_RATE = 16_000
        const val CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO
        const val AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT
        const val FRAME_SAMPLES = 1_600 // 100 ms chunks at 16 kHz
        private const val MAX_BUFFERED_FRAMES = 40 // ~4s bounded queue for low RAM
    }

    private val audioManager = context.getSystemService(AudioManager::class.java)

    private var audioRecord: AudioRecord? = null
    private var captureJob: Job? = null
    private var focusRequest: AudioFocusRequest? = null
    private var wavStream: FileOutputStream? = null
    private var currentWavFile: File? = null
    private var totalBytesWritten: Long = 0L

    @Volatile
    private var isPausedFlag = false

    @Volatile
    var isRecording: Boolean = false
        private set

    private val _amplitude = MutableStateFlow(0f)
    val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    private val _waveformBars = MutableStateFlow(List(28) { 0.08f })
    val waveformBars: StateFlow<List<Float>> = _waveformBars.asStateFlow()

    private val _elapsedMs = MutableStateFlow(0L)
    val elapsedMs: StateFlow<Long> = _elapsedMs.asStateFlow()

    var audioFrames: Channel<FloatArray> = Channel(MAX_BUFFERED_FRAMES)
        private set

    fun start(
        scope: CoroutineScope,
        saveWavFile: Boolean,
        onFocusLost: () -> Unit,
        onError: (String) -> Unit,
    ): File? {
        stop()

        val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT)
        if (minBuf <= 0) {
            onError("AudioRecord is not supported on this device for 16 kHz PCM.")
            return null
        }

        val bufferBytes = maxOf(minBuf * 2, FRAME_SAMPLES * 2 * 4)

        val focusGranted = requestAudioFocus(onFocusLost)
        if (!focusGranted) {
            onError("Could not obtain audio focus. Another app may be using the microphone.")
            return null
        }

        val record = try {
            @SuppressLint("MissingPermission")
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE,
                CHANNEL_CONFIG,
                AUDIO_FORMAT,
                bufferBytes,
            )
        } catch (e: SecurityException) {
            abandonAudioFocus()
            onError("Microphone permission denied.")
            return null
        } catch (e: Exception) {
            abandonAudioFocus()
            onError(e.message ?: "Failed to initialize AudioRecord.")
            return null
        }

        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            abandonAudioFocus()
            onError("AudioRecord failed to initialize.")
            return null
        }

        if (saveWavFile) {
            val dir = File(context.filesDir, "recordings").apply { mkdirs() }
            val wavFile = File(dir, "rec_${System.currentTimeMillis()}.wav")
            try {
                wavStream = FileOutputStream(wavFile).also { writeWavHeaderPlaceholder(it) }
                currentWavFile = wavFile
                totalBytesWritten = 0L
            } catch (_: Exception) {
                wavStream = null
                currentWavFile = null
            }
        }

        audioFrames = Channel(MAX_BUFFERED_FRAMES)
        audioRecord = record
        isPausedFlag = false
        _elapsedMs.value = 0L
        _waveformBars.value = List(28) { 0.08f }

        try {
            record.startRecording()
            isRecording = true
        } catch (e: Exception) {
            stop()
            onError(e.message ?: "Failed to start recording.")
            return null
        }

        val startedFile = currentWavFile
        captureJob = scope.launch(Dispatchers.IO) {
            val pcmShort = ShortArray(FRAME_SAMPLES)
            val pcmBytes = ByteArray(FRAME_SAMPLES * 2)
            val bars = ArrayDeque<Float>(28).apply { repeat(28) { addLast(0.08f) } }
            var accumulatedMs = 0L

            while (isActive && isRecording) {
                if (isPausedFlag) {
                    _amplitude.value = 0f
                    kotlinx.coroutines.delay(60L)
                    continue
                }

                val readCount = record.read(pcmShort, 0, FRAME_SAMPLES, AudioRecord.READ_NON_BLOCKING)
                if (readCount == 0) {
                    kotlinx.coroutines.delay(15L)
                    continue
                }
                if (readCount <= 0) {
                    if (readCount == AudioRecord.ERROR_INVALID_OPERATION ||
                        readCount == AudioRecord.ERROR_BAD_VALUE
                    ) {
                        onError("Audio capture interrupted (code $readCount).")
                        break
                    }
                    continue
                }

                val floatFrame = FloatArray(readCount)
                var sumSq = 0.0
                for (i in 0 until readCount) {
                    val sample = pcmShort[i]
                    val normalized = sample / 32768.0f
                    floatFrame[i] = normalized
                    sumSq += normalized * normalized
                }

                val rms = sqrt(sumSq / readCount).toFloat().coerceIn(0f, 1f)
                val visualAmp = (rms * 4.2f).coerceIn(0.08f, 1f)
                _amplitude.value = visualAmp
                bars.removeFirst()
                bars.addLast(visualAmp)
                _waveformBars.value = bars.toList()

                accumulatedMs += (readCount * 1000L) / SAMPLE_RATE
                _elapsedMs.value = accumulatedMs

                wavStream?.let { out ->
                    try {
                        ByteBuffer.wrap(pcmBytes, 0, readCount * 2)
                            .order(ByteOrder.LITTLE_ENDIAN)
                            .asShortBuffer()
                            .put(pcmShort, 0, readCount)
                        out.write(pcmBytes, 0, readCount * 2)
                        totalBytesWritten += (readCount * 2).toLong()
                    } catch (_: Exception) {
                        // Ignore write hiccup; keep live transcription going.
                    }
                }

                // Bounded queue backpressure: drop oldest frame if inference falls behind on slow CPU
                if (!audioFrames.trySend(floatFrame).isSuccess) {
                    audioFrames.tryReceive()
                    audioFrames.trySend(floatFrame)
                }
            }
        }

        return startedFile
    }

    fun pause() {
        isPausedFlag = true
    }

    fun resume() {
        isPausedFlag = false
    }

    fun stop(): File? {
        isRecording = false
        isPausedFlag = false
        val job = captureJob
        captureJob = null
        job?.cancel()

        val rec = audioRecord
        audioRecord = null
        if (rec != null) {
            try {
                if (rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    rec.stop()
                }
            } catch (_: Exception) {
            }
            // Release off the UI thread after signalling loop exit to avoid OEM MediaTek deadlocks
            Thread({
                try {
                    job?.let {
                        val deadline = System.currentTimeMillis() + 300L
                        while (it.isActive && System.currentTimeMillis() < deadline) {
                            Thread.sleep(10L)
                        }
                    }
                    rec.release()
                } catch (_: Exception) {
                }
            }, "VoiceEasy-AudioRelease").apply { isDaemon = true }.start()
        }

        audioFrames.close()
        abandonAudioFocus()

        val finishedFile = currentWavFile
        val stream = wavStream
        wavStream = null
        currentWavFile = null
        if (stream != null) {
            try {
                stream.flush()
                stream.close()
                if (finishedFile != null && totalBytesWritten > 0L) {
                    patchWavHeader(finishedFile, totalBytesWritten)
                } else {
                    finishedFile?.delete()
                }
            } catch (_: Exception) {
            }
        }

        _amplitude.value = 0f
        return if (finishedFile?.exists() == true && totalBytesWritten > 0L) finishedFile else null
    }

    fun cancel() {
        val file = stop()
        file?.delete()
    }

    private fun requestAudioFocus(onFocusLost: () -> Unit): Boolean {
        val manager = audioManager ?: return true
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
            .setAudioAttributes(attrs)
            .setOnAudioFocusChangeListener { focusChange ->
                if (focusChange == AudioManager.AUDIOFOCUS_LOSS ||
                    focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
                ) {
                    onFocusLost()
                }
            }
            .build()
        focusRequest = req
        return manager.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun abandonAudioFocus() {
        val req = focusRequest ?: return
        focusRequest = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioManager?.abandonAudioFocusRequest(req)
        }
    }

    private fun writeWavHeaderPlaceholder(out: FileOutputStream) {
        out.write(ByteArray(44))
    }

    private fun patchWavHeader(file: File, pcmDataLen: Long) {
        val totalDataLen = pcmDataLen + 36L
        val byteRate = (SAMPLE_RATE * 2).toLong()
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(totalDataLen.toInt())
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // PCM chunk size
            putShort(1) // PCM format
            putShort(1) // Mono
            putInt(SAMPLE_RATE)
            putInt(byteRate.toInt())
            putShort(2) // Block align
            putShort(16) // Bits per sample
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(pcmDataLen.toInt())
        }.array()

        RandomAccessFile(file, "rw").use { raf ->
            raf.seek(0)
            raf.write(header)
        }
    }
}
