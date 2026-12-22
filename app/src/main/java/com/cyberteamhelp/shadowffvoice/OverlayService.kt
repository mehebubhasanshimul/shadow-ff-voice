package com.cyberteamhelp.shadowffvoice

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.Gravity
import android.Manifest
import android.content.pm.PackageManager
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.EditText
import android.widget.GridView
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import kotlin.math.abs

class OverlayService : Service() {
    private lateinit var wm: WindowManager
    private var bubble: FrameLayout? = null
    private var panel: LinearLayout? = null
    private var category = "সব"
    private var wave: WaveView? = null
    private var holdToTalk: HoldToTalk? = null

    private val soundListener: (Boolean, String) -> Unit = { playing, _ ->
        wave?.playing = playing
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        SoundEngine.init(this)
        SoundEngine.loadFromPrefs(this)
        Ui.themeId = getSharedPreferences("cth", MODE_PRIVATE).getString("theme", "neon") ?: "neon"
        SoundEngine.addListener(soundListener)
        RunningState.overlayOn = true
        startForegroundWithType()
        showBubble()
    }

    private fun startForegroundWithType() {
        val notif = buildNotification()
        if (Build.VERSION.SDK_INT >= 29) {
            var type = android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
                type = type or android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            try { startForeground(NOTIF_ID, notif, type); return } catch (e: Exception) { }
        }
        try { startForeground(NOTIF_ID, notif) } catch (e: Exception) {
            // Android 14 can reject a foreground start whose declared types
            // lack permission; fail quietly instead of crashing the service.
            try {
                Toast.makeText(this, "ওভারলে চালু হয়নি — অ্যাপ খুলে আবার চেষ্টা করো",
                    Toast.LENGTH_LONG).show()
            } catch (ex: Exception) { }
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { stopSelf(); return START_NOT_STICKY }
        return START_STICKY
    }

    override fun onDestroy() {
        RunningState.overlayOn = false
        SoundEngine.removeListener(soundListener)
        SoundEngine.stop()
        LiveVoiceChanger.stop()
        try { holdToTalk?.cancel() } catch (e: Exception) { }
        holdToTalk = null
        bubble?.let { try { wm.removeView(it) } catch (e: Exception) { } }
        panel?.let { try { wm.removeView(it) } catch (e: Exception) { } }
        bubble = null; panel = null; wave = null
        super.onDestroy()
    }

    private fun updateNotification() {
        try {
            val nm = getSystemService(NotificationManager::class.java)
            nm.notify(NOTIF_ID, buildNotification())
        } catch (e: Exception) { }
    }

    private fun buildNotification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Shadow FF Voice", NotificationManager.IMPORTANCE_LOW)
        )
        val openIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this, 1, Intent(this, OverlayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return Notification.Builder(this, CHANNEL)
            .setContentTitle(if (LiveVoiceChanger.running) "🔴 Live Mic চলছে — Shadow FF Voice" else "Shadow FF Voice চলছে 🎤")
            .setContentText(if (LiveVoiceChanger.running) "মহিলা কণ্ঠ লাইভ — বন্ধ করতে Stop চাপো (স্পিকার→মাইক পিকআপ)" else "ফ্লোটিং বাবল থেকে সাউন্ড বাজাও — গেম/কল/Messenger/imo/WhatsApp")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(openIntent)
            .addAction(Notification.Action.Builder(null, "Stop", stopIntent).build())
            .setOngoing(true)
            .build()
    }

    private fun overlayParams(w: Int, h: Int, focusable: Boolean): WindowManager.LayoutParams {
        val type = if (Build.VERSION.SDK_INT >= 26)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
        var flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        if (!focusable) flags = flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        return WindowManager.LayoutParams(w, h, type, flags, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }
    }

    private fun toast(msg: String) {
        try { Toast.makeText(this, msg, Toast.LENGTH_SHORT).show() } catch (e: Exception) { }
    }

    private fun vibrate() {
        if (!getSharedPreferences("cth", MODE_PRIVATE).getBoolean("vibrate", true)) return
        try {
            val v = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            if (Build.VERSION.SDK_INT >= 26)
                v.vibrate(VibrationEffect.createOneShot(35, VibrationEffect.DEFAULT_AMPLITUDE))
            else @Suppress("DEPRECATION") v.vibrate(35)
        } catch (e: Exception) { }
    }

    private fun showBubble() {
        if (bubble != null) return
        val prefs = getSharedPreferences("cth", MODE_PRIVATE)
        val size = Ui.dp(this, prefs.getInt("bubbleSize", 62).coerceIn(44, 110))
        val alphaPct = prefs.getInt("bubbleAlpha", 100).coerceIn(30, 100)
        val b = FrameLayout(this).apply {
            background = Ui.accentGradient(size / 2)
            elevation = Ui.dp(this@OverlayService, 10).toFloat()
            alpha = alphaPct / 100f
            clipToOutline = true
        }
        b.addView(ImageView(this).apply {
            contentDescription = "Shadow FF Voice বাবল — ট্যাপে প্যানেল"
            setImageResource(R.drawable.logo)
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = FrameLayout.LayoutParams(size, size)
        })
        val mic = TextView(this).apply {
            text = "🎤"; textSize = 15f; gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.END)
        }
        b.addView(mic)
        Ui.bounce(mic)
        val params = overlayParams(size, size, false).apply {
            x = resources.displayMetrics.widthPixels - size - Ui.dp(this@OverlayService, 10)
            y = Ui.dp(this@OverlayService, 180)
        }
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; var moved = false
        b.setOnTouchListener { _, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.rawX; downY = ev.rawY; startX = params.x; startY = params.y; moved = false; true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = ev.rawX - downX; val dy = ev.rawY - downY
                    if (abs(dx) > 12 || abs(dy) > 12) moved = true
                    // Clamp so the bubble can never be dragged off-screen and lost.
                    params.x = (startX + dx.toInt()).coerceIn(0,
                        (resources.displayMetrics.widthPixels - size).coerceAtLeast(0))
                    params.y = (startY + dy.toInt()).coerceIn(0,
                        (resources.displayMetrics.heightPixels - size).coerceAtLeast(0))
                    try { wm.updateViewLayout(b, params) } catch (e: Exception) { }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) { Ui.pop(b); togglePanel() }
                    else {
                        // snap to nearest screen edge
                        val screenW = resources.displayMetrics.widthPixels
                        params.x = if (params.x + size / 2 < screenW / 2) Ui.dp(this, 6)
                                   else screenW - size - Ui.dp(this, 6)
                        params.y = params.y.coerceIn(0, resources.displayMetrics.heightPixels - size)
                        try { wm.updateViewLayout(b, params) } catch (e: Exception) { }
                    }
                    true
                }
                else -> false
            }
        }
        bubble = b
        try {
            wm.addView(b, params)
        } catch (e: Exception) {
            // Overlay permission revoked between check and start.
            bubble = null
            try {
                Toast.makeText(this, "ওভারলে পারমিশন নেই — অ্যাপ থেকে অনুমতি দাও",
                    Toast.LENGTH_LONG).show()
            } catch (ex: Exception) { }
            stopSelf()
        }
    }

    private fun togglePanel() {
        if (panel != null) hidePanel() else showPanel()
    }

    private fun hidePanel() {
        // Closing the panel during a call must NOT kill Live Mic — user
        // stops it from the chip/notification Stop. Only stop the plain
        // changer preview.
        if (!LiveVoiceChanger.callMicMode && !LiveVoiceChanger.gameMicMode)
            LiveVoiceChanger.stop()
        try { holdToTalk?.cancel() } catch (e: Exception) { }
        panel?.let { try { wm.removeView(it) } catch (e: Exception) { } }
        panel = null; wave = null
    }

    private fun allClips(): List<Clip> = Phrases.builtIn + ClipStore.custom(this)

    private fun showPanel() {
        SoundEngine.loadFromPrefs(this)
        val w = (resources.displayMetrics.widthPixels * 0.96).toInt()
        val h = (resources.displayMetrics.heightPixels * 0.86).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.bg(Color.argb(242, 11, 20, 48), Ui.dp(this@OverlayService, 22), Ui.CYAN, 1)
            setPadding(Ui.dp(this@OverlayService, 14), Ui.dp(this@OverlayService, 12),
                Ui.dp(this@OverlayService, 14), Ui.dp(this@OverlayService, 12))
        }
        // Banner header image
        val bannerWrap = FrameLayout(this).apply {
            background = Ui.bg(Color.TRANSPARENT, Ui.dp(this@OverlayService, 16))
            clipToOutline = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this@OverlayService, 72))
        }
        bannerWrap.addView(ImageView(this).apply {
            contentDescription = "Shadow FF Voice"
            setImageResource(R.drawable.banner)
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        })
        root.addView(bannerWrap)

        // Header row
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(0, Ui.dp(this@OverlayService, 8), 0, 0)
        }
        val title = Ui.label(this, "🎤 Shadow FF Voice", 16f, Ui.CYAN, true).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        header.addView(title)
        header.addView(Ui.chip(this, "⏹ Stop", false).apply { setOnClickListener { SoundEngine.stop() } })
        header.addView(Ui.chip(this, "✖ বন্ধ", false).apply { setOnClickListener { hidePanel() } })
        root.addView(header)

        // One-tap Call Mic for Messenger/WhatsApp/imo (no digging in menus)
        val callStatus = Ui.label(this, "", 11f, Ui.GOLD)
        val callRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(0, Ui.dp(this@OverlayService, 8), 0, 0)
        }
        val callChip = Ui.chip(this,
            if (LiveVoiceChanger.running && LiveVoiceChanger.callMicMode) "🔴 Live Mic বন্ধ" else "📞 Live Mic (Messenger/WhatsApp)",
            LiveVoiceChanger.running && LiveVoiceChanger.callMicMode)
        callChip.setOnClickListener {
            if (LiveVoiceChanger.running && LiveVoiceChanger.callMicMode) {
                LiveVoiceChanger.stop(); updateNotification()
                callChip.text = "📞 Live Mic (Messenger/WhatsApp)"
                callStatus.text = "Call Mic বন্ধ।"
            } else if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                callStatus.text = "⚠️ আগে অ্যাপ খুলে লাইভ ট্যাবে মাইক পারমিশন দাও"
            } else {
                // Default to natural human female voice for calls if a
                // non-female preset is selected.
                if (!SoundEngine.preset.female) {
                    SoundEngine.presetId = "human_girl"
                    getSharedPreferences("cth", MODE_PRIVATE).edit()
                        .putString("preset", "human_girl").putString("effect", "human_girl").apply()
                }
                SoundEngine.stop(); LiveVoiceChanger.stop()
                startForegroundWithType()
                if (LiveVoiceChanger.start(this@OverlayService, true, true)) {
                    updateNotification()
                    callChip.text = "🔴 Live Mic বন্ধ"
                    callStatus.text = "📞 LIVE — স্পিকারফোন ON, হেডফোন ছাড়া, " +
                        SoundEngine.preset.name + " কণ্ঠ স্পিকার→মাইক পিকআপে যাবে"
                    wave?.playing = true
                } else callStatus.text = "⚠️ মাইক খোলা যায়নি — কল অ্যাপ মাইক ধরে রাখতে পারে, আবার চেষ্টা করো"
            }
        }
        callRow.addView(callChip)
        callRow.addView(Ui.label(this, "স্পিকারফোন ON রাখো", 11f, Ui.MUTED).apply {
            setPadding(Ui.dp(this@OverlayService, 8), 0, 0, 0) })
        root.addView(callRow)
        root.addView(callStatus)

        // Wave visualizer
        wave = WaveView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this@OverlayService, 44))
        }
        root.addView(wave)

        // Quick preset chips
        val presetRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        root.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false; addView(presetRow)
        })
        // Category chips
        val chipRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        root.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false; addView(chipRow)
            setPadding(0, Ui.dp(this@OverlayService, 8), 0, 0)
        })
        val grid = GridView(this).apply {
            numColumns = 3
            horizontalSpacing = Ui.dp(this@OverlayService, 8)
            verticalSpacing = Ui.dp(this@OverlayService, 8)
            setPadding(0, Ui.dp(this@OverlayService, 10), 0, 0)
        }
        val emptyLabel = Ui.label(this, "", 13f, Ui.MUTED).apply {
            gravity = Gravity.CENTER
            setPadding(Ui.dp(this@OverlayService, 12), Ui.dp(this@OverlayService, 22),
                Ui.dp(this@OverlayService, 12), Ui.dp(this@OverlayService, 22))
            visibility = View.GONE
        }
        fun refresh() {
            presetRow.removeAllViews()
            Presets.all.forEach { p ->
                presetRow.addView(Ui.chip(this, p.emoji + " " + p.name, SoundEngine.presetId == p.id).apply {
                    setOnClickListener {
                        SoundEngine.presetId = p.id
                        getSharedPreferences("cth", MODE_PRIVATE).edit()
                            .putString("preset", p.id).putString("effect", p.id).apply()
                        vibrate(); LiveVoiceChanger.refreshPitch(); refresh()
                    }
                })
            }
            chipRow.removeAllViews()
            Phrases.categories.forEach { cat ->
                val label = (Phrases.categoryEmoji[cat] ?: "") + " " + cat
                chipRow.addView(Ui.chip(this, label, cat == category).apply {
                    setOnClickListener { category = cat; refresh() }
                })
            }
            val prefs = getSharedPreferences("cth", MODE_PRIVATE)
            val favs = prefs.getStringSet("favs", emptySet()) ?: emptySet()
            val recent = (prefs.getString("recent", "") ?: "").split(",").filter { it.isNotEmpty() }
            val clips = allClips().filter {
                when (category) {
                    "সব" -> true
                    "পছন্দ" -> it.id in favs
                    "সাম্প্রতিক" -> it.id in recent
                    else -> it.category == category
                }
            }.let { list ->
                if (category == "সাম্প্রতিক") list.sortedBy { recent.indexOf(it.id) } else list
            }
            emptyLabel.visibility = if (clips.isEmpty()) View.VISIBLE else View.GONE
            emptyLabel.text = when (category) {
                "পছন্দ" -> "⭐ পছন্দে কিছু নেই — কার্ড লং-প্রেস করে যোগ করো"
                "সাম্প্রতিক" -> "🕐 এখনো কিছু বাজানো হয়নি"
                "আমার ক্লিপ" -> "🎵 অ্যাপ থেকে নিজের ক্লিপ যোগ করো"
                else -> "এখানে কিছু নেই"
            }
            grid.adapter = ClipAdapter(this, clips, favs, onLongPress = { clip ->
                val f = (prefs.getStringSet("favs", emptySet()) ?: emptySet()).toMutableSet()
                if (clip.id in f) { f.remove(clip.id); toast("⭐ পছন্দ থেকে বাদ") }
                else { f.add(clip.id); toast("⭐ পছন্দে যোগ হয়েছে") }
                prefs.edit().putStringSet("favs", f).apply()
                vibrate(); refresh()
            }) { clip ->
                vibrate()
                SoundEngine.play(this, clip)
            }
        }
        refresh()

        // Live Voice quick access
        val liveBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.bg(Color.argb(200, 30, 12, 40), Ui.dp(this@OverlayService, 16), Ui.PINK, 1)
            setPadding(Ui.dp(this@OverlayService, 10), Ui.dp(this@OverlayService, 8),
                Ui.dp(this@OverlayService, 10), Ui.dp(this@OverlayService, 8))
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.setMargins(0, Ui.dp(this@OverlayService, 10), 0, 0); layoutParams = lp
            visibility = View.GONE
        }
        val liveStatus = Ui.label(this, "", 11f, Ui.GOLD)
        val liveInput = EditText(this).apply {
            hint = "লাইভ লেখো... তারপর Speak"
            setHintTextColor(Ui.MUTED); setTextColor(Color.WHITE); textSize = 14f
            background = Ui.bg(Color.argb(225, 16, 26, 54), Ui.dp(this@OverlayService, 12),
                Color.parseColor("#2A3A6E"), 1)
            setPadding(Ui.dp(this@OverlayService, 12), Ui.dp(this@OverlayService, 8),
                Ui.dp(this@OverlayService, 12), Ui.dp(this@OverlayService, 8))
        }
        liveBox.addView(liveInput)
        val liveRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; setPadding(0, Ui.dp(this@OverlayService, 8), 0, 0)
        }
        liveRow.addView(Ui.chip(this, "🔊 Speak", true).apply {
            setOnClickListener {
                val t = liveInput.text.toString().trim()
                if (t.isEmpty()) Toast.makeText(this@OverlayService, "আগে লেখো", Toast.LENGTH_SHORT).show()
                else SoundEngine.speakText(this@OverlayService, t)
            }
        })
        val holdChip = Ui.chip(this, "🎤 চেপে ধরো", false)
        holdChip.setOnTouchListener { v, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                        liveStatus.text = "⚠️ আগে অ্যাপ খুলে Live Voice-এ মাইক পারমিশন দাও"
                    } else {
                        LiveVoiceChanger.stop()
                        if (holdToTalk == null) {
                            holdToTalk = HoldToTalk(this@OverlayService,
                                onPartial = { t -> liveStatus.text = "🎤 $t" },
                                onFinal = { t ->
                                    liveInput.setText(t); liveInput.setSelection(t.length)
                                    liveStatus.text = "✅ $t"
                                    SoundEngine.speakText(this@OverlayService, t)
                                },
                                onError = { msg -> liveStatus.text = "⚠️ $msg" })
                        }
                        val lang = getSharedPreferences("cth", MODE_PRIVATE)
                            .getString("liveLang", "bn-BD") ?: "bn-BD"
                        holdChip.text = "🔴 শুনছি..."
                        holdToTalk?.start(lang)
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    holdChip.text = "🎤 চেপে ধরো"
                    holdToTalk?.stop()
                    v.performClick()
                    true
                }
                else -> false
            }
        }
        liveRow.addView(holdChip)
        val changerChip = Ui.chip(this,
            if (LiveVoiceChanger.running && !LiveVoiceChanger.gameMicMode) "🔴 Changer বন্ধ" else "🎧 Changer",
            LiveVoiceChanger.running && !LiveVoiceChanger.gameMicMode)
        changerChip.setOnClickListener {
            if (LiveVoiceChanger.running) {
                LiveVoiceChanger.stop()
                changerChip.text = "🎧 Changer"
                liveStatus.text = "Live Changer বন্ধ।"
            } else if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                liveStatus.text = "⚠️ আগে অ্যাপ খুলে Live Voice-এ মাইক পারমিশন দাও"
            } else {
                SoundEngine.stop()
                startForegroundWithType()
                if (LiveVoiceChanger.start(this@OverlayService)) {
                    changerChip.text = "🔴 Changer বন্ধ"
                    liveStatus.text = "🔴 LIVE — " + SoundEngine.preset.name + " ভয়েসে বাজছে (হেডফোন!)"
                    wave?.playing = true
                } else liveStatus.text = "⚠️ মাইক খোলা যায়নি"
            }
        }
        liveRow.addView(changerChip)
        liveBox.addView(liveRow)
        val gameRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; setPadding(0, Ui.dp(this@OverlayService, 8), 0, 0)
        }
        val gameChip = Ui.chip(this,
            if (LiveVoiceChanger.running && LiveVoiceChanger.gameMicMode) "🔴 Game Mic বন্ধ" else "🎮 Game Mic",
            LiveVoiceChanger.running && LiveVoiceChanger.gameMicMode)
        gameChip.setOnClickListener {
            if (LiveVoiceChanger.running && LiveVoiceChanger.gameMicMode) {
                LiveVoiceChanger.stop()
                gameChip.text = "🎮 Game Mic"
                liveStatus.text = "Game Mic Mode বন্ধ।"
            } else if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                liveStatus.text = "⚠️ আগে অ্যাপ খুলে Live Voice-এ মাইক পারমিশন দাও"
            } else {
                SoundEngine.stop(); LiveVoiceChanger.stop()
                startForegroundWithType()
                if (LiveVoiceChanger.start(this@OverlayService, true)) {
                    gameChip.text = "🔴 Game Mic বন্ধ"
                    changerChip.text = "🎧 Changer"
                    liveStatus.text = "🎮 GAME MIC LIVE — গেম মাইক ON রাখো, স্বাভাবিকভাবে বলো, " +
                        SoundEngine.preset.name + " ভয়েস স্পিকার থেকে গেম মাইক ধরবে"
                    wave?.playing = true
                } else liveStatus.text = "⚠️ মাইক খোলা যায়নি"
            }
        }
        gameRow.addView(gameChip)
        gameRow.addView(Ui.label(this,
            "গেম মাইক ON + স্পিকার খোলা রাখো", 11f, Ui.MUTED).apply {
            setPadding(Ui.dp(this@OverlayService, 8), Ui.dp(this@OverlayService, 6), 0, 0) })
        liveBox.addView(gameRow)
        liveStatus.setPadding(0, Ui.dp(this@OverlayService, 6), 0, 0)
        liveBox.addView(liveStatus)
        val liveToggle = Ui.chip(this, "🔴 Live Voice খোলো", false).apply {
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.setMargins(0, Ui.dp(this@OverlayService, 10), 0, 0); layoutParams = lp
            setOnClickListener {
                val open = liveBox.visibility != View.VISIBLE
                liveBox.visibility = if (open) View.VISIBLE else View.GONE
                text = if (open) "🔴 Live Voice বন্ধ করো" else "🔴 Live Voice খোলো"
                if (!open) { LiveVoiceChanger.stop(); changerChip.text = "🎧 Changer"; gameChip.text = "🎮 Game Mic" }
            }
        }
        root.addView(liveToggle)
        root.addView(liveBox)
        root.addView(emptyLabel)
        root.addView(grid, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(Ui.label(this,
            "🎮 গেম/কল/Messenger/imo/WhatsApp-এর উপরে স্পিকার দিয়ে বাজবে। মাইকে সরাসরি ঢোকানো নন-রুটে সম্ভব নয়।",
            11f, Ui.MUTED).apply { setPadding(0, Ui.dp(this@OverlayService, 8), 0, 0) })

        val params = overlayParams(w, h, true).apply {
            x = (resources.displayMetrics.widthPixels - w) / 2
            y = Ui.dp(this@OverlayService, 70)
        }
        panel = root
        try {
            wm.addView(root, params)
        } catch (e: Exception) {
            panel = null; wave = null
            toast("প্যানেল খোলা যায়নি — ওভারলে পারমিশন দেখো")
            return
        }
        // entrance animation
        root.alpha = 0f; root.scaleX = 0.92f; root.scaleY = 0.92f
        root.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(220).start()
    }

    companion object {
        const val ACTION_STOP = "com.cyberteamhelp.shadowffvoice.STOP"
        private const val CHANNEL = "shadow_ff_voice"
        private const val NOTIF_ID = 7001
    }
}

// Track running state for MainActivity toggle label
class RunningState {
    companion object { @Volatile var overlayOn = false }
}
