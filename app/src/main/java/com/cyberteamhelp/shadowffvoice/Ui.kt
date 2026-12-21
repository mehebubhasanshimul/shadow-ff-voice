package com.cyberteamhelp.shadowffvoice

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

object Ui {
    val BG = Color.parseColor("#070B18")
    val CARD = Color.parseColor("#101A36")
    val CARD2 = Color.parseColor("#16224A")
    val CYAN = Color.parseColor("#00E5FF")
    val PINK = Color.parseColor("#FF2E88")
    val TEXT = Color.WHITE
    val MUTED = Color.parseColor("#9FB3D9")
    val GOLD = Color.parseColor("#FFC400")

    fun dp(ctx: Context, v: Int): Int = (v * ctx.resources.displayMetrics.density).toInt()

    fun bg(color: Int, radius: Int, stroke: Int = 0, strokeW: Int = 1): GradientDrawable =
        GradientDrawable().apply {
            setColor(color); cornerRadius = radius.toFloat()
            if (stroke != 0) setStroke(strokeW, stroke)
        }

    fun gradient(c1: Int, c2: Int, radius: Int): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(c1, c2)).apply {
            cornerRadius = radius.toFloat()
        }

    fun label(ctx: Context, text: String, size: Float = 15f, color: Int = TEXT, bold: Boolean = false): TextView =
        TextView(ctx).apply {
            this.text = text; textSize = size; setTextColor(color)
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        }

    fun button(ctx: Context, text: String, primary: Boolean = false): Button =
        Button(ctx).apply {
            this.text = text; isAllCaps = false; textSize = 14f
            setTextColor(if (primary) Color.WHITE else CYAN)
            background = if (primary) gradient(Color.parseColor("#0077FF"), PINK, dp(ctx, 14))
                         else bg(CARD2, dp(ctx, 14), CYAN, 1)
            setPadding(dp(ctx, 14), dp(ctx, 10), dp(ctx, 14), dp(ctx, 10))
            stateListAnimator = null
        }

    fun chip(ctx: Context, text: String, selected: Boolean): TextView =
        TextView(ctx).apply {
            this.text = text; textSize = 13f; gravity = Gravity.CENTER
            setTextColor(if (selected) Color.BLACK else MUTED)
            background = if (selected) gradient(CYAN, Color.parseColor("#7CFFCB"), dp(ctx, 20))
                         else bg(CARD, dp(ctx, 20), Color.parseColor("#2A3A6E"), 1)
            setPadding(dp(ctx, 14), dp(ctx, 7), dp(ctx, 14), dp(ctx, 7))
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.setMargins(0, 0, dp(ctx, 8), 0); layoutParams = lp
        }

    fun card(ctx: Context): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        background = bg(CARD, dp(ctx, 18), Color.parseColor("#22315F"), 1)
        setPadding(dp(ctx, 16), dp(ctx, 14), dp(ctx, 16), dp(ctx, 14))
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        lp.setMargins(0, dp(ctx, 10), 0, 0); layoutParams = lp
    }
}
