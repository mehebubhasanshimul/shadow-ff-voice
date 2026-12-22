package com.cyberteamhelp.shadowffvoice

import android.app.Activity
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.widget.Toast
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * In-app update system: checks GitHub latest release, shows a popup with
 * version + notes, Download button (DownloadManager, browser fallback),
 * Later button. Manual check from Settings. No silent installs — Android
 * always asks the user to confirm the APK install.
 */
object UpdateChecker {
    const val CURRENT_VERSION = "2.6.0"
    private const val API =
        "https://api.github.com/repos/mehebubhasanshimul/shadow-ff-voice/releases/latest"

    data class UpdateInfo(val version: String, val notes: String, val apkUrl: String, val pageUrl: String)

    /** Compare dotted versions; true if remote is newer than current. */
    fun isNewer(remote: String, current: String = CURRENT_VERSION): Boolean {
        fun parts(v: String) = v.trim().trimStart('v', 'V')
            .split('.').map { it.filter { c -> c.isDigit() }.toIntOrNull() ?: 0 }
        val r = parts(remote); val c = parts(current)
        for (i in 0 until maxOf(r.size, c.size)) {
            val rv = r.getOrElse(i) { 0 }; val cv = c.getOrElse(i) { 0 }
            if (rv != cv) return rv > cv
        }
        return false
    }

    /** Async check; callback on main thread with info or null (no update/error). */
    fun check(activity: Activity, manual: Boolean, onResult: (UpdateInfo?) -> Unit) {
        Thread {
            var info: UpdateInfo? = null
            try {
                val conn = URL(API).openConnection() as HttpURLConnection
                conn.connectTimeout = 8000; conn.readTimeout = 8000
                conn.setRequestProperty("Accept", "application/vnd.github+json")
                conn.setRequestProperty("User-Agent", "ShadowFFVoice/$CURRENT_VERSION")
                if (conn.responseCode == 200) {
                    val json = JSONObject(conn.inputStream.bufferedReader().readText())
                    val tag = json.optString("tag_name", "")
                    val notes = json.optString("body", "").trim()
                    var apk = ""
                    val assets = json.optJSONArray("assets")
                    if (assets != null) for (i in 0 until assets.length()) {
                        val a = assets.optJSONObject(i) ?: continue
                        if (a.optString("name", "").endsWith(".apk", true)) {
                            apk = a.optString("browser_download_url", ""); break
                        }
                    }
                    val page = json.optString("html_url", "")
                    if (tag.isNotEmpty() && isNewer(tag))
                        info = UpdateInfo(tag.trimStart('v', 'V'), notes, apk, page)
                }
                conn.disconnect()
            } catch (e: Exception) { info = null }
            activity.runOnUiThread { onResult(info) }
        }.apply { isDaemon = true; name = "update-check"; start() }
        if (manual) Toast.makeText(activity, "আপডেট চেক হচ্ছে...", Toast.LENGTH_SHORT).show()
    }

    /** Check on app open (once per launch); popup only if newer exists. */
    fun checkOnOpen(activity: Activity) {
        check(activity, manual = false) { info ->
            if (info != null && !activity.isFinishing) showPopup(activity, info)
        }
    }

    fun checkManual(activity: Activity) {
        check(activity, manual = true) { info ->
            if (activity.isFinishing) return@check
            if (info != null) showPopup(activity, info)
            else Toast.makeText(activity,
                "✅ তুমি সর্বশেষ ভার্শনেই আছো (v$CURRENT_VERSION)",
                Toast.LENGTH_LONG).show()
        }
    }

    fun showPopup(activity: Activity, info: UpdateInfo) {
        val notes = if (info.notes.isNotEmpty()) info.notes.take(600)
            else "নতুন ফিচার ও বাগ ফিক্স আছে।"
        AlertDialog.Builder(activity)
            .setTitle("🆕 নতুন আপডেট v${info.version}")
            .setMessage("তোমার ভার্শন: v$CURRENT_VERSION\nনতুন ভার্শন: v${info.version}\n\n$notes")
            .setPositiveButton("⬇️ APK ডাউনলোড") { _, _ -> download(activity, info) }
            .setNegativeButton("পরে (Later)", null)
            .show()
    }

    private fun download(activity: Activity, info: UpdateInfo) {
        val url = info.apkUrl.ifEmpty { info.pageUrl }
        if (url.isEmpty()) {
            Toast.makeText(activity, "ডাউনলোড লিংক পাওয়া যায়নি", Toast.LENGTH_LONG).show(); return
        }
        try {
            val req = DownloadManager.Request(Uri.parse(url)).apply {
                setTitle("Shadow FF Voice v${info.version}")
                setDescription("APK ডাউনলোড হচ্ছে — শেষ হলে নোটিফিকেশনে ট্যাপ করে ইনস্টল করো")
                setNotificationVisibility(
                    DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalPublicDir(
                    Environment.DIRECTORY_DOWNLOADS,
                    "shadow-ff-voice-v${info.version}.apk")
                setMimeType("application/vnd.android.package-archive")
            }
            val dm = activity.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            dm.enqueue(req)
            Toast.makeText(activity,
                "⬇️ ডাউনলোড শুরু — শেষ হলে নোটিফিকেশনে ট্যাপ করে ইনস্টল করো",
                Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            // Fallback: open in browser
            try { activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            catch (ex: Exception) {
                Toast.makeText(activity, "ডাউনলোড খোলা যায়নি", Toast.LENGTH_LONG).show()
            }
        }
    }
}
