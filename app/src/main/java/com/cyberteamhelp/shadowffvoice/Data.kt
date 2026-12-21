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
}

object Phrases {
    val categories = listOf("সব", "পছন্দ", "গেম", "মজা", "কল", "রিঅ্যাকশন", "English", "আমার ক্লিপ")
    val builtIn: List<Clip> = listOf(
        Clip("g1", "আসসালামু আলাইকুম", "কল", "আসসালামু আলাইকুম, কেমন আছো?", "bn"),
        Clip("g2", "হ্যালো ভাই", "কল", "হ্যালো ভাই, শুনতে পাচ্ছো?", "bn"),
        Clip("g3", "কেমন আছো", "কল", "কেমন আছো? অনেকদিন পর কথা হচ্ছে।", "bn"),
        Clip("g4", "এক মিনিট দাঁড়াও", "কল", "এক মিনিট দাঁড়াও, আমি আসছি।", "bn"),
        Clip("g5", "পরে কল দিচ্ছি", "কল", "এখন ব্যস্ত আছি, পরে কল দিচ্ছি।", "bn"),
        Clip("g6", "ধন্যবাদ", "কল", "অনেক অনেক ধন্যবাদ তোমাকে।", "bn"),
        Clip("p1", "রাশ করো", "গেম", "সবাই রাশ করো, এখনই অ্যাটাক!", "bn"),
        Clip("p2", "কভার দাও", "গেম", "আমাকে কভার দাও, আমি হিল করছি।", "bn"),
        Clip("p3", "এনিমি সামনে", "গেম", "সাবধান, এনিমি সামনে আছে!", "bn"),
        Clip("p4", "বুয়াহ", "গেম", "বুয়াহ! আমরা জিতে গেছি!", "bn"),
        Clip("p5", "রিভাইভ দাও", "গেম", "ভাই রিভাইভ দাও, আমি ডাউন হয়ে গেছি।", "bn"),
        Clip("p6", "লুট করো", "গেম", "তাড়াতাড়ি লুট করে জোনে চলো।", "bn"),
        Clip("p7", "হেডশট", "গেম", "হেডশট! এক গুলিতেই শেষ!", "bn"),
        Clip("p8", "টিম ওয়ার্ক", "গেম", "টিম ওয়ার্ক থাকলেই জয় নিশ্চিত।", "bn"),
        Clip("f1", "হাসি থামে না", "মজা", "হা হা হা, হাসি থামছেই না!", "bn"),
        Clip("f2", "কী বললে", "মজা", "কী বললে? আবার বলো তো!", "bn"),
        Clip("f3", "মজা পাইছি", "মজা", "আজকে সেই মজা পাইছি ভাই!", "bn"),
        Clip("f4", "ভাইরাল হবে", "মজা", "এটা তো ভাইরাল হয়ে যাবে!", "bn"),
        Clip("f5", "চিল করো", "মজা", "চিল করো ভাই, সব ঠিক হয়ে যাবে।", "bn"),
        Clip("f6", "সেই লেভেল", "মজা", "সেই লেভেলের খেলা হইছে আজকে!", "bn"),
        Clip("r1", "ওয়াও", "রিঅ্যাকশন", "ওয়াও! অসাধারণ!", "bn"),
        Clip("r2", "সাবাস", "রিঅ্যাকশন", "সাবাস! এই তো চাই!", "bn"),
        Clip("r3", "আফসোস", "রিঅ্যাকশন", "ইশ, অল্পের জন্য মিস হয়ে গেল।", "bn"),
        Clip("r4", "অভিনন্দন", "রিঅ্যাকশন", "অভিনন্দন! তুমি পেরেছো।", "bn"),
        Clip("r5", "চলো শুরু করি", "রিঅ্যাকশন", "চলো, শুরু করা যাক!", "bn"),
        Clip("r6", "আবার হবে", "রিঅ্যাকশন", "মন খারাপ করো না, আবার হবে।", "bn"),
        Clip("e1", "Hello bro", "English", "Hello bro, can you hear me?", "en"),
        Clip("e2", "Let's go", "English", "Let's go team, push now!", "en"),
        Clip("e3", "Nice shot", "English", "Nice shot! That was amazing.", "en"),
        Clip("e4", "Cover me", "English", "Cover me, I am healing.", "en"),
        Clip("e5", "Victory", "English", "Victory! We are the champions!", "en"),
        Clip("e6", "Thank you", "English", "Thank you so much, my friend.", "en"),
        Clip("e7", "Wait a moment", "English", "Wait a moment please.", "en"),
        Clip("e8", "Good game", "English", "Good game everyone, well played.", "en")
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
            MutableList(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                Clip(o.getString("id"), o.getString("title"), "আমার ক্লিপ", "", "bn", o.getString("file"))
            }.filter { File(clipsDir(ctx), it.fileName).exists() }.toMutableList()
        } catch (e: Exception) { mutableListOf() }
    }

    private fun save(ctx: Context, list: List<Clip>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("id", it.id).put("title", it.title).put("file", it.fileName)) }
        metaFile(ctx).writeText(arr.toString())
    }

    fun displayName(ctx: Context, uri: Uri): String {
        var name = "clip"
        ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
            val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (i >= 0 && c.moveToFirst()) name = c.getString(i) ?: name
        }
        return name
    }

    fun importAudio(ctx: Context, uri: Uri): Clip? {
        val raw = displayName(ctx, uri)
        val ext = raw.substringAfterLast('.', "mp3").lowercase()
        if (ext !in listOf("mp3", "wav", "ogg", "m4a", "aac")) return null
        val id = "c" + System.currentTimeMillis()
        val fileName = "$id.$ext"
        val out = File(clipsDir(ctx), fileName)
        ctx.contentResolver.openInputStream(uri)?.use { input -> out.outputStream().use { input.copyTo(it) } } ?: return null
        val title = raw.substringBeforeLast('.').ifBlank { "আমার ক্লিপ" }
        val clip = Clip(id, title, "আমার ক্লিপ", "", "bn", fileName)
        val list = custom(ctx); list.add(clip); save(ctx, list)
        return clip
    }

    fun delete(ctx: Context, clip: Clip) {
        File(clipsDir(ctx), clip.fileName).delete()
        save(ctx, custom(ctx).filter { it.id != clip.id })
    }

    /** Export custom clips as .sfvoice (zip: manifest.json + audio/). Returns clip count. */
    fun exportPack(ctx: Context, uri: Uri): Int {
        val list = custom(ctx)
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
        return list.size
    }

    /** Import .sfvoice pack. Returns imported count, -1 on error. */
    fun importPack(ctx: Context, uri: Uri): Int {
        var manifest: JSONObject? = null
        val audio = mutableMapOf<String, ByteArray>()
        try {
            ctx.contentResolver.openInputStream(uri)?.use { input ->
                ZipInputStream(input).use { zip ->
                    var e = zip.nextEntry
                    while (e != null) {
                        val name = e.name
                        // Zip-slip guard: only plain file names under audio/
                        if (name == "manifest.json") manifest = JSONObject(zip.readBytes().toString(Charsets.UTF_8))
                        else if (name.startsWith("audio/")) {
                            val base = File(name).name
                            if (base.isNotEmpty() && !base.contains("..")) audio[base] = zip.readBytes()
                        }
                        zip.closeEntry(); e = zip.nextEntry
                    }
                }
            } ?: return -1
        } catch (ex: Exception) { return -1 }
        val m = manifest ?: return -1
        val arr = m.optJSONArray("clips") ?: return -1
        val list = custom(ctx); var count = 0
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val src = File(o.optString("file")).name
            val bytes = audio[src] ?: continue
            val ext = src.substringAfterLast('.', "mp3").lowercase()
            if (ext !in listOf("mp3", "wav", "ogg", "m4a", "aac")) continue
            val id = "c" + System.currentTimeMillis() + "_" + i
            val fileName = "$id.$ext"
            File(clipsDir(ctx), fileName).writeBytes(bytes)
            list.add(Clip(id, o.optString("title", "আমার ক্লিপ"), "আমার ক্লিপ", "", "bn", fileName))
            count++
        }
        save(ctx, list)
        return count
    }
}

object RootCheck {
    fun isRooted(): Boolean {
        val paths = listOf("/system/bin/su", "/system/xbin/su", "/sbin/su", "/su/bin/su", "/data/local/xbin/su", "/data/local/bin/su")
        if (paths.any { File(it).exists() }) return true
        return android.os.Build.TAGS?.contains("test-keys") == true
    }
}
