package com.example.bt_sendit

import android.Manifest
import android.content.pm.PackageManager
import android.media.*
import android.media.audiofx.*
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*

class MainActivity : AppCompatActivity() {
    private lateinit var audioRecord: AudioRecord
    private lateinit var audioTrack: AudioTrack

    // DSP effects
    private var echoCanceler: AcousticEchoCanceler? = null
    private var noiseSuppressor: NoiseSuppressor? = null
    private var gainControl: AutomaticGainControl? = null

    private var streamingJob: Job? = null

    private lateinit var tvStatus: TextView
    private lateinit var btnToggle: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvStatus = findViewById(R.id.tvStatus)
        btnToggle = findViewById(R.id.btnToggle)

        requestPermissions()

        btnToggle.setOnClickListener {
            if (streamingJob == null) startStreaming() else stopStreaming()
        }
    }

    private fun requestPermissions() {
        val perms = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            perms += Manifest.permission.BLUETOOTH_CONNECT
        }
        val needed = perms.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (needed.isNotEmpty()) {
            permissionLauncher.launch(needed.toTypedArray())
        }
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        // handle permission results here if needed
    }

    private fun startStreaming() {
        tvStatus.text = "Status: Streaming"
        btnToggle.text = "Stop Streaming"

        val sampleRate = 44100
        val bufSize = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )

        // Use VOICE_COMMUNICATION for enabling DSP effects
        audioRecord = AudioRecord(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufSize
        )

        val sessionId = audioRecord.audioSessionId

        // ✅ Enable Acoustic Echo Canceler
        if (AcousticEchoCanceler.isAvailable()) {
            echoCanceler = AcousticEchoCanceler.create(sessionId)
            echoCanceler?.enabled = true
        }

        // ✅ Enable Noise Suppressor
        if (NoiseSuppressor.isAvailable()) {
            noiseSuppressor = NoiseSuppressor.create(sessionId)
            noiseSuppressor?.enabled = true
        }

        // ✅ Enable Automatic Gain Control
        if (AutomaticGainControl.isAvailable()) {
            gainControl = AutomaticGainControl.create(sessionId)
            gainControl?.enabled = true
        }

        audioTrack = AudioTrack(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build(),
            AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(sampleRate)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build(),
            bufSize,
            AudioTrack.MODE_STREAM,
            AudioManager.AUDIO_SESSION_ID_GENERATE
        )

        audioRecord.startRecording()
        audioTrack.play()

        streamingJob = CoroutineScope(Dispatchers.IO).launch {
            val buffer = ByteArray(bufSize)
            while (isActive) {
                val read = audioRecord.read(buffer, 0, buffer.size)
                if (read > 0) {
                    audioTrack.write(buffer, 0, read)
                }
            }
        }
    }

    private fun stopStreaming() {
        streamingJob?.cancel()
        streamingJob = null

        if (::audioRecord.isInitialized) {
            audioRecord.stop()
            audioRecord.release()
        }

        if (::audioTrack.isInitialized) {
            audioTrack.stop()
            audioTrack.release()
        }

        // Release DSP effects
        echoCanceler?.release()
        noiseSuppressor?.release()
        gainControl?.release()

        echoCanceler = null
        noiseSuppressor = null
        gainControl = null

        tvStatus.text = "Status: Idle"
        btnToggle.text = "Start Streaming"
    }

    override fun onDestroy() {
        super.onDestroy()
        stopStreaming()
    }
}
