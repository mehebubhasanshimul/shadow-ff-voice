package com.cyberteamhelp.shadowffvoice

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class Clip(
    val id: String,
    val title: String,
    val category: String,
    val text: String = "",
    val lang: String = "bn",
    val fileName: String = ""
) {
    val isCustom: Boolean get() = fileName.isNotEmpty()
    val emoji: String get() = Phrases.categoryEmoji[category] ?: "🎤"
}

/** Original style presets (pitch/rate only) — no copyrighted character voices or clips. */
data class VoicePreset(
    val id: String, val name: String, val emoji: String,
    val pitch: Float, val rate: Float, val desc: String,
    val female: Boolean = false
)

object Presets {
    val all = listOf(
        VoicePreset("normal", "Normal", "🎤", 1.0f, 1.0f, "সাধারণ ভয়েস"),
        // Original human female: best system female voice + gentle pitch so it
        // sounds like a real woman speaking, not chipmunk/cartoon.
        VoicePreset("human_girl", "Human Girl", "👩", 1.12f, 0.97f, "অরিজিনাল হিউম্যান মহিলা কণ্ঠ — স্বাভাবিক ও পরিষ্কার", true),
        VoicePreset("cute_girl", "Cute Girl", "👧", 1.38f, 1.02f, "মিষ্টি মেয়ে স্টাইল", true),
        VoicePreset("sweet_girl", "Sweet Girl", "💖", 1.24f, 0.94f, "নরম মিষ্টি মেয়ে স্টাইল", true),
        VoicePreset("cartoon_cat", "Cartoon Cat", "🐱", 1.7f, 1.15f, "মজার বিড়াল কার্টুন স্টাইল", true),
        VoicePreset("cartoon_mouse", "Cartoon Mouse", "🐭", 1.95f, 1.25f, "চিকন ইঁদুর কার্টুন স্টাইল", true),
        VoicePreset("funny_uncle", "Funny Uncle", "👴", 0.75f, 0.88f, "গ্রামের মজার চাচা স্টাইল"),
        VoicePreset("baby", "Baby Cute", "👶", 1.8f, 0.95f, "বেবি কিউট স্টাইল", true),
        VoicePreset("robot", "Robot", "🤖", 0.65f, 0.85f, "রোবট স্টাইল"),
        VoicePreset("deep", "Deep Villain", "😈", 0.5f, 0.88f, "গভীর ভিলেন স্টাইল"),
        VoicePreset("hero", "Hero", "🦸", 0.9f, 1.02f, "হিরো স্টাইল")
    )
    fun byId(id: String): VoicePreset = all.firstOrNull { it.id == id } ?: all[0]
}

object Phrases {
    val categories = listOf(
        "সব", "পছন্দ", "সাম্প্রতিক", "গেম", "কল", "মেয়ে ভয়েস", "কার্টুন",
        "মজা", "রিঅ্যাকশন", "লাভ/অ্যাটিটিউড", "English", "আমার ক্লিপ"
    )
    val categoryEmoji = mapOf(
        "সব" to "🌈", "পছন্দ" to "⭐", "সাম্প্রতিক" to "🕐", "গেম" to "🎮",
        "কল" to "📞", "মেয়ে ভয়েস" to "👧", "কার্টুন" to "🐱", "মজা" to "😂",
        "রিঅ্যাকশন" to "🔥", "লাভ/অ্যাটিটিউড" to "💖", "English" to "🌍",
        "আমার ক্লিপ" to "🎵"
    )

    private fun bn(prefix: String, cat: String, vararg items: Pair<String, String>): List<Clip> =
        items.mapIndexed { i, (t, x) -> Clip(prefix + (i + 1), t, cat, x, "bn") }
    private fun en(prefix: String, vararg items: Pair<String, String>): List<Clip> =
        items.mapIndexed { i, (t, x) -> Clip(prefix + (i + 1), t, "English", x, "en") }

    val builtIn: List<Clip> =
        bn("gm", "গেম",
            "রাশ করো" to "সবাই রাশ করো, এখনই অ্যাটাক!",
            "কভার দাও" to "আমাকে কভার দাও, আমি হিল করছি।",
            "এনিমি সামনে" to "সাবধান, এনিমি সামনে আছে!",
            "বুয়াহ" to "বুয়াহ! আমরা জিতে গেছি!",
            "রিভাইভ দাও" to "ভাই রিভাইভ দাও, আমি ডাউন হয়ে গেছি।",
            "লুট করো" to "তাড়াতাড়ি লুট করে জোনে চলো।",
            "হেডশট" to "হেডশট! এক গুলিতেই শেষ!",
            "টিম ওয়ার্ক" to "টিম ওয়ার্ক থাকলেই জয় নিশ্চিত।",
            "জোনে চলো" to "জোন আসছে, সবাই সেফ জোনে চলো!",
            "স্নাইপার সাবধান" to "সাবধান, দূরে স্নাইপার আছে, কভারে থাকো!",
            "গ্রেনেড ছোড়ো" to "গ্রেনেড ছোড়ো, এনিমি বের হয়ে আসবে!",
            "আমি ডাউন" to "আমি ডাউন, তাড়াতাড়ি এসো ভাই!",
            "কিল কনফার্ম" to "কিল কনফার্ম! আরেকটা গেল!",
            "লাস্ট এনিমি" to "আর মাত্র একজন বাকি, সবাই ঘিরে ধরো!",
            "গাড়ি নাও" to "গাড়ি নাও, ব্রিজ পার হতে হবে!",
            "মেডকিট দাও" to "কারো কাছে মেডকিট আছে? একটা দাও!",
            "কাস্টম রুম" to "কাস্টম রুম তৈরি, সবাই জয়েন করো!",
            "প্রো প্লেয়ার" to "আজকে আমি প্রো প্লেয়ার মোডে আছি!"
        ) +
        bn("cl", "কল",
            "আসসালামু আলাইকুম" to "আসসালামু আলাইকুম, কেমন আছো?",
            "হ্যালো ভাই" to "হ্যালো ভাই, শুনতে পাচ্ছো?",
            "কেমন আছো" to "কেমন আছো? অনেকদিন পর কথা হচ্ছে।",
            "এক মিনিট দাঁড়াও" to "এক মিনিট দাঁড়াও, আমি আসছি।",
            "পরে কল দিচ্ছি" to "এখন ব্যস্ত আছি, পরে কল দিচ্ছি।",
            "ধন্যবাদ" to "অনেক অনেক ধন্যবাদ তোমাকে।",
            "কোথায় আছো" to "তুমি এখন কোথায় আছো?",
            "বাসায় পৌঁছেছি" to "আমি বাসায় পৌঁছে গেছি, চিন্তা করো না।",
            "খেয়েছো" to "খাওয়া দাওয়া করেছো তো?",
            "কাল দেখা হবে" to "কাল দেখা হবে, ঠিক আছে?",
            "সাবধানে যাও" to "সাবধানে যেও, পৌঁছে কল দিও।",
            "ভালো থেকো" to "ভালো থেকো, নিজের যত্ন নিও।",
            "শুভ রাত্রি" to "শুভ রাত্রি, মিষ্টি স্বপ্ন দেখো।",
            "শুভ সকাল" to "শুভ সকাল! আজকের দিনটা সুন্দর হোক।"
        ) +
        bn("gr", "মেয়ে ভয়েস",
            "হাই কিউটি" to "হাই! আমি তোমাদের কিউটি বন্ধু!",
            "কেমন আছো সোনা" to "কেমন আছো সোনা? মিস করছিলাম তোমাকে!",
            "খেলবে আমার সাথে" to "আমার সাথে গেম খেলবে? প্লিজ প্লিজ!",
            "তুমি সেরা" to "তুমি সত্যিই সেরা, জানো?",
            "হাসো তো" to "একটু হাসো তো, মন ভালো হয়ে যাবে!",
            "রাগ করেছো" to "রাগ করেছো? সরি সরি, আর হবে না!",
            "মজা হচ্ছে" to "আজকে অনেক মজা হচ্ছে, তাই না?",
            "গান গাইবো" to "তোমার জন্য একটা গান গাইবো, শুনবে?",
            "বাই বাই" to "বাই বাই! আবার কথা হবে!",
            "লাভ ইউ বন্ধু" to "লাভ ইউ বন্ধু, তুমি আমার প্রিয়!",
            "জিতবোই" to "আমরা জিতবোই, দেখে নিও!",
            "কিউট লাগছে" to "আজকে তোমাকে অনেক কিউট লাগছে!",
            "চলো আড্ডা দিই" to "চলো আড্ডা দিই, গল্প করি অনেক!",
            "শুভেচ্ছা রইলো" to "তোমার জন্য অনেক অনেক শুভেচ্ছা রইলো!"
        ) +
        bn("ct", "কার্টুন",
            "বিড়াল স্টাইল ১" to "মিয়াও! আমার মাছটা কোথায় গেল?",
            "বিড়াল স্টাইল ২" to "আমি ঘুমাবো, কেউ বিরক্ত করো না, মিয়াও!",
            "ইঁদুর স্টাইল ১" to "চিঁ চিঁ! পনির পেয়েছি, দৌড় দাও!",
            "ইঁদুর স্টাইল ২" to "আমাকে ধরতে পারবে না, হি হি হি!",
            "চাচা স্টাইল ১" to "আরে বাবা, এত তাড়াহুড়া কেন, বসো চা খাও!",
            "চাচা স্টাইল ২" to "আমাদের গ্রামে এমন ঘটনা রোজ ঘটে, বুঝলে?",
            "বেবি স্টাইল ১" to "মাম্মা, আমাকে চকলেট দাও না!",
            "বেবি স্টাইল ২" to "আমি খেলবো, আমি খেলবো, হি হি!",
            "কার্টুন হাসি" to "হা হা হা হা, পেট ব্যথা হয়ে গেল!",
            "কার্টুন দৌড়" to "দৌড় দৌড়, পেছনে সবাই আসছে!",
            "কার্টুন অবাক" to "ওমা! এটা কী হলো, আমি তো অবাক!",
            "কার্টুন রাগ" to "এই, আমার খাবারে হাত দিলে কে?",
            "কার্টুন গান" to "লা লা লা, আজকে মনটা ফুরফুরে!",
            "কার্টুন ঘুম" to "হাই তুলছি, ঘুম পাচ্ছে খুব!",
            "কার্টুন জয়" to "ইয়াহু! আমি জিতে গেছি, আমি জিতে গেছি!",
            "কার্টুন সরি" to "সরি সরি, ভুল হয়ে গেছে, আর হবে না!"
        ) +
        bn("fn", "মজা",
            "হাসি থামে না" to "হা হা হা, হাসি থামছেই না!",
            "কী বললে" to "কী বললে? আবার বলো তো!",
            "মজা পাইছি" to "আজকে সেই মজা পাইছি ভাই!",
            "ভাইরাল হবে" to "এটা তো ভাইরাল হয়ে যাবে!",
            "চিল করো" to "চিল করো ভাই, সব ঠিক হয়ে যাবে।",
            "সেই লেভেল" to "সেই লেভেলের খেলা হইছে আজকে!",
            "পেট ব্যথা" to "হাসতে হাসতে পেট ব্যথা হয়ে গেছে!",
            "নাটক কম করো" to "নাটক কম করো, আসল কথা বলো!",
            "বস মানুষ" to "তুমি তো বস মানুষ ভাই!",
            "খাওয়া হবে" to "আজকে জমিয়ে খাওয়া হবে!",
            "ঘুম পাচ্ছে" to "ঘুম পাচ্ছে, চোখ খুলতে পারছি না!",
            "টাকা নাই" to "পকেট খালি, টাকা নাই ভাই!",
            "সেলফি তোলো" to "সেলফি তোলো, পোজ দাও সবাই!",
            "আড্ডা জমেছে" to "আড্ডা জমে গেছে, কেউ উঠো না!"
        ) +
        bn("rc", "রিঅ্যাকশন",
            "ওয়াও" to "ওয়াও! অসাধারণ!",
            "সাবাস" to "সাবাস! এই তো চাই!",
            "আফসোস" to "ইশ, অল্পের জন্য মিস হয়ে গেল।",
            "অভিনন্দন" to "অভিনন্দন! তুমি পেরেছো।",
            "চলো শুরু করি" to "চলো, শুরু করা যাক!",
            "আবার হবে" to "মন খারাপ করো না, আবার হবে।",
            "অবিশ্বাস্য" to "অবিশ্বাস্য! এটা কীভাবে সম্ভব?",
            "দারুণ" to "দারুণ হয়েছে, মন ভরে গেল!",
            "চেষ্টা করো" to "চেষ্টা চালিয়ে যাও, সফল হবেই!",
            "ভয় পেয়ো না" to "ভয় পেয়ো না, আমি আছি তো!",
            "শান্ত হও" to "শান্ত হও, সব ঠিক আছে।",
            "এগিয়ে যাও" to "এগিয়ে যাও, থামবে না কখনো!"
        ) +
        bn("lv", "লাভ/অ্যাটিটিউড",
            "ভালোবাসি" to "তোমাকে অনেক ভালোবাসি, সত্যি বলছি।",
            "মিস করি" to "প্রতিদিন তোমাকে মিস করি।",
            "তুমি আমার" to "তুমি শুধু আমার, আর কারো না।",
            "অ্যাটিটিউড" to "আমার অ্যাটিটিউড আমার স্টাইল, বুঝলে?",
            "রাজা আমি" to "আমি আমার জগতের রাজা!",
            "কেউ পারবে না" to "আমাকে হারানো এত সহজ না!",
            "স্টাইল আমার" to "স্টাইল আমার, নিয়মও আমার!",
            "মন জিতেছো" to "তুমি আমার মন জিতে নিয়েছো।",
            "পাশে থেকো" to "সারাজীবন পাশে থেকো, এটাই চাই।",
            "হাসি তোমার" to "তোমার হাসি আমার সবচেয়ে প্রিয়।",
            "স্বপ্ন তুমি" to "তুমি আমার সব স্বপ্নের শুরু।",
            "ভরসা রাখো" to "আমার উপর ভরসা রাখো, কখনো ভাঙবো না।"
        ) +
        en("en",
            "Hello bro" to "Hello bro, can you hear me?",
            "Let's go" to "Let's go team, push now!",
            "Nice shot" to "Nice shot! That was amazing.",
            "Cover me" to "Cover me, I am healing.",
            "Victory" to "Victory! We are the champions!",
            "Thank you" to "Thank you so much, my friend.",
            "Wait a moment" to "Wait a moment please.",
            "Good game" to "Good game everyone, well played.",
            "I love you" to "I love you so much!",
            "You are cute" to "You are so cute, my friend!",
            "Funny time" to "Ha ha ha, this is so funny!",
            "See you soon" to "See you soon, take care!"
        )
}

object ClipStore {
    private fun metaFile(ctx: Context) = File(ctx.filesDir, "custom_clips.json")
    fun clipsDir(ctx: Context): File = File(ctx.filesDir, "clips").apply { mkdirs() }

    fun custom(ctx: Context): MutableList<Clip> {
        val f = metaFile(ctx)
        if (!f.exists()) return mutableListOf()
        return try {
            val arr = JSONArray(f.readText())
            val out = mutableListOf<Clip>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val file = File(o.optString("file")).name
                if (file.isEmpty()) continue
                val clip = Clip(
                    o.optString("id", "c$i"),
                    o.optString("title", "আমার ক্লিপ").ifBlank { "আমার ক্লিপ" },
                    "আমার ক্লিপ", "", "bn", file)
                if (File(clipsDir(ctx), file).exists()) out.add(clip)
            }
            out
        } catch (e: Exception) { mutableListOf() }
    }

    private fun save(ctx: Context, list: List<Clip>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("id", it.id).put("title", it.title).put("file", it.fileName)) }
        metaFile(ctx).writeText(arr.toString())
    }

    fun displayName(ctx: Context, uri: Uri): String {
        var name = "clip"
        try {
            ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
                val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (i >= 0 && c.moveToFirst()) name = c.getString(i) ?: name
            }
        } catch (e: Exception) { }
        return name
    }

    fun importAudio(ctx: Context, uri: Uri): Clip? {
        val raw = displayName(ctx, uri)
        val ext = raw.substringAfterLast('.', "mp3").lowercase()
        if (ext !in listOf("mp3", "wav", "ogg", "m4a", "aac")) return null
        val id = "c" + System.currentTimeMillis()
        val fileName = "$id.$ext"
        val out = File(clipsDir(ctx), fileName)
        try {
            val input = ctx.contentResolver.openInputStream(uri) ?: return null
            input.use { ins ->
                out.outputStream().use { os ->
                    val buf = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val n = ins.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > MAX_CLIP_BYTES) { out.delete(); return null }
                        os.write(buf, 0, n)
                    }
                }
            }
            if (out.length() == 0L) { out.delete(); return null }
        } catch (e: Exception) {
            out.delete(); return null
        }
        val title = raw.substringBeforeLast('.').ifBlank { "আমার ক্লিপ" }
        val clip = Clip(id, title, "আমার ক্লিপ", "", "bn", fileName)
        val list = custom(ctx); list.add(clip); save(ctx, list)
        return clip
    }

    fun delete(ctx: Context, clip: Clip) {
        File(clipsDir(ctx), clip.fileName).delete()
        save(ctx, custom(ctx).filter { it.id != clip.id })
    }

    /** Export custom clips as .sfvoice (zip: manifest.json + audio/). Returns clip count, -1 on error. */
    fun exportPack(ctx: Context, uri: Uri): Int {
        val list = custom(ctx)
        try {
        ctx.contentResolver.openOutputStream(uri)?.use { os ->
            ZipOutputStream(os).use { zip ->
                val arr = JSONArray()
                list.forEach { arr.put(JSONObject().put("title", it.title).put("file", it.fileName)) }
                val manifest = JSONObject().put("app", "Shadow FF Voice").put("format", 1).put("clips", arr)
                zip.putNextEntry(ZipEntry("manifest.json"))
                zip.write(manifest.toString().toByteArray(Charsets.UTF_8)); zip.closeEntry()
                list.forEach { c ->
                    val f = File(clipsDir(ctx), c.fileName)
                    if (f.exists()) {
                        zip.putNextEntry(ZipEntry("audio/" + c.fileName))
                        f.inputStream().use { it.copyTo(zip) }; zip.closeEntry()
                    }
                }
            }
        } ?: return -1
        } catch (e: Exception) { return -1 }
        return list.size
    }

    /** Import .sfvoice pack. Returns imported count, -1 on error. */
    fun importPack(ctx: Context, uri: Uri): Int {
        var manifest: JSONObject? = null
        val audio = mutableMapOf<String, ByteArray>()
        var totalBytes = 0L
        try {
            ctx.contentResolver.openInputStream(uri)?.use { input ->
                ZipInputStream(input).use { zip ->
                    var e = zip.nextEntry
                    while (e != null) {
                        val name = e.name
                        // Zip-slip + zip-bomb guards: plain names under
                        // audio/ only, per-file and total size caps.
                        if (name == "manifest.json") {
                            val bytes = readCapped(zip, 1024 * 1024) ?: return -1
                            manifest = JSONObject(bytes.toString(Charsets.UTF_8))
                        } else if (name.startsWith("audio/") && audio.size < MAX_PACK_CLIPS) {
                            val base = File(name).name
                            if (base.isNotEmpty() && !base.contains("..")) {
                                val bytes = readCapped(zip, MAX_CLIP_BYTES) ?: return -1
                                totalBytes += bytes.size
                                if (totalBytes > MAX_PACK_BYTES) return -1
                                audio[base] = bytes
                            }
                        }
                        zip.closeEntry(); e = zip.nextEntry
                    }
                }
            } ?: return -1
        } catch (ex: Exception) { return -1 }
        val m = manifest ?: return -1
        val arr = m.optJSONArray("clips") ?: return -1
        val list = custom(ctx); var count = 0
        for (i in 0 until minOf(arr.length(), MAX_PACK_CLIPS)) {
            val o = arr.optJSONObject(i) ?: continue
            val src = File(o.optString("file")).name
            val bytes = audio[src] ?: continue
            val ext = src.substringAfterLast('.', "mp3").lowercase()
            if (ext !in listOf("mp3", "wav", "ogg", "m4a", "aac")) continue
            val id = "c" + System.currentTimeMillis() + "_" + i
            val fileName = "$id.$ext"
            try { File(clipsDir(ctx), fileName).writeBytes(bytes) }
            catch (e: Exception) { continue }
            list.add(Clip(id, o.optString("title", "আমার ক্লিপ").ifBlank { "আমার ক্লিপ" },
                "আমার ক্লিপ", "", "bn", fileName))
            count++
        }
        if (count > 0) save(ctx, list)
        return count
    }

    private fun readCapped(zip: ZipInputStream, cap: Long): ByteArray? {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val n = zip.read(buf)
            if (n < 0) break
            total += n
            if (total > cap) return null
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    private const val MAX_CLIP_BYTES = 30L * 1024 * 1024
    private const val MAX_PACK_BYTES = 120L * 1024 * 1024
    private const val MAX_PACK_CLIPS = 200
}

object RootCheck {
    fun isRooted(): Boolean {
        val paths = listOf("/system/bin/su", "/system/xbin/su", "/sbin/su", "/su/bin/su", "/data/local/xbin/su", "/data/local/bin/su")
        if (paths.any { File(it).exists() }) return true
        return android.os.Build.TAGS?.contains("test-keys") == true
    }
}
