package com.cyberteamhelp.shadowffvoice

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.GridView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import kotlin.math.abs

class OverlayService : Service() {
    private lateinit var wm: WindowManager
    private var bubble: TextView? = null
    private var panel: LinearLayout? = null
    private var panelParams: WindowManager.LayoutParams? = null
    private var category = "সব"

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        SoundEngine.init(this)
        RunningState.overlayOn = true
        startForeground(NOTIF_ID, buildNotification())
        showBubble()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { stopSelf(); return START_NOT_STICKY }
        return START_STICKY
    }

    override fun onDestroy() {
        RunningState.overlayOn = false
        SoundEngine.stop()
        bubble?.let { try { wm.removeView(it) } catch (e: Exception) { } }
        panel?.let { try { wm.removeView(it) } catch (e: Exception) { } }
        bubble = null; panel = null
        super.onDestroy()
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
            .setContentTitle("Shadow FF Voice চলছে")
            .setContentText("ফ্লোটিং বাবল থেকে সাউন্ড বাজাও")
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
        }
    }

    private fun showBubble() {
        if (bubble != null) return
        val size = Ui.dp(this, 60)
        val b = TextView(this).apply {
            text = "SF"; textSize = 15f; gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            background = Ui.gradient(Color.parseColor("#0077FF"), Ui.PINK, size / 2)
            elevation = Ui.dp(this@OverlayService, 8).toFloat()
        }
        val params = overlayParams(size, size, false).apply {
            x = resources.displayMetrics.widthPixels - size - Ui.dp(this@OverlayService, 12)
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
                    params.x = startX + dx.toInt(); params.y = startY + dy.toInt()
                    try { wm.updateViewLayout(b, params) } catch (e: Exception) { }
                    true
                }
                MotionEvent.ACTION_UP -> { if (!moved) togglePanel(); true }
                else -> false
            }
        }
        bubble = b
        wm.addView(b, params)
    }

    private fun togglePanel() {
        if (panel != null) hidePanel() else showPanel()
    }

    private fun hidePanel() {
        panel?.let { try { wm.removeView(it) } catch (e: Exception) { } }
        panel = null
    }

    private fun allClips(): List<Clip> = Phrases.builtIn + ClipStore.custom(this)

    private fun showPanel() {
        val w = (resources.displayMetrics.widthPixels * 0.92).toInt()
        val h = (resources.displayMetrics.heightPixels * 0.62).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.bg(Color.parseColor("#0B1430"), Ui.dp(this@OverlayService, 20), Ui.CYAN, 1)
            setPadding(Ui.dp(this@OverlayService, 14), Ui.dp(this@OverlayService, 12),
                Ui.dp(this@OverlayService, 14), Ui.dp(this@OverlayService, 12))
        }
        // Header
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        header.addView(Ui.label(this, "Shadow FF Voice", 17f, Ui.CYAN, true).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        header.addView(Ui.chip(this, "Stop", false).apply { setOnClickListener { SoundEngine.stop() } })
        header.addView(Ui.chip(this, "বন্ধ", false).apply { setOnClickListener { hidePanel() } })
        root.addView(header)

        // Category chips
        val chipRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val chipScroll = android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false; addView(chipRow)
        }
        val grid = GridView(this).apply {
            numColumns = 3
            horizontalSpacing = Ui.dp(this@OverlayService, 8)
            verticalSpacing = Ui.dp(this@OverlayService, 8)
            setPadding(0, Ui.dp(this@OverlayService, 10), 0, 0)
        }
        fun refresh() {
            chipRow.removeAllViews()
            Phrases.categories.forEach { cat ->
                chipRow.addView(Ui.chip(this, cat, cat == category).apply {
                    setOnClickListener { category = cat; refresh() }
                })
            }
            val prefs = getSharedPreferences("cth", MODE_PRIVATE)
            val favs = prefs.getStringSet("favs", emptySet()) ?: emptySet()
            val clips = allClips().filter {
                when (category) {
                    "সব" -> true
                    "পছন্দ" -> it.id in favs
                    else -> it.category == category
                }
            }
            grid.adapter = ClipAdapter(this, clips, favs) { clip -> SoundEngine.play(this, clip) }
        }
        refresh()
        root.addView(chipScroll)
        root.addView(grid, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(Ui.label(this,
            "গেম/কলের উপরে বাজবে স্পিকার দিয়ে। মাইকে সরাসরি ঢোকানো নন-রুটে সম্ভব নয়।",
            11f, Ui.MUTED).apply { setPadding(0, Ui.dp(this@OverlayService, 8), 0, 0) })

        val params = overlayParams(w, h, true).apply {
            x = (resources.displayMetrics.widthPixels - w) / 2
            y = Ui.dp(this@OverlayService, 90)
        }
        panelParams = params
        panel = root
        wm.addView(root, params)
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
