package com.example.media

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.min

data class VoiceRecordingState(
    val isRecording: Boolean = false,
    val elapsedMs: Long = 0L,
    val amplitudeNormalized: Float = 0f,
)

data class VoicePlaybackState(
    val playingMessageId: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val progress: Float = 0f,
)

data class RecordedVoiceResult(
    val file: File,
    val durationMs: Long,
)

class VoiceAudioController(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _recordingState = MutableStateFlow(VoiceRecordingState())
    val recordingState: StateFlow<VoiceRecordingState> = _recordingState.asStateFlow()

    private val _playbackState = MutableStateFlow(VoicePlaybackState())
    val playbackState: StateFlow<VoicePlaybackState> = _playbackState.asStateFlow()

    private var recorder: MediaRecorder? = null
    private var activeRecordingFile: File? = null
    private var recordingStartMs: Long = 0L
    private var recordingTickerJob: Job? = null

    private var mediaPlayer: MediaPlayer? = null
    private var playbackTickerJob: Job? = null
    private var currentPath: String? = null

    fun startRecording(onMaxDurationReached: ((RecordedVoiceResult) -> Unit)? = null): Boolean {
        if (_recordingState.value.isRecording) return true
        stopPlayback()

        return try {
            val voiceDir = File(context.filesDir, "voice_notes").apply { mkdirs() }
            val outFile = File(voiceDir, "voice_${System.currentTimeMillis()}.m4a")
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioChannels(1)
            mr.setAudioSamplingRate(22050)
            mr.setAudioEncodingBitRate(32000)
            mr.setMaxDuration(MAX_RECORDING_MS.toInt())
            mr.setOutputFile(outFile.absolutePath)
            mr.prepare()
            mr.start()

            recorder = mr
            activeRecordingFile = outFile
            recordingStartMs = System.currentTimeMillis()
            _recordingState.value = VoiceRecordingState(isRecording = true, elapsedMs = 0L, amplitudeNormalized = 0.1f)

            recordingTickerJob?.cancel()
            recordingTickerJob = scope.launch {
                while (isActive && _recordingState.value.isRecording) {
                    val elapsed = System.currentTimeMillis() - recordingStartMs
                    val rawAmp = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)
                    val normalized = min(1f, rawAmp / 18_000f).coerceAtLeast(0.08f)
                    _recordingState.value = VoiceRecordingState(
                        isRecording = true,
                        elapsedMs = elapsed,
                        amplitudeNormalized = normalized,
                    )
                    if (elapsed >= MAX_RECORDING_MS) {
                        val completed = stopAndSave()
                        if (completed != null) {
                            onMaxDurationReached?.invoke(completed)
                        }
                        break
                    }
                    delay(80L)
                }
            }
            true
        } catch (_: Throwable) {
            cleanupFailedRecorder()
            false
        }
    }

    fun stopAndSave(): RecordedVoiceResult? {
        recordingTickerJob?.cancel()
        recordingTickerJob = null
        val mr = recorder ?: return null
        val file = activeRecordingFile
        val durationMs = (System.currentTimeMillis() - recordingStartMs).coerceAtLeast(0L)

        recorder = null
        activeRecordingFile = null
        _recordingState.value = VoiceRecordingState()

        val stoppedCleanly = runCatching {
            mr.stop()
            true
        }.getOrDefault(false)
        runCatching { mr.release() }

        if (!stoppedCleanly || file == null || !file.exists() || durationMs < MIN_VALID_MS || file.length() < 256L) {
            runCatching { file?.delete() }
            return null
        }
        return RecordedVoiceResult(file = file, durationMs = durationMs)
    }

    fun cancelRecording() {
        recordingTickerJob?.cancel()
        recordingTickerJob = null
        val mr = recorder
        val file = activeRecordingFile
        recorder = null
        activeRecordingFile = null
        _recordingState.value = VoiceRecordingState()
        runCatching { mr?.stop() }
        runCatching { mr?.release() }
        runCatching { file?.delete() }
    }

    private fun cleanupFailedRecorder() {
        recordingTickerJob?.cancel()
        recordingTickerJob = null
        runCatching { recorder?.release() }
        runCatching { activeRecordingFile?.delete() }
        recorder = null
        activeRecordingFile = null
        _recordingState.value = VoiceRecordingState()
    }

    fun togglePlay(messageId: String, filePath: String) {
        val current = _playbackState.value
        val player = mediaPlayer
        if (current.playingMessageId == messageId && currentPath == filePath && player != null) {
            if (player.isPlaying) {
                runCatching { player.pause() }
                playbackTickerJob?.cancel()
                _playbackState.value = current.copy(isPlaying = false)
            } else {
                runCatching { player.start() }
                _playbackState.value = current.copy(isPlaying = true)
                startPlaybackTicker(messageId)
            }
            return
        }

        stopPlayback()
        val file = File(filePath)
        if (!file.exists()) return

        runCatching {
            val mp = MediaPlayer()
            mp.setDataSource(file.absolutePath)
            mp.prepare()
            val totalMs = mp.duration.toLong().coerceAtLeast(1L)
            mp.setOnCompletionListener {
                stopPlayback()
            }
            mp.start()
            mediaPlayer = mp
            currentPath = filePath
            _playbackState.value = VoicePlaybackState(
                playingMessageId = messageId,
                isPlaying = true,
                positionMs = 0L,
                durationMs = totalMs,
                progress = 0f,
            )
            startPlaybackTicker(messageId)
        }.onFailure {
            stopPlayback()
        }
    }

    fun seekTo(messageId: String, fraction: Float) {
        val player = mediaPlayer ?: return
        if (_playbackState.value.playingMessageId != messageId) return
        val total = player.duration.coerceAtLeast(1)
        val targetMs = (total * fraction.coerceIn(0f, 1f)).toInt()
        runCatching { player.seekTo(targetMs) }
        _playbackState.value = _playbackState.value.copy(
            positionMs = targetMs.toLong(),
            progress = fraction.coerceIn(0f, 1f),
        )
    }

    private fun startPlaybackTicker(messageId: String) {
        playbackTickerJob?.cancel()
        playbackTickerJob = scope.launch {
            while (isActive) {
                val player = mediaPlayer ?: break
                val isPlayingNow = runCatching { player.isPlaying }.getOrDefault(false)
                if (!isPlayingNow) break
                val pos = runCatching { player.currentPosition.toLong() }.getOrDefault(0L)
                val dur = runCatching { player.duration.toLong() }.getOrDefault(1L).coerceAtLeast(1L)
                _playbackState.value = VoicePlaybackState(
                    playingMessageId = messageId,
                    isPlaying = true,
                    positionMs = pos,
                    durationMs = dur,
                    progress = (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f),
                )
                delay(85L)
            }
        }
    }

    fun stopPlayback() {
        playbackTickerJob?.cancel()
        playbackTickerJob = null
        runCatching { mediaPlayer?.stop() }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
        currentPath = null
        _playbackState.value = VoicePlaybackState()
    }

    fun release() {
        cancelRecording()
        stopPlayback()
        scope.cancel()
    }

    companion object {
        const val MAX_RECORDING_MS = 90_000L
        const val MIN_VALID_MS = 450L

        fun formatDurationMs(durationMs: Long): String {
            val totalSeconds = (durationMs.coerceAtLeast(0L) / 1000L).toInt()
            val mins = totalSeconds / 60
            val secs = totalSeconds % 60
            return "%d:%02d".format(mins, secs)
        }
    }
}
