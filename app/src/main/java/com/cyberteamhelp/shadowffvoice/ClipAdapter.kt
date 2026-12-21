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

    private class Holder(val badge: TextView, val title: TextView, val tag: TextView)

    override fun getView(pos: Int, convertView: View?, parent: ViewGroup?): View {
        val clip = clips[pos]
        // Recycle cells: creating a fresh view (and 3 infinite animators)
        // for every bind made scrolling janky and leaked animators.
        val cell: LinearLayout
        val holder: Holder
        if (convertView is LinearLayout && convertView.tag is Holder) {
            cell = convertView
            holder = convertView.tag as Holder
        } else {
            cell = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(Ui.dp(ctx, 8), Ui.dp(ctx, 12), Ui.dp(ctx, 8), Ui.dp(ctx, 12))
                minimumHeight = Ui.dp(ctx, 104)
            }
            val badge = TextView(ctx).apply {
                textSize = 22f; gravity = Gravity.CENTER
                background = Ui.accentGradient(Ui.dp(ctx, 22))
                val s = Ui.dp(ctx, 44)
                layoutParams = LinearLayout.LayoutParams(s, s)
            }
            val title = Ui.label(ctx, "", 13f, Ui.TEXT, true).apply {
                gravity = Gravity.CENTER; setPadding(0, Ui.dp(ctx, 7), 0, 0)
                maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END
            }
            val tag = Ui.label(ctx, "", 10f, Ui.MUTED).apply {
                gravity = Gravity.CENTER; setPadding(0, Ui.dp(ctx, 3), 0, 0)
                maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
            }
            cell.addView(badge); cell.addView(title); cell.addView(tag)
            holder = Holder(badge, title, tag)
            cell.tag = holder
            Ui.bounce(badge, (pos % 6) * 130L)
        }
        cell.background = Ui.bg(Color.argb(235, 22, 34, 74), Ui.dp(ctx, 16),
            if (clip.id in favs) Ui.GOLD else Color.parseColor("#2A3A6E"), 1)
        holder.badge.text = clip.emoji
        holder.badge.contentDescription = clip.title
        holder.title.text = clip.title
        holder.tag.text = when {
            clip.id in favs -> "⭐ " + clip.category
            clip.isCustom -> "🎵 আমার ক্লিপ"
            else -> clip.category
        }
        holder.tag.setTextColor(if (clip.id in favs) Ui.GOLD else Ui.MUTED)
        cell.contentDescription = clip.title + " বাজাও"
        cell.setOnClickListener { Ui.pop(cell); onPlay(clip) }
        cell.setOnLongClickListener { onLongPress?.invoke(clip); true }
        return cell
    }
}
