package com.cyberteamhelp.shadowffvoice

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.ViewGroup
import android.widget.EditText
import android.widget.GridView
import android.widget.HorizontalScrollView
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
    private lateinit var effectRow: LinearLayout
    private lateinit var statusLabel: TextView
    private lateinit var overlayBtn: android.widget.Button

    private val prefs by lazy { getSharedPreferences("cth", MODE_PRIVATE) }
    private fun favs(): MutableSet<String> =
        (prefs.getStringSet("favs", emptySet()) ?: emptySet()).toMutableSet()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SoundEngine.init(this)
        loadSettings()
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 10)
        }
        setContentView(buildUi())
        refresh()
    }

    override fun onResume() {
        super.onResume()
        if (::overlayBtn.isInitialized) updateOverlayBtn()
        if (::grid.isInitialized) refresh()
    }

    private fun loadSettings() {
        SoundEngine.volume = prefs.getFloat("volume", 0.9f)
        SoundEngine.pitch = prefs.getFloat("pitch", 1.0f)
        SoundEngine.rate = prefs.getFloat("rate", 1.0f)
        SoundEngine.effect = prefs.getString("effect", "normal") ?: "normal"
        SoundEngine.loop = prefs.getBoolean("loop", false)
        SoundEngine.myVoiceGate = prefs.getBoolean("gate", false)
    }

    private fun saveSettings() {
        prefs.edit()
            .putFloat("volume", SoundEngine.volume)
            .putFloat("pitch", SoundEngine.pitch)
            .putFloat("rate", SoundEngine.rate)
            .putString("effect", SoundEngine.effect)
            .putBoolean("loop", SoundEngine.loop)
            .putBoolean("gate", SoundEngine.myVoiceGate)
            .apply()
    }

    private fun allClips(): List<Clip> = Phrases.builtIn + ClipStore.custom(this)

    private fun buildUi(): ScrollView {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.BG)
            setPadding(Ui.dp(this@MainActivity, 16), Ui.dp(this@MainActivity, 18),
                Ui.dp(this@MainActivity, 16), Ui.dp(this@MainActivity, 28))
        }
        // Header banner
        val banner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.gradient(Color.parseColor("#0A1E5E"), Color.parseColor("#5E0A3A"), Ui.dp(this@MainActivity, 22))
            setPadding(Ui.dp(this@MainActivity, 18), Ui.dp(this@MainActivity, 18),
                Ui.dp(this@MainActivity, 18), Ui.dp(this@MainActivity, 18))
        }
        banner.addView(Ui.label(this, "SHADOW FF VOICE", 27f, Color.WHITE, true))
        banner.addView(Ui.label(this, "গেমিং আর কলের ফ্লোটিং সাউন্ডবোর্ড", 14f, Ui.CYAN))
        banner.addView(Ui.label(this, "MEHEBUB HASAN SHIMUL · CYBER TEAM HELP", 11f, Ui.MUTED).apply {
            setPadding(0, Ui.dp(this@MainActivity, 8), 0, 0)
        })
        root.addView(banner)

        // Overlay control
        val overlayCard = Ui.card(this)
        overlayCard.addView(Ui.label(this, "ফ্লোটিং ওভারলে", 17f, Ui.CYAN, true))
        overlayCard.addView(Ui.label(this,
            "গেম (Free Fire ইত্যাদি) বা কল (imo / Messenger / সিম) চলার সময় ছোট বাবল ভেসে থাকবে। ট্যাপ করলেই সাউন্ড প্যানেল খুলবে।",
            13f, Ui.MUTED).apply { setPadding(0, Ui.dp(this@MainActivity, 6), 0, Ui.dp(this@MainActivity, 10)) })
        overlayBtn = Ui.button(this, "ওভারলে চালু করো", true)
        overlayBtn.setOnClickListener { toggleOverlay() }
        overlayCard.addView(overlayBtn)
        statusLabel = Ui.label(this, "", 12f, Ui.GOLD).apply {
            setPadding(0, Ui.dp(this@MainActivity, 8), 0, 0)
        }
        overlayCard.addView(statusLabel)
        root.addView(overlayCard)

        // Search
        val search = EditText(this).apply {
            hint = "সাউন্ড খুঁজো..."
            setHintTextColor(Ui.MUTED); setTextColor(Color.WHITE); textSize = 15f
            background = Ui.bg(Ui.CARD, Ui.dp(this@MainActivity, 16), Color.parseColor("#2A3A6E"), 1)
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
        root.addView(search)

        chipRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        root.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false; addView(chipRow)
            setPadding(0, Ui.dp(this@MainActivity, 12), 0, 0)
        })

        grid = GridView(this).apply {
            numColumns = 3
            horizontalSpacing = Ui.dp(this@MainActivity, 9)
            verticalSpacing = Ui.dp(this@MainActivity, 9)
            setPadding(0, Ui.dp(this@MainActivity, 12), 0, 0)
            isNestedScrollingEnabled = false
        }
        root.addView(grid)

        // Playback controls
        val playCard = Ui.card(this)
        playCard.addView(Ui.label(this, "প্লেব্যাক কন্ট্রোল", 17f, Ui.CYAN, true))
        playCard.addView(sliderRow("ভলিউম", (SoundEngine.volume * 100).toInt()) {
            SoundEngine.setVolumeAll(it / 100f); saveSettings()
        })
        val rowBtns = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        rowBtns.addView(Ui.button(this, "Stop", true).apply {
            setOnClickListener { SoundEngine.stop() }
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        val loopSwitch = Switch(this).apply {
            text = "Loop"; setTextColor(Color.WHITE); isChecked = SoundEngine.loop
            setPadding(Ui.dp(this@MainActivity, 16), 0, 0, 0)
            setOnCheckedChangeListener { _, on -> SoundEngine.loop = on; saveSettings() }
        }
        rowBtns.addView(loopSwitch)
        playCard.addView(rowBtns)
        playCard.addView(Ui.label(this, "লং-প্রেস করলে পছন্দে যোগ/বাদ, নিজের ক্লিপ হলে ডিলিট অপশন আসবে।",
            11f, Ui.MUTED).apply { setPadding(0, Ui.dp(this@MainActivity, 8), 0, 0) })
        root.addView(playCard)

        // Voice effects
        val fxCard = Ui.card(this)
        fxCard.addView(Ui.label(this, "ভয়েস ইফেক্ট (TTS)", 17f, Ui.CYAN, true))
        effectRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, Ui.dp(this@MainActivity, 10), 0, 0)
        }
        fxCard.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false; addView(effectRow)
        })
        fxCard.addView(sliderRow("Pitch", ((SoundEngine.pitch - 0.5f) * 100).toInt()) {
            SoundEngine.pitch = 0.5f + it / 100f; saveSettings()
        })
        fxCard.addView(sliderRow("Speed", ((SoundEngine.rate - 0.5f) * 100).toInt()) {
            SoundEngine.rate = 0.5f + it / 100f; saveSettings()
        })
        root.addView(fxCard)

        // My Voice gate (honest)
        val gateCard = Ui.card(this)
        val gateRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        gateRow.addView(Ui.label(this, "My Voice গেট", 17f, Ui.CYAN, true).apply {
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
        root.addView(gateCard)

        // Import / pack
        val packCard = Ui.card(this)
        packCard.addView(Ui.label(this, "নিজের ক্লিপ ও প্যাক", 17f, Ui.CYAN, true))
        packCard.addView(Ui.label(this,
            "নিজের mp3 / wav / ogg যোগ করো। কাস্টম প্যাক .sfvoice ফরম্যাটে এক্সপোর্ট/ইমপোর্ট করে বন্ধুদের পাঠাতে পারবে।",
            13f, Ui.MUTED).apply { setPadding(0, Ui.dp(this@MainActivity, 6), 0, Ui.dp(this@MainActivity, 10)) })
        packCard.addView(Ui.button(this, "অডিও ক্লিপ যোগ করো", true).apply {
            setOnClickListener { pickAudio() }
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
        root.addView(packCard)

        // Guide / root / developer
        val infoCard = Ui.card(this)
        infoCard.addView(Ui.label(this, "গাইড ও তথ্য", 17f, Ui.CYAN, true))
        val infoRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; setPadding(0, Ui.dp(this@MainActivity, 10), 0, 0)
        }
        infoRow.addView(Ui.button(this, "ব্যবহার গাইড").apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(0, 0, Ui.dp(this@MainActivity, 8), 0)
            }
            setOnClickListener { showGuide() }
        })
        infoRow.addView(Ui.button(this, "Root মোড তথ্য").apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { showRootInfo() }
        })
        infoCard.addView(infoRow)
        infoCard.addView(Ui.label(this,
            "ডেভেলপার: MEHEBUB HASAN SHIMUL\nCYBER TEAM HELP · Shadow FF Voice v1.0.0",
            12f, Ui.MUTED).apply { setPadding(0, Ui.dp(this@MainActivity, 12), 0, 0) })
        root.addView(infoCard)

        return ScrollView(this).apply { setBackgroundColor(Ui.BG); addView(root) }
    }

    private fun sliderRow(title: String, initial: Int, onChange: (Int) -> Unit): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(0, Ui.dp(this@MainActivity, 8), 0, 0)
        }
        row.addView(Ui.label(this, title, 13f, Ui.MUTED).apply {
            layoutParams = LinearLayout.LayoutParams(Ui.dp(this@MainActivity, 64),
                ViewGroup.LayoutParams.WRAP_CONTENT)
        })
        row.addView(SeekBar(this).apply {
            max = 100; progress = initial.coerceIn(0, 100)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) { if (fromUser) onChange(p) }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        })
        return row
    }

    private fun refresh() {
        chipRow.removeAllViews()
        Phrases.categories.forEach { cat ->
            chipRow.addView(Ui.chip(this, cat, cat == category).apply {
                setOnClickListener { category = cat; refresh() }
            })
        }
        effectRow.removeAllViews()
        listOf("normal" to "Normal", "robot" to "Robot", "deep" to "Deep", "bright" to "Bright").forEach { (id, name) ->
            effectRow.addView(Ui.chip(this, name, SoundEngine.effect == id).apply {
                setOnClickListener { SoundEngine.effect = id; saveSettings(); refresh() }
            })
        }
        refreshGrid()
        updateOverlayBtn()
    }

    private fun refreshGrid() {
        val f = favs()
        val clips = allClips().filter { c ->
            val catOk = when (category) {
                "সব" -> true
                "পছন্দ" -> c.id in f
                else -> c.category == category
            }
            val qOk = query.isEmpty() || c.title.contains(query, true) || c.text.contains(query, true)
            catOk && qOk
        }
        grid.adapter = ClipAdapter(this, clips, f, onLongPress = { clip -> clipMenu(clip) }) { clip ->
            SoundEngine.play(this, clip)
            statusLabel.text = "বাজছে: " + clip.title
        }
        // Size grid inside ScrollView to full content height
        val rows = (clips.size + 2) / 3
        val h = if (rows == 0) Ui.dp(this, 40) else rows * Ui.dp(this, 118) + (rows - 1) * Ui.dp(this, 9)
        grid.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h)
    }

    private fun clipMenu(clip: Clip) {
        val f = favs()
        val items = mutableListOf(if (clip.id in f) "পছন্দ থেকে বাদ দাও" else "পছন্দে যোগ করো")
        if (clip.isCustom) items.add("ক্লিপ ডিলিট করো")
        AlertDialog.Builder(this)
            .setTitle(clip.title)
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
        overlayBtn.text = if (on) "ওভারলে বন্ধ করো" else "ওভারলে চালু করো"
        statusLabel.text = if (on) "ওভারলে চলছে — গেম/কলে যাও, বাবল দেখা যাবে"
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
            .setTitle("ব্যবহার গাইড")
            .setMessage(
                "১) 'ওভারলে চালু করো' চাপো, পারমিশন চাইলে অনুমতি দাও।\n" +
                "২) গেম বা কল খোলো — পাশে SF বাবল ভেসে থাকবে, টেনে সরাতে পারবে।\n" +
                "৩) বাবলে ট্যাপ করলে ৩-কলাম সাউন্ড প্যানেল খুলবে, যেকোনো কার্ডে ট্যাপ করলেই বাজবে।\n" +
                "৪) ক্যাটাগরি, সার্চ আর পছন্দ (লং-প্রেস) দিয়ে দ্রুত খুঁজো।\n" +
                "৫) নিজের mp3/wav/ogg ক্লিপ যোগ করে .sfvoice প্যাক বানিয়ে শেয়ার করো।\n" +
                "৬) বন্ধ করতে নোটিফিকেশনের Stop বা অ্যাপের বাটন ব্যবহার করো।\n\n" +
                "মনে রেখো: সাউন্ড স্পিকার দিয়ে বাজে। নন-রুট ফোনে কল/গেমের মাইক লাইনে সরাসরি অডিও পাঠানো যায় না — কাছের মাইক ধরলে শোনা যাবে, ফলাফল ডিভাইসভেদে বদলায়।"
            )
            .setPositiveButton("বুঝেছি", null).show()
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
    }
}
