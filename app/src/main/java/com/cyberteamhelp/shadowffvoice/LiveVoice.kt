package com.cyberteamhelp.shadowffvoice

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.AudioManager
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sqrt

/**
 * Live voice changer monitor: microphone -> granular pitch-shift -> speaker.
 * Nothing is recorded to disk or uploaded; audio exists only in a small
 * in-memory ring buffer while running. Non-root Android cannot inject this
 * into another app's / call's microphone uplink — it plays through the
 * speaker, so headphones are strongly recommended to avoid feedback.
 */
object LiveVoiceChanger {
    @Volatile var running = false
        private set
    @Volatile var level = 0f
        private set
    @Volatile var pitchFactor = 1.65f
    /** Game Mic Mode: low-latency, loud speaker output + noise gate so the
     *  game's own (already-on) microphone picks up the converted voice.
     *  This is acoustic pickup, NOT injection into the game mic uplink. */
    @Volatile var gameMicMode = false
        private set
    /** Call Mic Mode (Messenger/WhatsApp/imo): same low-latency acoustic
     *  path as Game Mic, tuned for speakerphone calls. NOT injection. */
    @Volatile var callMicMode = false
        private set
    /** User gain for live output (0.5..2.5), persisted by UI. */
    @Volatile var gain = 1.35f
    /** Auto speaker volume percent in game/call mode. */
    @Volatile var speakerPercent = 92
    // Session generation: a stopped session's thread may still be exiting
    // when a new one starts (stop -> start from Game Mic button). Its
    // cleanup must not kill the new session or restore its volume.
    @Volatile private var generation = 0
    private var thread: Thread? = null
    private val main = Handler(Looper.getMainLooper())
    private val listeners = mutableListOf<(Boolean) -> Unit>()

    fun addListener(l: (Boolean) -> Unit) { if (l !in listeners) listeners.add(l) }
    fun removeListener(l: (Boolean) -> Unit) { listeners.remove(l) }
    private fun notifyState() {
        val r = running
        main.post { listeners.toList().forEach { try { it(r) } catch (e: Exception) { } } }
    }

    /** Returns false if the mic could not be opened (permission / busy). */
    @SuppressLint("MissingPermission")
    fun start(ctx: Context, gameMic: Boolean = false, callMic: Boolean = false): Boolean {
        if (running) return true
        // Wait briefly for a previous session to release mic/speaker,
        // otherwise AudioRecord can fail with "mic busy" on quick restart.
        try { thread?.join(700) } catch (e: Exception) { }
        if (running) return true
        val gen = ++generation
        val effects = mutableListOf<android.media.audiofx.AudioEffect>()
        var savedMusicVolume = -1
        var audioManager: AudioManager? = null
        gameMicMode = gameMic || callMic
        callMicMode = callMic
        pitchFactor = livePitch()
        val sampleRate = 44100
        val minIn = AudioRecord.getMinBufferSize(
            sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val minOut = AudioTrack.getMinBufferSize(
            sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minIn <= 0 || minOut <= 0) return false
        val record = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION, sampleRate,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                if (gameMic) maxOf(minIn, sampleRate / 10) else maxOf(minIn * 2, sampleRate / 2)
            )
        } catch (e: Exception) { return false }
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            try { record.release() } catch (e: Exception) { }
            return false
        }
        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(sampleRate)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
                )
                .setBufferSizeInBytes(if (gameMic) maxOf(minOut, sampleRate / 10) else maxOf(minOut * 2, sampleRate / 2))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                .build()
        } catch (e: Exception) {
            try { record.release() } catch (ex: Exception) { }
            return false
        }
        // Echo/noise control on the capture session (device permitting).
        try {
            val sid = record.audioSessionId
            if (AcousticEchoCanceler.isAvailable()) AcousticEchoCanceler.create(sid)?.apply { enabled = true; effects.add(this) }
            if (NoiseSuppressor.isAvailable()) NoiseSuppressor.create(sid)?.apply { enabled = true; effects.add(this) }
            if (AutomaticGainControl.isAvailable()) AutomaticGainControl.create(sid)?.apply { enabled = true; effects.add(this) }
        } catch (e: Exception) { }
        if (gameMic) {
            // Loud speaker output so the game mic hears the converted voice;
            // previous media volume is restored on stop.
            try {
                val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                audioManager = am
                savedMusicVolume = am.getStreamVolume(AudioManager.STREAM_MUSIC)
                val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                am.setStreamVolume(AudioManager.STREAM_MUSIC, (max * speakerPercent / 100f).toInt().coerceAtLeast(1), 0)
            } catch (e: Exception) { }
            try { track.setVolume(1.0f) } catch (e: Exception) { }
        }
        running = true
        notifyState()
        thread = Thread {
            try {
                runLoop(record, track, sampleRate, gen)
            } catch (e: Exception) {
            } finally {
                try { record.stop() } catch (e: Exception) { }
                try { record.release() } catch (e: Exception) { }
                try { track.stop() } catch (e: Exception) { }
                try { track.release() } catch (e: Exception) { }
                effects.forEach { try { it.release() } catch (e: Exception) { } }
                // Restore this session's saved volume only.
                try {
                    if (savedMusicVolume >= 0)
                        audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, savedMusicVolume, 0)
                } catch (e: Exception) { }
                if (gen == generation) {
                    level = 0f
                    if (running) { running = false; notifyState() }
                }
            }
        }.apply { isDaemon = true; name = "live-voice-changer"; start() }
        return true
    }

    fun stop() {
        if (!running) return
        running = false
        generation++
        notifyState()
        // Thread exits on its next read/write cycle, releases devices and
        // restores the media volume it saved.
    }

    fun refreshPitch() { pitchFactor = livePitch() }

    /** Live pitch: female presets stay natural-human (max ~1.45) instead of
     *  chipmunk; cartoon presets may go higher. */
    private fun livePitch(): Float {
        val base = SoundEngine.preset.pitch * SoundEngine.pitch
        val cap = when (SoundEngine.presetId) {
            "human_girl" -> 1.32f
            "sweet_girl", "cute_girl" -> 1.5f
            else -> 2.2f
        }
        return base.coerceIn(0.4f, cap)
    }

    /**
     * Granular pitch shift: Hann-windowed grains (1024 samples) resampled by
     * the pitch factor, overlap-added every 256 samples. Read position
     * advances at real-time rate, so duration/latency stay constant.
     */
    private fun runLoop(record: AudioRecord, track: AudioTrack, sampleRate: Int, gen: Int) {
        val ringSize = 32768
        val ring = FloatArray(ringSize)
        var writePos = 0L
        val game = gameMicMode
        val grain = if (game) 384 else 1024
        val hop = if (game) 128 else 256
        val lag = if (game) 2048L else 6144L // call/game ~46 ms, normal ~140 ms
        var gateGain = 0f // noise-gate smoothing (game/call mode)
        var noiseFloor = 0.004f // adaptive gate floor
        var lpState = 0f // formant-ish low-pass state (softens chipmunk edge)
        val female = SoundEngine.preset.female
        var readPos = -lag
        val window = FloatArray(grain) { i ->
            (0.5 - 0.5 * cos(2.0 * PI * i / (grain - 1))).toFloat()
        }
        val ola = FloatArray(grain)
        val inBuf = ShortArray(hop * 2)
        val outBuf = ShortArray(hop)
        record.startRecording()
        track.play()
        while (running && gen == generation) {
            val n = record.read(inBuf, 0, inBuf.size)
            if (n <= 0) {
                if (n == AudioRecord.ERROR_INVALID_OPERATION || n == AudioRecord.ERROR_BAD_VALUE) break
                continue
            }
            var sumSq = 0.0
            for (i in 0 until n) {
                val s = inBuf[i] / 32768f
                ring[((writePos + i) % ringSize).toInt()] = s
                sumSq += (s * s).toDouble()
            }
            writePos += n
            level = sqrt(sumSq / n).toFloat().coerceIn(0f, 1f)
            // Keep the read head a fixed lag behind the write head.
            val target = writePos - lag
            if (abs(readPos - target) > sampleRate / 2) readPos = target
            // Emit grains while enough input is buffered ahead of readPos.
            while (running && gen == generation && readPos + (grain * 2.5f).toLong() < writePos) {
                val pitch = pitchFactor
                for (i in 0 until grain) {
                    val src = readPos + (i * pitch).toLong()
                    val frac = (i * pitch) - (i * pitch).toLong()
                    val a = ring[((src % ringSize + ringSize) % ringSize).toInt()]
                    val b = ring[(((src + 1) % ringSize + ringSize) % ringSize).toInt()]
                    ola[i] += (a + (b - a) * frac) * window[i]
                }
                // Noise gate (game mode): silence between words so the game
                // mic does not pick up speaker hiss / feedback build-up.
                if (game) {
                    // Adaptive gate: learn room noise, open only for speech.
                    if (level < noiseFloor * 1.6f) noiseFloor += (level - noiseFloor) * 0.02f
                    val threshold = maxOf(0.009f, noiseFloor * 2.6f)
                    val target = if (level > threshold) 1f else 0f
                    gateGain += (target - gateGain) * if (target > gateGain) 0.45f else 0.12f
                } else gateGain = 1f
                val outGain = SoundEngine.volume * gain * (if (game) 1.55f else 1.0f) * gateGain
                for (i in 0 until hop) {
                    // Overlapping Hann grains sum to ~2.0; scale down + soft clip.
                    var v = ola[i] * 0.5f * outGain
                    if (female) {
                        // Formant-ish smoothing: gentle low-pass + presence
                        // keeps shifted female voice human, not squeaky.
                        lpState += (v - lpState) * 0.62f
                        v = lpState * 0.82f + v * 0.38f
                    }
                    v = v / (1f + abs(v) * (if (game) 0.5f else 0.35f))
                    outBuf[i] = (v.coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                }
                System.arraycopy(ola, hop, ola, 0, grain - hop)
                ola.fill(0f, grain - hop, grain)
                readPos += hop
                var written = 0
                while (running && gen == generation && written < hop) {
                    val w = track.write(outBuf, written, hop - written)
                    if (w <= 0) break
                    written += w
                }
            }
        }
    }
}

/**
 * Hold-to-talk speech recognition (Bengali / English). Recognized text is
 * handed back to the UI, which shows it and speaks it in the selected
 * preset. Uses the device recognition service; no audio is saved by us.
 */
class HoldToTalk(
    private val ctx: Context,
    private val onPartial: (String) -> Unit,
    private val onFinal: (String) -> Unit,
    private val onError: (String) -> Unit
) {
    private var recognizer: SpeechRecognizer? = null
    @Volatile var listening = false
        private set

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(ctx)

    fun start(langTag: String) {
        if (listening) return
        if (!isAvailable()) { onError("এই ফোনে স্পিচ রিকগনিশন সার্ভিস নেই"); return }
        try {
            destroyRecognizer()
            val sr = SpeechRecognizer.createSpeechRecognizer(ctx)
            recognizer = sr
            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) { onPartial("শুনছি... বলো 🎤") }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onError(error: Int) {
                    listening = false
                    val msg = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH -> "কথা বুঝতে পারিনি, আবার চেষ্টা করো"
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "কোনো কথা শোনা যায়নি"
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "মাইক পারমিশন লাগবে"
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                            "নেটওয়ার্ক লাগবে (অনলাইন রিকগনিশন)"
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "রিকগনাইজার ব্যস্ত, একটু পরে চেষ্টা করো"
                        SpeechRecognizer.ERROR_AUDIO -> "মাইক থেকে অডিও পাওয়া যায়নি"
                        SpeechRecognizer.ERROR_CLIENT -> "রিকগনিশন বন্ধ হয়েছে, আবার চেষ্টা করো"
                        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                        SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                            "এই ভাষার ভয়েস রিকগনিশন ফোনে নেই — English বেছে দেখো"
                        SpeechRecognizer.ERROR_TOO_MANY_REQUESTS -> "অনেকবার চেষ্টা হয়েছে, একটু পরে আবার করো"
                        else -> "রিকগনিশন এরর ($error)"
                    }
                    onError(msg)
                }
                override fun onResults(results: Bundle?) {
                    listening = false
                    val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val text = list?.firstOrNull()?.trim().orEmpty()
                    if (text.isNotEmpty()) onFinal(text) else onError("কথা বুঝতে পারিনি, আবার চেষ্টা করো")
                }
                override fun onPartialResults(partial: Bundle?) {
                    val list = partial?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val text = list?.firstOrNull()?.trim().orEmpty()
                    if (text.isNotEmpty()) onPartial(text)
                }
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, langTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, langTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            }
            listening = true
            sr.startListening(intent)
        } catch (e: Exception) {
            listening = false
            onError("রিকগনিশন চালু হয়নি: ${e.message ?: "অজানা এরর"}")
        }
    }

    fun stop() {
        try { recognizer?.stopListening() } catch (e: Exception) { }
    }

    fun cancel() {
        listening = false
        try { recognizer?.cancel() } catch (e: Exception) { }
        destroyRecognizer()
    }

    private fun destroyRecognizer() {
        try { recognizer?.destroy() } catch (e: Exception) { }
        recognizer = null
    }
}
