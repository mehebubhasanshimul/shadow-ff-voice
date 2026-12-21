package com.cyberteamhelp.shadowffvoice

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Bundle
import android.speech.tts.TextToSpeech
import java.io.File
import java.util.Locale

/** Shared playback engine: on-device TTS for phrases + MediaPlayer for imported clips. */
object SoundEngine {
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var player: MediaPlayer? = null
    var volume = 0.9f
    var loop = false
    var pitch = 1.0f
    var rate = 1.0f
    var effect = "normal" // normal | robot | deep | bright
    var myVoiceGate = false
    var lastPlayed: String = ""

    fun init(ctx: Context) {
        if (tts != null) return
        tts = TextToSpeech(ctx.applicationContext) { status -> ttsReady = status == TextToSpeech.SUCCESS }
    }

    private fun effectPitch(): Float = when (effect) {
        "robot" -> pitch * 0.65f
        "deep" -> pitch * 0.55f
        "bright" -> pitch * 1.6f
        else -> pitch
    }
    private fun effectRate(): Float = when (effect) {
        "robot" -> rate * 0.85f
        "deep" -> rate * 0.9f
        "bright" -> rate * 1.1f
        else -> rate
    }

    fun play(ctx: Context, clip: Clip) {
        init(ctx)
        stop()
        lastPlayed = clip.title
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
                    setOnCompletionListener { if (!loop) { it.release(); if (player === it) player = null } }
                    prepare(); start()
                }
            } catch (e: Exception) { player = null }
        } else {
            val t = tts ?: return
            val locale = if (clip.lang == "en") Locale.US else Locale("bn", "BD")
            val r = t.setLanguage(locale)
            if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) t.setLanguage(Locale.US)
            t.setPitch(effectPitch().coerceIn(0.3f, 2.5f))
            t.setSpeechRate(effectRate().coerceIn(0.4f, 2.0f))
            val params = Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume) }
            t.speak(clip.text, TextToSpeech.QUEUE_FLUSH, params, clip.id)
        }
    }

    fun stop() {
        try { tts?.stop() } catch (e: Exception) { }
        try { player?.stop(); player?.release() } catch (e: Exception) { }
        player = null
    }

    fun setVolumeAll(v: Float) {
        volume = v
        try { player?.setVolume(v, v) } catch (e: Exception) { }
    }
}
