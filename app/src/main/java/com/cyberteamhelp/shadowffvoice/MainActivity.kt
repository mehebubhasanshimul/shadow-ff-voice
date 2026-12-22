package com.cyberteamhelp.shadowffvoice

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private var category = "সব"
    private var query = ""
    private lateinit var grid: GridView
    private lateinit var chipRow: LinearLayout
    private lateinit var presetRow: LinearLayout
    private lateinit var themeRow: LinearLayout
    private lateinit var statusLabel: TextView
    private lateinit var overlayBtn: android.widget.Button
    private lateinit var wave: WaveView
    private lateinit var presetDesc: TextView
    private lateinit var liveInput: EditText
    private lateinit var liveStatus: TextView
    private lateinit var changerBtn: android.widget.Button
    private lateinit var gameMicBtn: android.widget.Button
    private lateinit var callMicBtn: android.widget.Button
    private lateinit var voiceInfoLabel: TextView
    private lateinit var holdBtn: android.widget.Button
    private var liveLang = "bn-BD"
    private var pendingMicAction: String? = null
    private var savedLiveText = ""
    private var currentTab = 0
    private val pageViews = mutableListOf<View>()
    private val navBtns = mutableListOf<android.widget.Button>()
    private lateinit var homeStatus: TextView
    private lateinit var homePresetRow: LinearLayout
    private lateinit var emptyLabel: TextView
    private lateinit var countLabel: TextView
    private val holdToTalkDelegate = lazy {
        HoldToTalk(this,
            onPartial = { t -> if (::liveStatus.isInitialized) liveStatus.text = "🎤 $t" },
            onFinal = { t ->
                if (::liveInput.isInitialized) {
                    liveInput.setText(t); liveInput.setSelection(t.length)
                }
                if (::liveStatus.isInitialized) liveStatus.text = "✅ শুনেছি: $t"
                if (prefs.getBoolean("liveAutoSpeak", true)) SoundEngine.speakText(this, t)
            },
            onError = { msg -> if (::liveStatus.isInitialized) liveStatus.text = "⚠️ $msg" })
    }
    private val holdToTalk: HoldToTalk get() = holdToTalkDelegate.value
    private val changerListener: (Boolean) -> Unit = { running ->
        if (::changerBtn.isInitialized) updateChangerUi(running)
    }

    private val prefs by lazy { getSharedPreferences("cth", MODE_PRIVATE) }
    private fun favs(): MutableSet<String> =
        (prefs.getStringSet("favs", emptySet()) ?: emptySet()).toMutableSet()
    private fun recentIds(): List<String> =
        (prefs.getString("recent", "") ?: "").split(",").filter { it.isNotEmpty() }

    private val soundListener: (Boolean, String) -> Unit = { playing, title ->
        if (::wave.isInitialized) wave.playing = playing
        if (::statusLabel.isInitialized) {
            if (playing) statusLabel.text = "🎤 বাজছে: $title"
            else if (title.startsWith("⚠️")) statusLabel.text = title
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SoundEngine.init(this)
        SoundEngine.loadFromPrefs(this)
        Ui.themeId = prefs.getString("theme", "neon") ?: "neon"
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 10)
        }
        immersive()
        liveLang = prefs.getString("liveLang", "bn-BD") ?: "bn-BD"
        setContentView(buildUi())
        SoundEngine.addListener(soundListener)
        LiveVoiceChanger.addListener(changerListener)
        LiveVoiceChanger.gain = prefs.getFloat("liveGain", 1.35f)
        refresh()
        maybeShowOnboarding()
        UpdateChecker.checkOnOpen(this)
    }

    /** First-run 3-step onboarding so testers understand it in seconds. */
    private fun maybeShowOnboarding() {
        if (prefs.getBoolean("onboarded_v26", false)) return
        prefs.edit().putBoolean("onboarded_v26", true).apply()
        AlertDialog.Builder(this)
            .setTitle("👋 Shadow FF Voice-এ স্বাগতম!")
            .setMessage(
                "৩ ধাপে শুরু করো (নিচে 🏠 হোম / 🎤 ভয়েস / 🔴 লাইভ / ⚙️ সেটিংস ট্যাব আছে):\n\n" +
                "১) 🫧 ওভারলে চালু করো — পারমিশন চাইলে 'অন্য অ্যাপের উপরে দেখাও' অনুমতি দাও। গেম/কল/Messenger/imo/WhatsApp-এর উপরে লোগো বাবল ভেসে থাকবে।\n\n" +
                "২) 🎭 প্রিসেট বেছে নাও (Cute Girl / Cartoon ইত্যাদি), তারপর যেকোনো ফ্রেজ কার্ডে ট্যাপ করলেই সেই ভয়েসে বাজবে। 🔴 Live Voice-এ নিজের কথা লিখে বা মাইকে বলেও শোনাতে পারবে।\n\n" +
                "৩) 🎮 গেমে টিমকে শোনাতে Game Mic Mode: গেমের মাইক ON রেখে বাবল থেকে Game Mic চালু করে স্বাভাবিকভাবে কথা বলো — বদলানো ভয়েস স্পিকার দিয়ে বাজবে, গেমের মাইক সেটা ধরবে।\n\n" +
                "সৎ তথ্য: নন-রুট ফোনে কল/গেমের মাইক লাইনে সরাসরি অডিও ঢোকানো যায় না — সব সাউন্ড স্পিকার দিয়ে বাজে, কাছের মাইক ধরে। তাই স্পিকার খোলা ও ফোন কাছে রাখলে সবচেয়ে ভালো ফল পাবে।"
            )
            .setPositiveButton("শুরু করো 🚀", null)
            .setNegativeButton("পুরো গাইড") { _, _ -> showGuide() }
            .show()
    }

    override fun onDestroy() {
        SoundEngine.removeListener(soundListener)
        LiveVoiceChanger.removeListener(changerListener)
        // Only touch the recognizer if it was ever created.
        if (holdToTalkDelegate.isInitialized())
            try { holdToTalk.cancel() } catch (e: Exception) { }
        if (!RunningState.overlayOn) LiveVoiceChanger.stop()
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_MIC) {
            val granted = grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED
            if (granted) {
                when (pendingMicAction) {
                    "changer" -> startChanger(false)
                    "gamemic" -> startChanger(true)
                    "callmic" -> startChanger(true, true)
                    "hold" -> toast("মাইক অনুমতি পেয়েছি — এখন বাটন চেপে ধরে বলো")
                }
            } else toast("মাইক পারমিশন ছাড়া Live Voice চলবে না")
            pendingMicAction = null
        }
    }

    private fun ensureMic(action: String): Boolean {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) return true
        pendingMicAction = action
        requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQ_MIC)
        return false
    }

    private fun startChanger(gameMic: Boolean, callMic: Boolean = false) {
        SoundEngine.stop()
        if (LiveVoiceChanger.start(this, gameMic, callMic)) {
            liveStatus.text = if (callMic)
                "📞 CALL MIC LIVE — Messenger/WhatsApp/imo কলে স্পিকারফোন ON রাখো, হেডফোন খুলে ফেলো, " +
                SoundEngine.preset.name + " মহিলা কণ্ঠ স্পিকার দিয়ে বাজবে, ফোনের মাইক সেটাই ধরে অপর পাশে শোনাবে। শান্ত জায়গায় থাকো!"
            else if (gameMic)
                "🎮 GAME MIC LIVE — গেমে মাইক ON রাখো, স্বাভাবিকভাবে কথা বলো। " + SoundEngine.preset.name +
                " ভয়েস স্পিকার দিয়ে জোরে বাজবে, গেমের মাইক সেটাই ধরবে। হেডফোন নয়, স্পিকার খোলা রাখো!"
            else "🔴 LIVE — মাইক চালু, " + SoundEngine.preset.name + " ভয়েসে স্পিকারে বাজছে (হেডফোন ব্যবহার করো)"
        } else liveStatus.text = "⚠️ মাইক খোলা যায়নি — পারমিশন/অন্য অ্যাপ মাইক ব্যবহার করছে কিনা দেখো"
        updateChangerUi(LiveVoiceChanger.running)
    }

    private fun updateChangerUi(running: Boolean) {
        changerBtn.text = if (running && !LiveVoiceChanger.gameMicMode) "🔴 Live Changer বন্ধ করো" else "🎧 Live Voice Changer চালু করো"
        if (::gameMicBtn.isInitialized)
            gameMicBtn.text = if (running && LiveVoiceChanger.gameMicMode && !LiveVoiceChanger.callMicMode) "🔴 Game Mic Mode বন্ধ করো" else "🎮 Game Mic Mode চালু করো"
        if (::callMicBtn.isInitialized)
            callMicBtn.text = if (running && LiveVoiceChanger.callMicMode) "🔴 Call Mic বন্ধ করো" else "📞 Call Mic (Messenger/WhatsApp) চালু করো"
        if (!running && ::liveStatus.isInitialized && liveStatus.text.toString().startsWith("🔴"))
            liveStatus.text = "Live Changer বন্ধ।"
    }

    override fun onResume() {
        super.onResume()
        immersive()
        if (::overlayBtn.isInitialized) updateOverlayBtn()
        if (::grid.isInitialized) refresh()
    }

    /** Full-display immersive: content edge-to-edge, bars transient on swipe. */
    private fun immersive() {
        try {
            window.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
            if (Build.VERSION.SDK_INT >= 30) {
                window.setDecorFitsSystemWindows(false)
                window.insetsController?.let {
                    it.hide(WindowInsets.Type.navigationBars())
                    it.systemBarsBehavior =
                        WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                }
            } else {
                @Suppress("DEPRECATION")
                window.decorView.systemUiVisibility =
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            }
        } catch (e: Exception) { }
    }

    private fun saveSettings() {
        prefs.edit()
            .putFloat("volume", SoundEngine.volume)
            .putFloat("pitch", SoundEngine.pitch)
            .putFloat("rate", SoundEngine.rate)
            .putString("preset", SoundEngine.presetId)
            .putString("effect", SoundEngine.presetId)
            .putBoolean("loop", SoundEngine.loop)
            .putBoolean("gate", SoundEngine.myVoiceGate)
            .putString("theme", Ui.themeId)
            .apply()
    }

    private fun vibrate() {
        if (!prefs.getBoolean("vibrate", true)) return
        try {
            val v = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            if (Build.VERSION.SDK_INT >= 26)
                v.vibrate(VibrationEffect.createOneShot(35, VibrationEffect.DEFAULT_AMPLITUDE))
            else @Suppress("DEPRECATION") v.vibrate(35)
        } catch (e: Exception) { }
    }

    private fun allClips(): List<Clip> = Phrases.builtIn + ClipStore.custom(this)

    private fun buildUi(): FrameLayout {
        val frame = FrameLayout(this)
        // Background image (original neon gaming voice art)
        frame.addView(ImageView(this).apply {
            setImageResource(R.drawable.bg_main)
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        })
        // Dark scrim for readability
        frame.addView(View(this).apply {
            setBackgroundColor(Color.argb(150, 4, 6, 18))
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        })
        // Floating particles simulation
        frame.addView(ParticlesView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        })

        fun pageRoot(): LinearLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(this@MainActivity, 16), Ui.dp(this@MainActivity, 42),
                Ui.dp(this@MainActivity, 16), Ui.dp(this@MainActivity, 110))
        }
        val homeRoot = pageRoot()
        val voiceRoot = pageRoot()
        val liveRoot = pageRoot()
        val settingsRoot = pageRoot()
        val root = homeRoot // header + overlay live on Home

        // Banner image + animated title
        val bannerWrap = FrameLayout(this).apply {
            background = Ui.bg(Color.TRANSPARENT, Ui.dp(this@MainActivity, 22), Ui.CYAN, 1)
            clipToOutline = true
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this@MainActivity, 190))
        }
        bannerWrap.addView(ImageView(this).apply {
            contentDescription = "Shadow FF Voice ব্যানার"
            setImageResource(R.drawable.banner)
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        })
        root.addView(bannerWrap)

        val title = Ui.label(this, "SHADOW FF VOICE", 30f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            setPadding(0, Ui.dp(this@MainActivity, 14), 0, 0)
            setShadowLayer(18f, 0f, 0f, Ui.PINK)
        }
        root.addView(title)
        Ui.animateTitle(title)
        root.addView(Ui.label(this, "🎮 গেম · 📞 কল · 💬 Messenger · imo · WhatsApp — সব জায়গায় ভয়েস মজা!",
            13f, Ui.CYAN).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(this@MainActivity, 4), 0, 0) })
        // Animated emoji row
        val emojiRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            setPadding(0, Ui.dp(this@MainActivity, 8), 0, 0)
        }
        listOf("🎮", "🎤", "👧", "🐱", "😂", "💖", "🔥", "🤖").forEachIndexed { i, e ->
            val tv = Ui.label(this, e, 26f).apply {
                setPadding(Ui.dp(this@MainActivity, 6), 0, Ui.dp(this@MainActivity, 6), 0)
            }
            emojiRow.addView(tv)
            Ui.bounce(tv, i * 140L)
        }
        root.addView(emojiRow)
        root.addView(Ui.label(this, "MEHEBUB HASAN SHIMUL · CYBER TEAM HELP · v2.6.0", 11f, Ui.MUTED).apply {
            gravity = Gravity.CENTER; setPadding(0, Ui.dp(this@MainActivity, 6), 0, 0)
        })

        // Overlay control
        val overlayCard = Ui.card(this)
        overlayCard.addView(Ui.label(this, "🫧 ফ্লোটিং ওভারলে", 17f, Ui.CYAN, true))
        overlayCard.addView(Ui.label(this,
            "গেম (Free Fire ইত্যাদি), কল (imo / Messenger / WhatsApp / সিম) — সব অ্যাপের উপরে ছোট লোগো বাবল ভেসে থাকবে। ট্যাপ করলেই সাউন্ড প্যানেল খুলবে, টেনে সরানো যাবে।",
            13f, Ui.MUTED).apply { setPadding(0, Ui.dp(this@MainActivity, 6), 0, Ui.dp(this@MainActivity, 10)) })
        overlayBtn = Ui.button(this, "ওভারলে চালু করো", true)
        overlayBtn.setOnClickListener { Ui.pop(overlayBtn); toggleOverlay() }
        overlayCard.addView(overlayBtn)
        statusLabel = Ui.label(this, "", 12f, Ui.GOLD).apply {
            setPadding(0, Ui.dp(this@MainActivity, 8), 0, 0)
        }
        overlayCard.addView(statusLabel)
        root.addView(overlayCard)

        // Home: status + quick actions
        val homeCard = Ui.card(this)
        homeCard.addView(Ui.label(this, "🏠 হোম", 17f, Ui.CYAN, true))
        homeStatus = Ui.label(this, "", 12f, Ui.GOLD).apply {
            setPadding(0, Ui.dp(this@MainActivity, 6), 0, Ui.dp(this@MainActivity, 10))
        }
        homeCard.addView(homeStatus)
        val quickRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        quickRow.addView(Ui.button(this, "🎮 Game Mic", true).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(0, 0, Ui.dp(this@MainActivity, 8), 0)
            }
            setOnClickListener {
                Ui.pop(this); vibrate(); switchTab(2)
                if (LiveVoiceChanger.running && LiveVoiceChanger.gameMicMode) LiveVoiceChanger.stop()
                else if (ensureMic("gamemic")) { LiveVoiceChanger.stop(); startChanger(true) }
            }
        })
        quickRow.addView(Ui.button(this, "📞 Call Mic", true).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(0, 0, Ui.dp(this@MainActivity, 8), 0)
            }
            setOnClickListener {
                Ui.pop(this); vibrate(); switchTab(2)
                if (LiveVoiceChanger.running && LiveVoiceChanger.callMicMode) LiveVoiceChanger.stop()
                else if (ensureMic("callmic")) { LiveVoiceChanger.stop(); startChanger(true, true) }
            }
        })
        quickRow.addView(Ui.button(this, "🔴 Live Voice").apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { Ui.pop(this); vibrate(); switchTab(2) }
        })
        homeCard.addView(quickRow)
        homeCard.addView(Ui.label(this, "🎭 প্রিসেট প্রিভিউ", 14f, Ui.TEXT, true).apply {
            setPadding(0, Ui.dp(this@MainActivity, 14), 0, Ui.dp(this@MainActivity, 8))
        })
        homePresetRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        Presets.all.forEach { pr ->
            homePresetRow.addView(Ui.chip(this, pr.emoji + " " + pr.name, SoundEngine.presetId == pr.id).apply {
                setOnClickListener {
                    SoundEngine.presetId = pr.id; saveSettings(); vibrate()
                    LiveVoiceChanger.refreshPitch(); refresh()
                    SoundEngine.play(this@MainActivity,
                        Clip("preview", pr.name, "কার্টুন", if (pr.female) "আসসালামু আলাইকুম। কেমন আছো তুমি? আমি " + pr.name + " কণ্ঠে কথা বলছি।" else "হ্যালো! আমি " + pr.name + " স্টাইল ভয়েস!", "bn"))
                }
            })
        }
        homeCard.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false; addView(homePresetRow)
        })
        homeCard.addView(Ui.label(this, "🔥 জনপ্রিয় ফ্রেজ", 14f, Ui.TEXT, true).apply {
            setPadding(0, Ui.dp(this@MainActivity, 14), 0, Ui.dp(this@MainActivity, 8))
        })
        val popRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        Phrases.builtIn.take(8).forEach { clip ->
            popRow.addView(Ui.chip(this, clip.emoji + " " + clip.title, false).apply {
                setOnClickListener { vibrate(); SoundEngine.play(this@MainActivity, clip) }
            })
        }
        homeCard.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false; addView(popRow)
        })
        homeCard.addView(Ui.button(this, "🎤 সব ভয়েস দেখো (${Phrases.builtIn.size} ফ্রেজ)").apply {
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.setMargins(0, Ui.dp(this@MainActivity, 14), 0, 0); layoutParams = lp
            setOnClickListener { Ui.pop(this); switchTab(1) }
        })
        root.addView(homeCard)

        // Voice presets
        val presetCard = Ui.card(this)
        presetCard.addView(Ui.label(this, "🎭 ভয়েস প্রিসেট (স্টাইল)", 17f, Ui.CYAN, true))
        presetDesc = Ui.label(this, "", 12f, Ui.MUTED).apply {
            setPadding(0, Ui.dp(this@MainActivity, 4), 0, 0)
        }
        presetCard.addView(presetDesc)
        presetRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, Ui.dp(this@MainActivity, 10), 0, 0)
        }
        presetCard.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false; addView(presetRow)
        })
        presetCard.addView(Ui.label(this,
            "কার্টুন/মেয়ে ভয়েসগুলো অরিজিনাল স্টাইল প্রিসেট (pitch/speed) — কোনো কপিরাইট চরিত্রের আসল ভয়েস/ক্লিপ নয়।",
            11f, Ui.MUTED).apply { setPadding(0, Ui.dp(this@MainActivity, 8), 0, 0) })
        voiceRoot.addView(presetCard)

        // Live page header
        liveRoot.addView(Ui.label(this, "🔴 লাইভ", 20f, Color.WHITE, true).apply {
            setPadding(0, 0, 0, Ui.dp(this@MainActivity, 4))
        })
        liveRoot.addView(Ui.label(this, "টাইপ করে বলো, চেপে ধরে কথা বলো, লাইভ গলা বদলাও, Game Mic চালাও।",
            13f, Ui.MUTED))
        // Live Voice: type-to-speak, hold-to-talk, live changer
        val liveCard = Ui.card(this)
        liveCard.addView(Ui.label(this, "🔴 Live Voice — লাইভ কথা বলো", 17f, Ui.PINK, true))
        liveCard.addView(Ui.label(this,
            "নিজের কথা লিখে বা মাইকে বলে সিলেক্ট করা প্রিসেট ভয়েসে (মেয়ে/কার্টুন ইত্যাদি) সাথে সাথে শোনাও। হেডফোন ব্যবহার করো, নাহলে স্পিকার-মাইক ফিডব্যাক (ইকো) হতে পারে।",
            12f, Ui.MUTED).apply { setPadding(0, Ui.dp(this@MainActivity, 6), 0, Ui.dp(this@MainActivity, 10)) })
        liveInput = EditText(this).apply {
            hint = "এখানে লেখো... যেমন: হ্যালো বন্ধু, কেমন আছো?"
            if (savedLiveText.isNotEmpty()) setText(savedLiveText)
            setHintTextColor(Ui.MUTED); setTextColor(Color.WHITE); textSize = 15f
            minLines = 2
            background = Ui.bg(Color.argb(225, 16, 26, 54), Ui.dp(this@MainActivity, 16),
                Color.parseColor("#2A3A6E"), 1)
            setPadding(Ui.dp(this@MainActivity, 14), Ui.dp(this@MainActivity, 12),
                Ui.dp(this@MainActivity, 14), Ui.dp(this@MainActivity, 12))
        }
        liveCard.addView(liveInput)
        val speakRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; setPadding(0, Ui.dp(this@MainActivity, 10), 0, 0)
        }
        speakRow.addView(Ui.button(this, "🔊 বলো (Speak)", true).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(0, 0, Ui.dp(this@MainActivity, 8), 0)
            }
            setOnClickListener {
                Ui.pop(this); vibrate()
                val t = liveInput.text.toString().trim()
                if (t.isEmpty()) toast("আগে কিছু লেখো") else SoundEngine.speakText(this@MainActivity, t)
            }
        })
        speakRow.addView(Ui.button(this, "মুছো").apply {
            setOnClickListener { liveInput.setText("") }
        })
        liveCard.addView(speakRow)
        // Language + auto-speak
        val langRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(0, Ui.dp(this@MainActivity, 12), 0, 0)
        }
        lateinit var bnChip: TextView
        lateinit var enChip: TextView
        fun refreshLangChips() {
            bnChip.background = if (liveLang == "bn-BD") Ui.accentGradient(Ui.dp(this@MainActivity, 20))
                else Ui.bg(Ui.CARD, Ui.dp(this@MainActivity, 20), Color.parseColor("#2A3A6E"), 1)
            enChip.background = if (liveLang == "en-US") Ui.accentGradient(Ui.dp(this@MainActivity, 20))
                else Ui.bg(Ui.CARD, Ui.dp(this@MainActivity, 20), Color.parseColor("#2A3A6E"), 1)
            bnChip.setTextColor(if (liveLang == "bn-BD") Color.WHITE else Ui.MUTED)
            enChip.setTextColor(if (liveLang == "en-US") Color.WHITE else Ui.MUTED)
        }
        bnChip = Ui.chip(this, "🇧🇩 বাংলা", liveLang == "bn-BD").apply {
            setOnClickListener { liveLang = "bn-BD"; prefs.edit().putString("liveLang", liveLang).apply(); refreshLangChips() }
        }
        enChip = Ui.chip(this, "🌍 English", liveLang == "en-US").apply {
            setOnClickListener { liveLang = "en-US"; prefs.edit().putString("liveLang", liveLang).apply(); refreshLangChips() }
        }
        langRow.addView(bnChip); langRow.addView(enChip)
        langRow.addView(Switch(this).apply {
            text = "সাথে সাথে বলো"; setTextColor(Color.WHITE); textSize = 13f
            isChecked = prefs.getBoolean("liveAutoSpeak", true)
            setOnCheckedChangeListener { _, on -> prefs.edit().putBoolean("liveAutoSpeak", on).apply() }
        })
        liveCard.addView(langRow)
        holdBtn = Ui.button(this, "🎤 চেপে ধরে বলো (Hold to Talk)", true).apply {
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.setMargins(0, Ui.dp(this@MainActivity, 12), 0, 0); layoutParams = lp
            setOnTouchListener { v, ev ->
                when (ev.action) {
                    MotionEvent.ACTION_DOWN -> {
                        if (ensureMic("hold")) {
                            LiveVoiceChanger.stop()
                            text = "🔴 শুনছি... ছেড়ে দিলে থামবে"
                            liveStatus.text = "🎤 শুনছি... বলো"
                            holdToTalk.start(liveLang)
                        }
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        text = "🎤 চেপে ধরে বলো (Hold to Talk)"
                        holdToTalk.stop()
                        v.performClick()
                        true
                    }
                    else -> false
                }
            }
        }
        liveCard.addView(holdBtn)
        liveCard.addView(Ui.label(this,
            "'সাথে সাথে বলো' বন্ধ রাখলে শোনা লেখা উপরে আসবে — এডিট করে নিজে Speak চাপতে পারবে।",
            11f, Ui.MUTED).apply { setPadding(0, Ui.dp(this@MainActivity, 6), 0, 0) })
        changerBtn = Ui.button(this, "🎧 Live Voice Changer চালু করো").apply {
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.setMargins(0, Ui.dp(this@MainActivity, 12), 0, 0); layoutParams = lp
            setOnClickListener {
                Ui.pop(this); vibrate()
                if (LiveVoiceChanger.running) LiveVoiceChanger.stop()
                else if (ensureMic("changer")) startChanger(false)
            }
        }
        liveCard.addView(changerBtn)
        gameMicBtn = Ui.button(this, "🎮 Game Mic Mode চালু করো", true).apply {
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.setMargins(0, Ui.dp(this@MainActivity, 10), 0, 0); layoutParams = lp
            setOnClickListener {
                Ui.pop(this); vibrate()
                if (LiveVoiceChanger.running && LiveVoiceChanger.gameMicMode) LiveVoiceChanger.stop()
                else if (ensureMic("gamemic")) { LiveVoiceChanger.stop(); startChanger(true) }
            }
        }
        liveCard.addView(gameMicBtn)
        callMicBtn = Ui.button(this, "📞 Call Mic (Messenger/WhatsApp) চালু করো", true).apply {
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.setMargins(0, Ui.dp(this@MainActivity, 10), 0, 0); layoutParams = lp
            setOnClickListener {
                Ui.pop(this); vibrate()
                if (LiveVoiceChanger.running && LiveVoiceChanger.callMicMode) LiveVoiceChanger.stop()
                else if (ensureMic("callmic")) { LiveVoiceChanger.stop(); startChanger(true, true) }
            }
        }
        liveCard.addView(callMicBtn)
        liveCard.addView(Ui.label(this,
            "📞 Messenger/WhatsApp/imo কল গাইড: ১) Human Girl প্রিসেট বেছে নাও ২) ওভারলে বাবল চালু করো ৩) কল দিয়ে স্পিকারফোন (লাউডস্পিকার) ON করো, হেডফোন খুলে ফেলো ৪) বাবল থেকে এক ট্যাপে 📞 Live Mic চালু করে স্বাভাবিকভাবে কথা বলো — মহিলা কণ্ঠ স্পিকার দিয়ে বাজবে, ফোনের মাইক ধরে অপর পাশে যাবে। শান্ত জায়গায়, ফোন মুখের কাছে রাখো। সৎ তথ্য: নন-রুটে কলের মাইক লাইনে সরাসরি অডিও ঢোকানো যায় না — এটা স্পিকার→মাইক পিকআপ, ১০০% গ্যারান্টি নেই, নিজের আসল গলাও কিছুটা যেতে পারে।",
            11f, Ui.MUTED).apply { setPadding(0, Ui.dp(this@MainActivity, 8), 0, 0) })
        liveCard.addView(sliderRow("Live Gain",
            ((LiveVoiceChanger.gain - 0.5f) * 50).toInt().coerceIn(0, 100)) { p ->
            LiveVoiceChanger.gain = 0.5f + p / 50f
            prefs.edit().putFloat("liveGain", LiveVoiceChanger.gain).apply()
        })
        // Female voice test + selected voice info + voice-data download
        val voiceTestRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; setPadding(0, Ui.dp(this@MainActivity, 10), 0, 0)
        }
        voiceTestRow.addView(Ui.button(this, "👩 মহিলা কণ্ঠ টেস্ট", true).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(0, 0, Ui.dp(this@MainActivity, 8), 0)
            }
            setOnClickListener {
                Ui.pop(this); vibrate()
                SoundEngine.previewFemaleVoice(this@MainActivity)
                voiceInfoLabel.text = voiceInfoText()
            }
        })
        voiceTestRow.addView(Ui.button(this, "ভয়েস ডেটা ডাউনলোড").apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                try { startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)) }
                catch (e: Exception) {
                    try { startActivity(Intent("com.android.settings.TTS_SETTINGS")) }
                    catch (ex: Exception) { toast("TTS সেটিংস খোলা যায়নি") }
                }
            }
        })
        liveCard.addView(voiceTestRow)
        voiceInfoLabel = Ui.label(this, voiceInfoText(), 11f, Ui.GOLD).apply {
            setPadding(0, Ui.dp(this@MainActivity, 8), 0, 0)
        }
        liveCard.addView(voiceInfoLabel)
        liveCard.addView(Ui.label(this,
            "🎮 Game Mic Mode গাইড: ১) প্রিসেট বেছে নাও (মেয়ে/কার্টুন) ২) ওভারলে বাবল চালু করে গেম খোলো ৩) গেমের ভয়েস চ্যাটে মাইক ON রাখো ৪) বাবল → Live Voice → 🎮 Game Mic চালু করে স্বাভাবিকভাবে কথা বলো — বদলানো ভয়েস স্পিকার দিয়ে জোরে বাজবে আর গেমের মাইক সেটাই ধরে টিমকে শোনাবে। Phrase Mode: গেম মাইক ON রেখে 🎤 চেপে ধরে বললেও প্রিসেট ভয়েসে ফিরে বাজবে। সৎ তথ্য: নন-রুটে গেমের মাইক লাইনে সরাসরি অডিও ঢোকানো যায় না (ভার্চুয়াল মাইক লাগে, root/system ছাড়া হয় না) — এটা স্পিকার→গেম মাইক পিকআপ, তাই স্পিকার খোলা ও ফোন কাছে রাখো, নিজের আসল গলাও কিছুটা যেতে পারে।",
            11f, Ui.MUTED).apply { setPadding(0, Ui.dp(this@MainActivity, 8), 0, 0) })
        liveStatus = Ui.label(this, "", 12f, Ui.GOLD).apply {
            setPadding(0, Ui.dp(this@MainActivity, 10), 0, 0)
        }
        liveCard.addView(liveStatus)
        liveCard.addView(Ui.label(this,
            "⚠️ সৎ তথ্য: নন-রুট ফোনে লাইভ বদলানো ভয়েস কল/গেমের মাইক লাইনে সরাসরি ঢোকানো যায় না — স্পিকারে বাজবে, কাছের মাইক ধরতে পারে। হেডফোন ছাড়া ফিডব্যাক হতে পারে। কোনো রেকর্ডিং সেভ বা আপলোড হয় না।",
            11f, Ui.MUTED).apply { setPadding(0, Ui.dp(this@MainActivity, 8), 0, 0) })
        liveRoot.addView(liveCard)

        // Search
        val search = EditText(this).apply {
            hint = "🔍 সাউন্ড খুঁজো... (${Phrases.builtIn.size}+ ফ্রেজ)"
            if (query.isNotEmpty()) setText(query)
            setHintTextColor(Ui.MUTED); setTextColor(Color.WHITE); textSize = 15f
            background = Ui.bg(Color.argb(225, 16, 26, 54), Ui.dp(this@MainActivity, 16),
                Color.parseColor("#2A3A6E"), 1)
            setPadding(Ui.dp(this@MainActivity, 16), Ui.dp(this@MainActivity, 12),
                Ui.dp(this@MainActivity, 16), Ui.dp(this@MainActivity, 12))
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.setMargins(0, Ui.dp(this@MainActivity, 14), 0, 0); layoutParams = lp
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) { query = s?.toString()?.trim() ?: ""; refreshGrid() }
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
        }
        voiceRoot.addView(Ui.label(this, "🎤 ভয়েস লাইব্রেরি", 20f, Color.WHITE, true).apply {
            setPadding(0, 0, 0, Ui.dp(this@MainActivity, 4))
        })
        voiceRoot.addView(search)

        chipRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        voiceRoot.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false; addView(chipRow)
            setPadding(0, Ui.dp(this@MainActivity, 12), 0, 0)
        })

        countLabel = Ui.label(this, "", 12f, Ui.GOLD, true).apply {
            setPadding(0, Ui.dp(this@MainActivity, 12), 0, 0)
        }
        voiceRoot.addView(countLabel)
        emptyLabel = Ui.label(this, "", 14f, Ui.MUTED).apply {
            gravity = Gravity.CENTER
            setPadding(Ui.dp(this@MainActivity, 16), Ui.dp(this@MainActivity, 26),
                Ui.dp(this@MainActivity, 16), Ui.dp(this@MainActivity, 26))
            background = Ui.bg(Color.argb(200, 16, 26, 54), Ui.dp(this@MainActivity, 16),
                Color.parseColor("#2A3A6E"), 1)
            visibility = View.GONE
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.setMargins(0, Ui.dp(this@MainActivity, 10), 0, 0); layoutParams = lp
        }
        voiceRoot.addView(emptyLabel)
        grid = GridView(this).apply {
            numColumns = 3
            horizontalSpacing = Ui.dp(this@MainActivity, 9)
            verticalSpacing = Ui.dp(this@MainActivity, 9)
            setPadding(0, Ui.dp(this@MainActivity, 12), 0, 0)
            isNestedScrollingEnabled = false
        }
        voiceRoot.addView(grid)

        // Playback controls + wave visualizer
        val playCard = Ui.card(this)
        playCard.addView(Ui.label(this, "🎚️ প্লেব্যাক কন্ট্রোল", 17f, Ui.CYAN, true))
        wave = WaveView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this@MainActivity, 64))
        }
        playCard.addView(wave)
        playCard.addView(sliderRow("ভলিউম", (SoundEngine.volume * 100).toInt()) {
            SoundEngine.setVolumeAll(it / 100f); saveSettings()
        })
        playCard.addView(sliderRow("Pitch", ((SoundEngine.pitch - 0.5f) * 100).toInt()) {
            SoundEngine.pitch = 0.5f + it / 100f; saveSettings()
        })
        playCard.addView(sliderRow("Speed", ((SoundEngine.rate - 0.5f) * 100).toInt()) {
            SoundEngine.rate = 0.5f + it / 100f; saveSettings()
        })
        val rowBtns = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        rowBtns.addView(Ui.button(this, "⏹ Stop", true).apply {
            setOnClickListener { Ui.pop(this); SoundEngine.stop() }
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        rowBtns.addView(Switch(this).apply {
            text = "Loop"; setTextColor(Color.WHITE); isChecked = SoundEngine.loop
            setPadding(Ui.dp(this@MainActivity, 16), 0, 0, 0)
            setOnCheckedChangeListener { _, on -> SoundEngine.loop = on; saveSettings() }
        })
        playCard.addView(rowBtns)
        playCard.addView(Ui.label(this, "লং-প্রেস করলে পছন্দে যোগ/বাদ, নিজের ক্লিপ হলে ডিলিট অপশন আসবে।",
            11f, Ui.MUTED).apply { setPadding(0, Ui.dp(this@MainActivity, 8), 0, 0) })
        voiceRoot.addView(playCard)

        settingsRoot.addView(Ui.label(this, "⚙️ সেটিংস", 20f, Color.WHITE, true).apply {
            setPadding(0, 0, 0, Ui.dp(this@MainActivity, 4))
        })
        // Permissions card
        val permCard = Ui.card(this)
        permCard.addView(Ui.label(this, "🔐 পারমিশন", 17f, Ui.CYAN, true))
        permCard.addView(Ui.label(this,
            "ওভারলে: " + if (Settings.canDrawOverlays(this)) "✅ দেওয়া আছে" else "❌ দেওয়া নেই" +
            "\nমাইক: " + if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) "✅ দেওয়া আছে" else "❌ দেওয়া নেই" +
            "\nনোটিফিকেশন: " + if (Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) "✅ দেওয়া আছে" else "❌ দেওয়া নেই",
            13f, Ui.MUTED).apply { setPadding(0, Ui.dp(this@MainActivity, 6), 0, Ui.dp(this@MainActivity, 10)) })
        val permRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        permRow.addView(Ui.button(this, "ওভারলে অনুমতি", true).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(0, 0, Ui.dp(this@MainActivity, 8), 0)
            }
            setOnClickListener {
                try { startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))) }
                catch (e: Exception) { toast("সেটিংস খোলা যায়নি") }
            }
        })
        permRow.addView(Ui.button(this, "মাইক অনুমতি").apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { ensureMic("hold") }
        })
        permCard.addView(permRow)
        permCard.addView(Ui.button(this, "অ্যাপ সেটিংস (ব্যাটারি/অটোস্টার্টসহ)").apply {
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.setMargins(0, Ui.dp(this@MainActivity, 9), 0, 0); layoutParams = lp
            setOnClickListener {
                try { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) }
                catch (e: Exception) { toast("সেটিংস খোলা যায়নি") }
            }
        })
        settingsRoot.addView(permCard)

        // Settings: theme, vibration, bubble
        val setCard = Ui.card(this)
        setCard.addView(Ui.label(this, "⚙️ সেটিংস ও থিম", 17f, Ui.CYAN, true))
        themeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, Ui.dp(this@MainActivity, 10), 0, 0)
        }
        setCard.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false; addView(themeRow)
        })
        setCard.addView(switchRow("ভাইব্রেশন", prefs.getBoolean("vibrate", true)) { on ->
            prefs.edit().putBoolean("vibrate", on).apply(); if (on) vibrate()
        })
        setCard.addView(sliderRow("বাবল সাইজ",
            prefs.getInt("bubbleSize", 62).coerceIn(44, 100) - 44, 56) { p ->
            prefs.edit().putInt("bubbleSize", 44 + p).apply()
        })
        setCard.addView(sliderRow("বাবল স্বচ্ছতা",
            ((prefs.getInt("bubbleAlpha", 100).coerceIn(30, 100) - 30) * 100 / 70)) { p ->
            prefs.edit().putInt("bubbleAlpha", 30 + p * 70 / 100).apply()
        })
        setCard.addView(Ui.label(this, "বাবল সাইজ/স্বচ্ছতা ওভারলে আবার চালু করলে কার্যকর হবে।",
            11f, Ui.MUTED).apply { setPadding(0, Ui.dp(this@MainActivity, 6), 0, 0) })
        settingsRoot.addView(setCard)

        // My Voice gate (honest)
        val gateCard = Ui.card(this)
        val gateRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        gateRow.addView(Ui.label(this, "🎙️ My Voice গেট", 17f, Ui.CYAN, true).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        gateRow.addView(Switch(this).apply {
            isChecked = SoundEngine.myVoiceGate
            setOnCheckedChangeListener { _, on ->
                SoundEngine.myVoiceGate = on; saveSettings()
                if (on) toast("গেট অন: সাউন্ড স্পিকারে বাজবে, কাছের মাইক ধরতে পারে")
            }
        })
        gateCard.addView(gateRow)
        gateCard.addView(Ui.label(this,
            "সৎ তথ্য: নন-রুট Android-এ অন্য অ্যাপ/কলের মাইক লাইনে সরাসরি অডিও ঢোকানো যায় না। এই অ্যাপ সাউন্ড স্পিকার/মিডিয়া দিয়ে বাজায় — কাছের মাইক বা গেম ভয়েস চ্যাট সেটা ধরতে পারে। ফলাফল ফোনের ROM, অডিও HAL, নেটওয়ার্ক ও ক্যারিয়ার অনুযায়ী বদলাতে পারে। অন্যের কল রেকর্ড করা হয় না।",
            12f, Ui.MUTED).apply { setPadding(0, Ui.dp(this@MainActivity, 8), 0, 0) })
        settingsRoot.addView(gateCard)

        // Import / pack
        val packCard = Ui.card(this)
        packCard.addView(Ui.label(this, "🎵 নিজের ক্লিপ ও প্যাক", 17f, Ui.CYAN, true))
        packCard.addView(Ui.label(this,
            "নিজের mp3 / wav / ogg যোগ করো। কাস্টম প্যাক .sfvoice ফরম্যাটে এক্সপোর্ট/ইমপোর্ট করে বন্ধুদের পাঠাতে পারবে।",
            13f, Ui.MUTED).apply { setPadding(0, Ui.dp(this@MainActivity, 6), 0, Ui.dp(this@MainActivity, 10)) })
        packCard.addView(Ui.button(this, "অডিও ক্লিপ যোগ করো", true).apply {
            setOnClickListener { Ui.pop(this); pickAudio() }
        })
        val packRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; setPadding(0, Ui.dp(this@MainActivity, 9), 0, 0)
        }
        packRow.addView(Ui.button(this, "প্যাক এক্সপোর্ট").apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(0, 0, Ui.dp(this@MainActivity, 8), 0)
            }
            setOnClickListener { exportPack() }
        })
        packRow.addView(Ui.button(this, "প্যাক ইমপোর্ট").apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { importPack() }
        })
        packCard.addView(packRow)
        voiceRoot.addView(packCard)

        // Pack export/import also in Settings
        val setPackCard = Ui.card(this)
        setPackCard.addView(Ui.label(this, "📦 প্যাক ব্যাকআপ", 17f, Ui.CYAN, true))
        val setPackRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; setPadding(0, Ui.dp(this@MainActivity, 10), 0, 0)
        }
        setPackRow.addView(Ui.button(this, "প্যাক এক্সপোর্ট", true).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(0, 0, Ui.dp(this@MainActivity, 8), 0)
            }
            setOnClickListener { exportPack() }
        })
        setPackRow.addView(Ui.button(this, "প্যাক ইমপোর্ট").apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { importPack() }
        })
        setPackCard.addView(setPackRow)
        settingsRoot.addView(setPackCard)

        // In-app update check
        val updateCard = Ui.card(this)
        updateCard.addView(Ui.label(this, "🆕 অ্যাপ আপডেট", 17f, Ui.CYAN, true))
        updateCard.addView(Ui.label(this,
            "বর্তমান ভার্শন: v" + UpdateChecker.CURRENT_VERSION +
            "\nঅ্যাপ খুললেই নতুন ভার্শন থাকলে পপআপ আসবে — ডাউনলোড বাটনে APK নামবে।",
            13f, Ui.MUTED).apply { setPadding(0, Ui.dp(this@MainActivity, 6), 0, Ui.dp(this@MainActivity, 10)) })
        updateCard.addView(Ui.button(this, "🔄 আপডেট চেক করো", true).apply {
            setOnClickListener { Ui.pop(this); vibrate(); UpdateChecker.checkManual(this@MainActivity) }
        })
        settingsRoot.addView(updateCard)

        // Guide / battery / root / developer
        val infoCard = Ui.card(this)
        infoCard.addView(Ui.label(this, "📖 গাইড ও তথ্য", 17f, Ui.CYAN, true))
        val infoRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; setPadding(0, Ui.dp(this@MainActivity, 10), 0, 0)
        }
        infoRow.addView(Ui.button(this, "ব্যবহার গাইড").apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(0, 0, Ui.dp(this@MainActivity, 8), 0)
            }
            setOnClickListener { showGuide() }
        })
        infoRow.addView(Ui.button(this, "ব্যাটারি/অটোস্টার্ট").apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { showBatteryGuide() }
        })
        infoCard.addView(infoRow)
        infoCard.addView(Ui.button(this, "Root মোড তথ্য").apply {
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.setMargins(0, Ui.dp(this@MainActivity, 9), 0, 0); layoutParams = lp
            setOnClickListener { showRootInfo() }
        })
        // Developer card with logo
        val devRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(0, Ui.dp(this@MainActivity, 14), 0, 0)
        }
        devRow.addView(ImageView(this).apply {
            contentDescription = "Shadow FF Voice লোগো"
            setImageResource(R.drawable.logo)
            val s = Ui.dp(this@MainActivity, 56)
            layoutParams = LinearLayout.LayoutParams(s, s)
            background = Ui.bg(Color.TRANSPARENT, Ui.dp(this@MainActivity, 14))
            clipToOutline = true
        })
        devRow.addView(Ui.label(this,
            "ডেভেলপার: MEHEBUB HASAN SHIMUL\nCYBER TEAM HELP · Shadow FF Voice v2.6.0",
            12f, Ui.MUTED).apply { setPadding(Ui.dp(this@MainActivity, 12), 0, 0, 0) })
        infoCard.addView(devRow)
        settingsRoot.addView(infoCard)

        pageViews.clear(); navBtns.clear()
        listOf(homeRoot, voiceRoot, liveRoot, settingsRoot).forEach { page ->
            val sv = ScrollView(this).apply {
                isFillViewport = true
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                addView(page)
            }
            pageViews.add(sv)
            frame.addView(sv)
        }
        // Bottom navigation: Home / Voice / Live / Settings
        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(Ui.dp(this@MainActivity, 8), Ui.dp(this@MainActivity, 8),
                Ui.dp(this@MainActivity, 8), Ui.dp(this@MainActivity, 14))
            background = Ui.bg(Color.argb(238, 10, 16, 40), Ui.dp(this@MainActivity, 26),
                Color.parseColor("#2A3A6E"), 1)
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.BOTTOM
                setMargins(Ui.dp(this@MainActivity, 12), 0,
                    Ui.dp(this@MainActivity, 12), Ui.dp(this@MainActivity, 14))
            }
        }
        listOf("🏠 হোম", "🎤 ভয়েস", "🔴 লাইভ", "⚙️ সেটিংস").forEachIndexed { idx, label ->
            val b = Ui.button(this, label, idx == currentTab).apply {
                textSize = 12.5f; maxLines = 1
                setPadding(Ui.dp(this@MainActivity, 4), Ui.dp(this@MainActivity, 11),
                    Ui.dp(this@MainActivity, 4), Ui.dp(this@MainActivity, 11))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < 3) setMargins(0, 0, Ui.dp(this@MainActivity, 6), 0)
                }
                setOnClickListener { Ui.pop(this); vibrate(); switchTab(idx) }
            }
            navBtns.add(b)
            nav.addView(b)
        }
        frame.addView(nav)
        switchTab(currentTab)
        return frame
    }

    private fun voiceInfoText(): String =
        "🎙️ সিলেক্ট করা সিস্টেম ভয়েস: " +
        (SoundEngine.selectedVoiceName.ifEmpty { "প্রিসেট বাজালেই সেরা মহিলা ভয়েস অটো বেছে নেবে" }) +
        if (SoundEngine.voiceDataMissing)
            "\n⚠️ বাংলা ভয়েস ডেটা ফোনে নেই — 'ভয়েস ডেটা ডাউনলোড' চেপে বাংলা (বাংলাদেশ) ভয়েস নামাও।"
        else ""

    private fun switchRow(title: String, initial: Boolean, onChange: (Boolean) -> Unit): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(0, Ui.dp(this@MainActivity, 8), 0, 0)
        }
        row.addView(Ui.label(this, title, 14f, Ui.TEXT).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        row.addView(Switch(this).apply {
            isChecked = initial
            setOnCheckedChangeListener { _, on -> onChange(on) }
        })
        return row
    }

    private fun sliderRow(title: String, initial: Int, maxVal: Int = 100,
                          onChange: (Int) -> Unit): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(0, Ui.dp(this@MainActivity, 8), 0, 0)
        }
        row.addView(Ui.label(this, title, 13f, Ui.MUTED).apply {
            layoutParams = LinearLayout.LayoutParams(Ui.dp(this@MainActivity, 84),
                ViewGroup.LayoutParams.WRAP_CONTENT)
        })
        row.addView(SeekBar(this).apply {
            max = maxVal; progress = initial.coerceIn(0, maxVal)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) { if (fromUser) onChange(p) }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        })
        return row
    }

    private fun switchTab(idx: Int) {
        currentTab = idx
        pageViews.forEachIndexed { i, v -> v.visibility = if (i == idx) View.VISIBLE else View.GONE }
        navBtns.forEachIndexed { i, b ->
            b.background = if (i == idx) Ui.accentGradient(Ui.dp(this, 18))
                else Ui.bg(Ui.CARD, Ui.dp(this, 18), Color.parseColor("#2A3A6E"), 1)
            b.setTextColor(if (i == idx) Color.WHITE else Ui.MUTED)
        }
    }

    private fun refresh() {
        chipRow.removeAllViews()
        Phrases.categories.forEach { cat ->
            val label = (Phrases.categoryEmoji[cat] ?: "") + " " + cat
            chipRow.addView(Ui.chip(this, label, cat == category).apply {
                setOnClickListener { category = cat; refresh() }
            })
        }
        if (::homePresetRow.isInitialized) {
            homePresetRow.removeAllViews()
            Presets.all.forEach { pr ->
                homePresetRow.addView(Ui.chip(this, pr.emoji + " " + pr.name, SoundEngine.presetId == pr.id).apply {
                    setOnClickListener {
                        SoundEngine.presetId = pr.id; saveSettings(); vibrate()
                        LiveVoiceChanger.refreshPitch(); refresh()
                        SoundEngine.play(this@MainActivity,
                            Clip("preview", pr.name, "কার্টুন", if (pr.female) "আসসালামু আলাইকুম। কেমন আছো তুমি? আমি " + pr.name + " কণ্ঠে কথা বলছি।" else "হ্যালো! আমি " + pr.name + " স্টাইল ভয়েস!", "bn"))
                    }
                })
            }
        }
        presetRow.removeAllViews()
        Presets.all.forEach { p ->
            presetRow.addView(Ui.chip(this, p.emoji + " " + p.name, SoundEngine.presetId == p.id).apply {
                setOnClickListener {
                    SoundEngine.presetId = p.id; saveSettings(); vibrate(); LiveVoiceChanger.refreshPitch(); refresh()
                    // preview in selected style
                    SoundEngine.play(this@MainActivity,
                        Clip("preview", p.name, "কার্টুন", if (p.female) "আসসালামু আলাইকুম। কেমন আছো তুমি? আমি " + p.name + " কণ্ঠে কথা বলছি।" else "হ্যালো! আমি " + p.name + " স্টাইল ভয়েস!", "bn"))
                }
            })
        }
        presetDesc.text = SoundEngine.preset.emoji + " " + SoundEngine.preset.name +
            " — " + SoundEngine.preset.desc + " (pitch " + SoundEngine.preset.pitch +
            ", speed " + SoundEngine.preset.rate + ")"
        themeRow.removeAllViews()
        Ui.themes.forEach { (id, name, _) ->
            themeRow.addView(Ui.chip(this, name, Ui.themeId == id).apply {
                setOnClickListener {
                    Ui.themeId = id; saveSettings()
                    if (::liveInput.isInitialized) savedLiveText = liveInput.text.toString()
                    setContentView(buildUi()); refresh()
                    toast("থিম বদলেছে: $name")
                }
            })
        }
        refreshGrid()
        updateOverlayBtn()
        if (::homeStatus.isInitialized) homeStatus.text =
            (if (RunningState.overlayOn) "✅ ওভারলে চলছে" else "🫧 ওভারলে বন্ধ") +
            " · " + SoundEngine.preset.emoji + " " + SoundEngine.preset.name +
            " · 🎤 " + Phrases.builtIn.size + " ফ্রেজ · 🎭 " + Presets.all.size + " প্রিসেট" +
            if (LiveVoiceChanger.running) " · 🔴 LIVE" else "" 
        if (::changerBtn.isInitialized) updateChangerUi(LiveVoiceChanger.running)
    }

    private fun refreshGrid() {
        val f = favs()
        val recent = recentIds()
        val clips = allClips().filter { c ->
            val catOk = when (category) {
                "সব" -> true
                "পছন্দ" -> c.id in f
                "সাম্প্রতিক" -> c.id in recent
                else -> c.category == category
            }
            val qOk = query.isEmpty() || c.title.contains(query, true) ||
                c.text.contains(query, true) || c.category.contains(query, true)
            catOk && qOk
        }.let { list ->
            if (category == "সাম্প্রতিক") list.sortedBy { recent.indexOf(it.id) } else list
        }
        grid.adapter = ClipAdapter(this, clips, f, onLongPress = { clip -> clipMenu(clip) }) { clip ->
            vibrate()
            SoundEngine.play(this, clip)
            statusLabel.text = "🎤 বাজছে: " + clip.title
        }
        if (::countLabel.isInitialized)
            countLabel.text = (Phrases.categoryEmoji[category] ?: "") + " " + category +
                " · " + clips.size + "টি সাউন্ড"
        if (::emptyLabel.isInitialized) {
            emptyLabel.visibility = if (clips.isEmpty()) View.VISIBLE else View.GONE
            emptyLabel.text = when {
                query.isNotEmpty() -> "🔍 '" + query + "' দিয়ে কিছু পাওয়া যায়নি।\nঅন্য শব্দ লিখে দেখো।"
                category == "পছন্দ" -> "⭐ এখনো পছন্দে কিছু নেই।\nযেকোনো কার্ড লং-প্রেস করে পছন্দে যোগ করো।"
                category == "সাম্প্রতিক" -> "🕐 এখনো কিছু বাজানো হয়নি।\nএকটা কার্ডে ট্যাপ করলেই এখানে আসবে।"
                category == "আমার ক্লিপ" -> "🎵 নিজের ক্লিপ এখনো যোগ করোনি।\nনিচের 'নিজের ক্লিপ ও প্যাক' থেকে mp3/wav/ogg যোগ করো।"
                else -> "এখানে এখনো কিছু নেই।"
            }
        }
        val rows = (clips.size + 2) / 3
        val h = if (rows == 0) Ui.dp(this, 8) else rows * Ui.dp(this, 132) + (rows - 1) * Ui.dp(this, 9)
        grid.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h)
    }

    private fun clipMenu(clip: Clip) {
        val f = favs()
        val items = mutableListOf(if (clip.id in f) "⭐ পছন্দ থেকে বাদ দাও" else "⭐ পছন্দে যোগ করো")
        if (clip.isCustom) items.add("🗑️ ক্লিপ ডিলিট করো")
        AlertDialog.Builder(this)
            .setTitle(clip.emoji + " " + clip.title)
            .setItems(items.toTypedArray()) { _, which ->
                when {
                    which == 0 -> {
                        if (clip.id in f) f.remove(clip.id) else f.add(clip.id)
                        prefs.edit().putStringSet("favs", f).apply(); refresh()
                    }
                    which == 1 && clip.isCustom -> {
                        ClipStore.delete(this, clip); toast("ক্লিপ ডিলিট হয়েছে"); refresh()
                    }
                }
            }.show()
    }

    private fun updateOverlayBtn() {
        val on = RunningState.overlayOn
        overlayBtn.text = if (on) "🫧 ওভারলে বন্ধ করো" else "🫧 ওভারলে চালু করো"
        statusLabel.text = if (on) "✅ ওভারলে চলছে — গেম/কল/Messenger/imo/WhatsApp-এ যাও, বাবল দেখা যাবে"
            else if (!Settings.canDrawOverlays(this)) "প্রথমে ওভারলে পারমিশন লাগবে"
            else "ওভারলে পারমিশন দেওয়া আছে"
    }

    private fun toggleOverlay() {
        if (RunningState.overlayOn) {
            startService(Intent(this, OverlayService::class.java).setAction(OverlayService.ACTION_STOP))
            toast("ওভারলে বন্ধ হচ্ছে")
            overlayBtn.postDelayed({ updateOverlayBtn() }, 400)
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            toast("Shadow FF Voice-এর জন্য 'অন্য অ্যাপের উপরে দেখাও' অনুমতি দাও")
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")))
            return
        }
        val intent = Intent(this, OverlayService::class.java)
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent) else startService(intent)
        toast("ওভারলে চালু হয়েছে")
        overlayBtn.postDelayed({ updateOverlayBtn() }, 400)
    }

    private fun pickAudio() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE); type = "audio/*"
        }
        startActivityForResult(i, REQ_AUDIO)
    }

    private fun exportPack() {
        if (ClipStore.custom(this).isEmpty()) { toast("আগে নিজের ক্লিপ যোগ করো"); return }
        val i = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/octet-stream"
            putExtra(Intent.EXTRA_TITLE, "my-pack.sfvoice")
        }
        startActivityForResult(i, REQ_EXPORT)
    }

    private fun importPack() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE); type = "*/*"
        }
        startActivityForResult(i, REQ_IMPORT)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        when (requestCode) {
            REQ_AUDIO -> {
                val clip = ClipStore.importAudio(this, uri)
                if (clip != null) { toast("ক্লিপ যোগ হয়েছে: " + clip.title); category = "আমার ক্লিপ"; refresh() }
                else toast("এই ফরম্যাট চলবে না (mp3/wav/ogg দাও)")
            }
            REQ_EXPORT -> {
                val n = ClipStore.exportPack(this, uri)
                toast(if (n >= 0) "প্যাক এক্সপোর্ট হয়েছে ($n ক্লিপ)" else "এক্সপোর্ট ব্যর্থ")
            }
            REQ_IMPORT -> {
                val n = ClipStore.importPack(this, uri)
                if (n > 0) { toast("প্যাক ইমপোর্ট হয়েছে ($n ক্লিপ)"); category = "আমার ক্লিপ"; refresh() }
                else toast("প্যাক পড়া যায়নি — .sfvoice ফাইল দাও")
            }
        }
    }

    private fun showGuide() {
        AlertDialog.Builder(this)
            .setTitle("📖 ব্যবহার গাইড")
            .setMessage(
                "১) 'ওভারলে চালু করো' চাপো, পারমিশন চাইলে অনুমতি দাও।\n" +
                "২) গেম, কল, Messenger, imo বা WhatsApp খোলো — পাশে লোগো বাবল ভেসে থাকবে, টেনে সরাতে পারবে, ছাড়লে ধারে লেগে যাবে।\n" +
                "৩) বাবলে ট্যাপ করলে সাউন্ড প্যানেল খুলবে — প্রিসেট, ক্যাটাগরি বেছে যেকোনো কার্ডে ট্যাপ করলেই বাজবে।\n" +
                "৪) মেয়ে ভয়েস/কার্টুন প্রিসেট বেছে ফ্রেজ বাজাও — এগুলো অরিজিনাল স্টাইল, আসল চরিত্রের ভয়েস নয়।\n" +
                "৫) সার্চ, পছন্দ (লং-প্রেস) আর সাম্প্রতিক দিয়ে দ্রুত খুঁজো।\n" +
                "৬) নিজের mp3/wav/ogg ক্লিপ যোগ করে .sfvoice প্যাক বানিয়ে শেয়ার করো।\n" +
                "৭) 🔴 লাইভ ট্যাবে Live Voice: লিখে Speak, চেপে ধরে মাইকে বলা, আর Live Changer-এ নিজের গলা বদলে লাইভ শোনা যায় (হেডফোন ব্যবহার করো)।\n" +
                "৮) 📞 Call Mic: Messenger/WhatsApp/imo কলে স্পিকারফোন ON, হেডফোন ছাড়া, বাবল থেকে এক ট্যাপে Live Mic — মহিলা কণ্ঠ স্পিকার→মাইক পিকআপে অপর পাশে যাবে।\n" +
                "৯) 🎮 Game Mic Mode: গেমে মাইক ON রেখে বাবল থেকে Game Mic চালু করে স্বাভাবিকভাবে বলো — বদলানো ভয়েস স্পিকার দিয়ে বাজবে, গেমের মাইক সেটা ধরবে। স্পিকার খোলা রাখো, হেডফোন নয়।\n" +
                "১০) বন্ধ করতে নোটিফিকেশনের Stop বা অ্যাপের বাটন ব্যবহার করো।\n\n" +
                "মনে রেখো: সাউন্ড স্পিকার দিয়ে বাজে। নন-রুট ফোনে কল/গেমের মাইক লাইনে সরাসরি অডিও পাঠানো যায় না — কাছের মাইক ধরলে শোনা যাবে, ফলাফল ডিভাইসভেদে বদলায়।"
            )
            .setPositiveButton("বুঝেছি", null).show()
    }

    private fun showBatteryGuide() {
        AlertDialog.Builder(this)
            .setTitle("🔋 ব্যাটারি / অটোস্টার্ট (HyperOS/MIUI)")
            .setMessage(
                "বাবল যেন মাঝপথে বন্ধ না হয়:\n\n" +
                "১) Settings → Apps → Shadow FF Voice → Battery saver → No restrictions সিলেক্ট করো।\n" +
                "২) একই জায়গায় Autostart ON করো।\n" +
                "৩) 'Display over other apps' অনুমতি ON রাখো।\n" +
                "৪) Recent apps-এ অ্যাপটা লক করে রাখো (নিচে টেনে লক আইকন)।\n\n" +
                "নিচের বাটনে সরাসরি অ্যাপ সেটিংস খুলবে।"
            )
            .setPositiveButton("অ্যাপ সেটিংস খোলো") { _, _ ->
                try {
                    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:$packageName")))
                } catch (e: Exception) { toast("সেটিংস খোলা যায়নি") }
            }
            .setNegativeButton("পরে", null).show()
    }

    private fun showRootInfo() {
        val rooted = RootCheck.isRooted()
        AlertDialog.Builder(this)
            .setTitle("Root মোড তথ্য")
            .setMessage(
                "তোমার ডিভাইসে root সনাক্ত: " + (if (rooted) "হ্যাঁ (su/test-keys পাওয়া গেছে)" else "না") + "\n\n" +
                "Root থাকলেও এই অ্যাপ অডিও HAL বা সিস্টেম ফাইল বদলায় না — সেটা ঝুঁকিপূর্ণ, ফোন বুটলুপ/কল নষ্ট হতে পারে। " +
                "Root ডিভাইসে কিছু মডিউল ভার্চুয়াল মাইক রাউটিং করতে পারে, কিন্তু সেটা এই অ্যাপের বাইরের বিষয় এবং নিজ দায়িত্বে।\n\n" +
                "নন-রুটে সবচেয়ে ভালো ফল: স্পিকার ভলিউম বাড়াও, ফোন মুখের কাছে রাখো, গেমে voice chat 'mic always on' রাখো।"
            )
            .setPositiveButton("ঠিক আছে", null).show()
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    companion object {
        private const val REQ_AUDIO = 101
        private const val REQ_EXPORT = 102
        private const val REQ_IMPORT = 103
        private const val REQ_MIC = 104
    }
}
