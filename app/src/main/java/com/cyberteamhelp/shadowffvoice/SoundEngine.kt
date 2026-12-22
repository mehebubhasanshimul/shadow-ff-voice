package com.cyberteamhelp.shadowffvoice

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import java.io.File
import java.util.Locale

/** Shared playback engine: on-device TTS for phrases + MediaPlayer for imported clips. */
object SoundEngine {
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var ttsFailed = false
    // Utterance requested before TTS finished initialising (first tap right
    // after app start) — spoken as soon as the engine is ready instead of
    // being silently lost.
    private var pending: Triple<String, String, String>? = null
    @Volatile private var stopRequested = false
    private var lastTtsText = ""
    private var lastTtsLang = "bn"
    private var chunksLeft = 0
    private var player: MediaPlayer? = null
    private val main = Handler(Looper.getMainLooper())
    var volume = 0.9f
    var loop = false
    var pitch = 1.0f   // user fine-tune multiplier
    var rate = 1.0f    // user fine-tune multiplier
    var presetId = "normal"
    var myVoiceGate = false
    var lastPlayed: String = ""
    /** Name of the system voice actually selected (shown in Settings). */
    @Volatile var selectedVoiceName: String = ""
        private set
    /** True when Bengali TTS data is missing on this phone. */
    @Volatile var voiceDataMissing: Boolean = false
        private set
    @Volatile var ttsIsReady: Boolean = false
        private set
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
        tts = TextToSpeech(ctx.applicationContext) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            ttsIsReady = ttsReady
            ttsFailed = !ttsReady
            if (ttsReady) try {
                tts?.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            } catch (e: Exception) { }
            val p = pending; pending = null
            if (p != null) {
                if (ttsReady) speakTextInternal(p.first, p.second, p.third)
                else { lastPlayed = "⚠️ এই ফোনে TTS ভয়েস ইঞ্জিন পাওয়া যায়নি"; setPlaying(false) }
            }
        }
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) { setPlaying(true) }
            override fun onDone(id: String?) {
                if (chunksLeft > 0) chunksLeft--
                // Loop toggle also repeats TTS phrases, not only audio clips.
                if (loop && !stopRequested && chunksLeft == 0 && lastTtsText.isNotEmpty()) {
                    speakTextInternal(lastTtsText, lastTtsLang, id ?: "loop")
                } else if (chunksLeft == 0) setPlaying(false)
            }
            @Deprecated("deprecated") override fun onError(id: String?) { chunksLeft = 0; setPlaying(false) }
            override fun onError(id: String?, code: Int) { chunksLeft = 0; setPlaying(false) }
        })
    }

    fun play(ctx: Context, clip: Clip) {
        init(ctx)
        stopInternal()
        stopRequested = false
        lastPlayed = clip.title
        // record recent (preset previews are not real clips)
        if (clip.id != "preview") try {
            val p = ctx.getSharedPreferences("cth", Context.MODE_PRIVATE)
            val old = (p.getString("recent", "") ?: "").split(",").filter { it.isNotEmpty() && it != clip.id }
            p.edit().putString("recent", (listOf(clip.id) + old).take(24).joinToString(",")).apply()
        } catch (e: Exception) { }
        if (clip.isCustom) {
            val f = File(ClipStore.clipsDir(ctx), clip.fileName)
            if (!f.exists()) {
                lastPlayed = "⚠️ ক্লিপ ফাইল পাওয়া যায়নি: " + clip.title
                setPlaying(false); return
            }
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
                    setOnErrorListener { mp, _, _ ->
                        try { mp.release() } catch (e: Exception) { }
                        if (player === mp) player = null
                        lastPlayed = "⚠️ এই ক্লিপটা বাজানো যায়নি"
                        setPlaying(false); true
                    }
                    prepare(); start()
                }
                setPlaying(true)
            } catch (e: Exception) {
                player = null
                lastPlayed = "⚠️ এই ক্লিপটা বাজানো যায়নি"
                setPlaying(false)
            }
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
        stopRequested = false
        lastPlayed = trimmed.take(48)
        val lang = if (trimmed.any { it in '\u0980'..'\u09FF' }) "bn" else "en"
        speakTextInternal(trimmed, lang, "live_" + System.currentTimeMillis())
    }

    private fun speakTextInternal(text: String, lang: String, utteranceId: String) {
            val t = tts ?: return
            if (!ttsReady) {
                if (ttsFailed) {
                    lastPlayed = "⚠️ এই ফোনে TTS ভয়েস ইঞ্জিন পাওয়া যায়নি"
                    setPlaying(false)
                } else {
                    pending = Triple(text, lang, utteranceId)
                    setPlaying(true)
                }
                return
            }
            lastTtsText = text; lastTtsLang = lang
            val locale = if (lang == "en") Locale.US else Locale("bn", "BD")
            val r = t.setLanguage(locale)
            voiceDataMissing = (r == TextToSpeech.LANG_MISSING_DATA ||
                r == TextToSpeech.LANG_NOT_SUPPORTED) && lang != "en"
            if (voiceDataMissing) t.setLanguage(Locale.US)
            // Pick the BEST system voice: for female presets score every
            // voice (female markers, exact locale bn-BD/en-US, quality,
            // local/offline preferred, not-installed rejected) instead of
            // taking the first female-looking name.
            try {
                val wantFemale = preset.female
                val voices = t.voices
                if (voices != null && voices.isNotEmpty()) {
                    val v = voices.maxByOrNull { voiceScore(it, locale, wantFemale) }
                    if (v != null && voiceScore(v, locale, wantFemale) > 0) {
                        t.voice = v
                        selectedVoiceName = v.name + " (" + v.locale.toLanguageTag() + ")"
                    }
                }
            } catch (e: Exception) { }
            t.setPitch((preset.pitch * pitch).coerceIn(0.3f, 2.5f))
            t.setSpeechRate((preset.rate * rate).coerceIn(0.4f, 2.0f))
            val params = Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume) }
            // Natural delivery: sentence chunks with a short silence between
            // them (SSML-like pauses) instead of one robotic run-on.
            val chunks = chunkText(naturalize(text))
            chunksLeft = chunks.size
            setPlaying(true)
            chunks.forEachIndexed { i, chunk ->
                val mode = if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
                val rr = t.speak(chunk, mode, params, utteranceId + "_" + i)
                if (rr == TextToSpeech.ERROR) { chunksLeft = 0; setPlaying(false) }
                if (i < chunks.size - 1) {
                    try { t.playSilentUtterance(190L, TextToSpeech.QUEUE_ADD, "pause_" + i) }
                    catch (e: Exception) { }
                }
            }
    }

    /** Score a system TTS voice for our purpose; higher = better. */
    private fun voiceScore(v: Voice, locale: Locale, wantFemale: Boolean): Int {
        val feats = try { v.features } catch (e: Exception) { null }
        if (feats != null && feats.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) return -1000
        var score = 0
        val name = v.name.lowercase()
        // Language match is the biggest factor.
        when {
            v.locale.language == locale.language && v.locale.country == locale.country -> score += 60
            v.locale.language == locale.language -> score += 45
            v.locale.language == "en" -> score += 8
            else -> return -500
        }
        val female = isFemale(name)
        if (wantFemale) score += if (female) 50 else -35
        else score += if (female) -10 else 15
        // Prefer offline/local voices: instant, works in calls/games.
        if (!v.isNetworkConnectionRequired) score += 18 else score -= 12
        // Engine-reported quality (100..500) and latency.
        score += (try { v.quality } catch (e: Exception) { 300 }) / 25
        score -= (try { v.latency } catch (e: Exception) { 300 }) / 60
        if (name.contains("local")) score += 6
        return score
    }

    /** Add natural pauses/punctuation so TTS does not sound robotic. */
    private fun naturalize(text: String): String {
        var t = text.trim().replace(Regex("\\s+"), " ")
        // Short breath after commas/semicolons, longer after sentence ends.
        t = t.replace(",", ", ").replace(";", "; ")
        if (t.isNotEmpty() && t.last() !in ".!?।…") t += "।"
        return t
    }

    /** Speak a natural female-voice test sentence (Settings/Voice tab). */
    fun previewFemaleVoice(ctx: Context) {
        val old = presetId
        presetId = "human_girl"
        speakText(ctx, "আসসালামু আলাইকুম। আমি তোমার অরিজিনাল হিউম্যান মহিলা কণ্ঠ। কেমন শোনাচ্ছে, বলো তো?")
        presetId = old
    }

    private fun isFemale(name: String): Boolean {
        val n = name.lowercase()
        return n.contains("female") || n.contains("woman") || n.contains("girl") ||
            n.contains("#f") || n.contains("-f-") || n.contains("_f_") ||
            n.contains("f00") || n.contains("f01") || n.contains("f02") ||
            // Well-known Google female voice codes (en-us-x-sfg/tpf/iod etc.)
            n.contains("sfg") || n.contains("tpf") || n.contains("iod") ||
            n.contains("bda") || n.contains("bnf")
    }

    private fun chunkText(text: String, max: Int = 900): List<String> {
        // Sentence-level chunks give natural pauses between sentences.
        if (text.length <= max) {
            val parts = text.split(Regex("(?<=[.!?।])\\s+")).map { it.trim() }.filter { it.isNotEmpty() }
            if (parts.size > 1) return parts
            return listOf(text)
        }
        if (text.length <= max) return listOf(text)
        val out = mutableListOf<String>()
        var rest = text
        while (rest.length > max) {
            var cut = rest.lastIndexOfAny(charArrayOf('\u0964', '.', '!', '?', '\n'), max)
            if (cut < max / 3) cut = rest.lastIndexOf(' ', max)
            if (cut < max / 3) cut = max
            out.add(rest.substring(0, cut + 1).trim())
            rest = rest.substring(cut + 1).trim()
        }
        if (rest.isNotEmpty()) out.add(rest)
        return out.filter { it.isNotEmpty() }
    }

    private fun stopInternal() {
        stopRequested = true
        pending = null
        chunksLeft = 0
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
