package com.cyberteamhelp.shadowffvoice

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.io.File
import java.util.Locale

/** Shared playback engine: on-device TTS for phrases + MediaPlayer for imported clips. */
object SoundEngine {
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var player: MediaPlayer? = null
    private val main = Handler(Looper.getMainLooper())
    var volume = 0.9f
    var loop = false
    var pitch = 1.0f   // user fine-tune multiplier
    var rate = 1.0f    // user fine-tune multiplier
    var presetId = "normal"
    var myVoiceGate = false
    var lastPlayed: String = ""
    @Volatile var isPlaying = false
        private set

    private val listeners = mutableListOf<(Boolean, String) -> Unit>()
    fun addListener(l: (Boolean, String) -> Unit) { if (l !in listeners) listeners.add(l) }
    fun removeListener(l: (Boolean, String) -> Unit) { listeners.remove(l) }
    private fun notifyState() {
        val p = isPlaying; val t = lastPlayed
        main.post { listeners.toList().forEach { try { it(p, t) } catch (e: Exception) { } } }
    }
    private fun setPlaying(v: Boolean) { isPlaying = v; notifyState() }

    val preset: VoicePreset get() = Presets.byId(presetId)
    // legacy compat
    var effect: String
        get() = presetId
        set(v) { presetId = when (v) { "bright" -> "cute_girl"; else -> v } }

    fun loadFromPrefs(ctx: Context) {
        val p = ctx.getSharedPreferences("cth", Context.MODE_PRIVATE)
        volume = p.getFloat("volume", 0.9f)
        pitch = p.getFloat("pitch", 1.0f)
        rate = p.getFloat("rate", 1.0f)
        presetId = p.getString("preset", null) ?: when (p.getString("effect", "normal")) {
            "bright" -> "cute_girl"; else -> p.getString("effect", "normal") ?: "normal"
        }
        loop = p.getBoolean("loop", false)
        myVoiceGate = p.getBoolean("gate", false)
    }

    fun init(ctx: Context) {
        if (tts != null) return
        tts = TextToSpeech(ctx.applicationContext) { status -> ttsReady = status == TextToSpeech.SUCCESS }
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) { setPlaying(true) }
            override fun onDone(id: String?) { setPlaying(false) }
            @Deprecated("deprecated") override fun onError(id: String?) { setPlaying(false) }
            override fun onError(id: String?, code: Int) { setPlaying(false) }
        })
    }

    fun play(ctx: Context, clip: Clip) {
        init(ctx)
        stopInternal()
        lastPlayed = clip.title
        // record recent
        try {
            val p = ctx.getSharedPreferences("cth", Context.MODE_PRIVATE)
            val old = (p.getString("recent", "") ?: "").split(",").filter { it.isNotEmpty() && it != clip.id }
            p.edit().putString("recent", (listOf(clip.id) + old).take(24).joinToString(",")).apply()
        } catch (e: Exception) { }
        if (clip.isCustom) {
            val f = File(ClipStore.clipsDir(ctx), clip.fileName)
            if (!f.exists()) return
            try {
                player = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
                    )
                    setDataSource(f.absolutePath)
                    isLooping = loop
                    setVolume(volume, volume)
                    setOnCompletionListener {
                        if (!loop) { it.release(); if (player === it) player = null; setPlaying(false) }
                    }
                    setOnErrorListener { _, _, _ -> setPlaying(false); true }
                    prepare(); start()
                }
                setPlaying(true)
            } catch (e: Exception) { player = null; setPlaying(false) }
        } else {
            speakTextInternal(clip.text, clip.lang, clip.id)
        }
    }

    /** Speak arbitrary (typed / recognized) text in the selected preset. */
    fun speakText(ctx: Context, text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        init(ctx)
        stopInternal()
        lastPlayed = trimmed.take(48)
        val lang = if (trimmed.any { it in '\u0980'..'\u09FF' }) "bn" else "en"
        speakTextInternal(trimmed, lang, "live_" + System.currentTimeMillis())
    }

    private fun speakTextInternal(text: String, lang: String, utteranceId: String) {
            val t = tts ?: return
            val locale = if (lang == "en") Locale.US else Locale("bn", "BD")
            val r = t.setLanguage(locale)
            if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) t.setLanguage(Locale.US)
            // Girl/cartoon presets: prefer a female voice if the engine exposes one
            try {
                val wantFemale = presetId in listOf("cute_girl", "sweet_girl", "baby", "cartoon_cat", "cartoon_mouse")
                val voices = t.voices
                if (voices != null && wantFemale) {
                    val v = voices.firstOrNull {
                        it.locale.language == locale.language &&
                        (it.name.contains("female", true) || it.name.contains("f00", true) ||
                         it.name.contains("-f-", true) || it.name.contains("woman", true))
                    }
                    if (v != null) t.voice = v
                }
            } catch (e: Exception) { }
            t.setPitch((preset.pitch * pitch).coerceIn(0.3f, 2.5f))
            t.setSpeechRate((preset.rate * rate).coerceIn(0.4f, 2.0f))
            val params = Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume) }
            setPlaying(true)
            t.speak(text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
    }

    private fun stopInternal() {
        try { tts?.stop() } catch (e: Exception) { }
        try { player?.stop(); player?.release() } catch (e: Exception) { }
        player = null
    }

    fun stop() {
        stopInternal()
        setPlaying(false)
    }

    fun setVolumeAll(v: Float) {
        volume = v
        try { player?.setVolume(v, v) } catch (e: Exception) { }
    }
}
