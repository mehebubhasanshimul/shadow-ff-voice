package com.cyberteamhelp.shadowffvoice

import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.LinearLayout
import android.widget.TextView

class ClipAdapter(
    private val ctx: Context,
    private val clips: List<Clip>,
    private val favs: Set<String>,
    private val onLongPress: ((Clip) -> Unit)? = null,
    private val onPlay: (Clip) -> Unit
) : BaseAdapter() {
    override fun getCount() = clips.size
    override fun getItem(pos: Int) = clips[pos]
    override fun getItemId(pos: Int) = pos.toLong()

    override fun getView(pos: Int, convertView: View?, parent: ViewGroup?): View {
        val clip = clips[pos]
        val cell = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = Ui.bg(Ui.CARD2, Ui.dp(ctx, 16), Color.parseColor("#2A3A6E"), 1)
            setPadding(Ui.dp(ctx, 8), Ui.dp(ctx, 12), Ui.dp(ctx, 8), Ui.dp(ctx, 12))
            minimumHeight = Ui.dp(ctx, 92)
        }
        // Play triangle drawn with text glyph shapes (not emoji): use a vector-like badge
        val badge = TextView(ctx).apply {
            text = "▶"; textSize = 15f; gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = Ui.gradient(Color.parseColor("#0077FF"), Ui.PINK, Ui.dp(ctx, 20))
            val s = Ui.dp(ctx, 38)
            layoutParams = LinearLayout.LayoutParams(s, s)
        }
        cell.addView(badge)
        cell.addView(Ui.label(ctx, clip.title, 13f, Ui.TEXT, true).apply {
            gravity = Gravity.CENTER; setPadding(0, Ui.dp(ctx, 7), 0, 0)
            maxLines = 2
        })
        val tag = when {
            clip.id in favs -> "পছন্দ · " + clip.category
            clip.isCustom -> "আমার ক্লিপ"
            else -> clip.category
        }
        cell.addView(Ui.label(ctx, tag, 10f, if (clip.id in favs) Ui.GOLD else Ui.MUTED).apply {
            gravity = Gravity.CENTER; setPadding(0, Ui.dp(ctx, 3), 0, 0)
        })
        cell.setOnClickListener { onPlay(clip) }
        cell.setOnLongClickListener { onLongPress?.invoke(clip); true }
        return cell
    }
}
