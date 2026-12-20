package com.example.media

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

class VoiceAudioManager(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var currentFile: File? = null
    private var startTimeMs: Long = 0L

    private var player: MediaPlayer? = null
    private val _playingMessageId = MutableStateFlow<String?>(null)
    val playingMessageId: StateFlow<String?> = _playingMessageId.asStateFlow()

    fun startRecording(): File {
        stopRecording()
        val outFile = File(context.cacheDir, "voice_${System.currentTimeMillis()}.m4a")
        val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        mr.setAudioSource(MediaRecorder.AudioSource.MIC)
        mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        mr.setAudioEncodingBitRate(96_000)
        mr.setAudioSamplingRate(44_100)
        mr.setOutputFile(outFile.absolutePath)
        mr.prepare()
        mr.start()
        recorder = mr
        currentFile = outFile
        startTimeMs = System.currentTimeMillis()
        return outFile
    }

    fun getMaxAmplitudeNormalized(): Float {
        return try {
            val amp = recorder?.maxAmplitude ?: 0
            (amp / 32767f).coerceIn(0.05f, 1f)
        } catch (_: Exception) {
            0.1f
        }
    }

    fun stopRecording(): Pair<File, Long>? {
        val file = currentFile ?: return null
        val duration = (System.currentTimeMillis() - startTimeMs).coerceAtLeast(500L)
        try {
            recorder?.stop()
        } catch (_: Exception) {
            file.delete()
            recorder?.release()
            recorder = null
            currentFile = null
            return null
        }
        recorder?.release()
        recorder = null
        currentFile = null
        return file to duration
    }

    fun cancelRecording() {
        try {
            recorder?.stop()
        } catch (_: Exception) {
        }
        recorder?.release()
        recorder = null
        currentFile?.delete()
        currentFile = null
    }

    fun togglePlayUrl(messageId: String, url: String) {
        if (_playingMessageId.value == messageId) {
            stopPlayback()
            return
        }
        stopPlayback()
        try {
            val mp = MediaPlayer().apply {
                setDataSource(url)
                setOnPreparedListener {
                    it.start()
                    _playingMessageId.value = messageId
                }
                setOnCompletionListener {
                    _playingMessageId.value = null
                    it.release()
                }
                setOnErrorListener { mediaPlayer, _, _ ->
                    _playingMessageId.value = null
                    mediaPlayer.release()
                    true
                }
                prepareAsync()
            }
            player = mp
        } catch (_: Exception) {
            _playingMessageId.value = null
        }
    }

    fun stopPlayback() {
        try {
            player?.stop()
        } catch (_: Exception) {
        }
        player?.release()
        player = null
        _playingMessageId.value = null
    }
}
