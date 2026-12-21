package com.cyberteamhelp.shadowffvoice

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.sin
import kotlin.random.Random

object Ui {
    val BG = Color.parseColor("#070B18")
    val CARD = Color.parseColor("#101A36")
    val CARD2 = Color.parseColor("#16224A")
    val CYAN = Color.parseColor("#00E5FF")
    val PINK = Color.parseColor("#FF2E88")
    val TEXT = Color.WHITE
    val MUTED = Color.parseColor("#9FB3D9")
    val GOLD = Color.parseColor("#FFC400")

    // Accent themes: id -> (name, color1, color2)
    val themes = listOf(
        Triple("neon", "Neon 💙💖", Color.parseColor("#0077FF") to PINK),
        Triple("purple", "Purple 💜💛", Color.parseColor("#7C3AED") to GOLD),
        Triple("mint", "Mint 💚💙", Color.parseColor("#00C853") to CYAN),
        Triple("fire", "Fire ❤️🧡", Color.parseColor("#FF1744") to Color.parseColor("#FF9100"))
    )
    var themeId = "neon"
    val accent1: Int get() = (themes.firstOrNull { it.first == themeId } ?: themes[0]).third.first
    val accent2: Int get() = (themes.firstOrNull { it.first == themeId } ?: themes[0]).third.second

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
    fun accentGradient(radius: Int): GradientDrawable = gradient(accent1, accent2, radius)

    fun label(ctx: Context, text: String, size: Float = 15f, color: Int = TEXT, bold: Boolean = false): TextView =
        TextView(ctx).apply {
            this.text = text; textSize = size; setTextColor(color)
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        }

    fun button(ctx: Context, text: String, primary: Boolean = false): Button =
        Button(ctx).apply {
            this.text = text; isAllCaps = false; textSize = 14f
            setTextColor(if (primary) Color.WHITE else CYAN)
            background = if (primary) accentGradient(dp(ctx, 14))
                         else bg(CARD2, dp(ctx, 14), CYAN, 1)
            setPadding(dp(ctx, 14), dp(ctx, 10), dp(ctx, 14), dp(ctx, 10))
            stateListAnimator = null
        }

    fun chip(ctx: Context, text: String, selected: Boolean): TextView =
        TextView(ctx).apply {
            this.text = text; textSize = 13f; gravity = Gravity.CENTER
            setTextColor(if (selected) Color.WHITE else MUTED)
            if (selected) setTypeface(typeface, android.graphics.Typeface.BOLD)
            background = if (selected) accentGradient(dp(ctx, 20))
                         else bg(CARD, dp(ctx, 20), Color.parseColor("#2A3A6E"), 1)
            setPadding(dp(ctx, 14), dp(ctx, 9), dp(ctx, 14), dp(ctx, 9))
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.setMargins(0, 0, dp(ctx, 8), 0); layoutParams = lp
        }

    fun card(ctx: Context): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        background = bg(Color.argb(225, 16, 26, 54), dp(ctx, 18), Color.parseColor("#22315F"), 1)
        setPadding(dp(ctx, 16), dp(ctx, 14), dp(ctx, 16), dp(ctx, 14))
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        lp.setMargins(0, dp(ctx, 10), 0, 0); layoutParams = lp
    }

    /** Animated emoji: gentle bounce + scale loop. Animators are stored in
     *  the view tag and cancelled on detach so recycled/rebuilt views do
     *  not leak infinite animators. */
    fun bounce(v: View, delay: Long = 0) {
        if (v.tag is List<*>) return // already bouncing (recycled cell)
        v.post {
            if (v.tag is List<*>) return@post
            val anims = listOf(
                ObjectAnimator.ofFloat(v, "translationY", 0f, -dp(v.context, 7).toFloat(), 0f).apply {
                    duration = 1100; repeatCount = ValueAnimator.INFINITE
                    interpolator = AccelerateDecelerateInterpolator(); startDelay = delay
                },
                ObjectAnimator.ofFloat(v, "scaleX", 1f, 1.18f, 1f).apply {
                    duration = 1100; repeatCount = ValueAnimator.INFINITE; startDelay = delay
                },
                ObjectAnimator.ofFloat(v, "scaleY", 1f, 1.18f, 1f).apply {
                    duration = 1100; repeatCount = ValueAnimator.INFINITE; startDelay = delay
                })
            v.tag = anims
            anims.forEach { it.start() }
            v.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(view: View) {}
                override fun onViewDetachedFromWindow(view: View) {
                    anims.forEach { it.cancel() }
                    if (view.tag === anims) view.tag = null
                    view.removeOnAttachStateChangeListener(this)
                }
            })
        }
    }

    /** Press pop animation. */
    fun pop(v: View) {
        v.animate().scaleX(0.92f).scaleY(0.92f).setDuration(80).withEndAction {
            v.animate().scaleX(1f).scaleY(1f).setDuration(160)
                .setInterpolator(AccelerateDecelerateInterpolator()).start()
        }.start()
    }

    /** Animated gradient-ish title: color cycling + slight scale pulse. */
    fun animateTitle(tv: TextView) {
        val colors = intArrayOf(Color.WHITE, CYAN, PINK, GOLD, Color.WHITE)
        val anim = ValueAnimator.ofArgb(*colors).apply {
            duration = 4000; repeatCount = ValueAnimator.INFINITE
            addUpdateListener { tv.setTextColor(it.animatedValue as Int) }
        }
        val anims = listOf(anim,
            ObjectAnimator.ofFloat(tv, "scaleX", 1f, 1.03f, 1f).apply {
                duration = 2000; repeatCount = ValueAnimator.INFINITE
            },
            ObjectAnimator.ofFloat(tv, "scaleY", 1f, 1.03f, 1f).apply {
                duration = 2000; repeatCount = ValueAnimator.INFINITE
            })
        anims.forEach { it.start() }
        tv.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(view: View) {}
            override fun onViewDetachedFromWindow(view: View) {
                anims.forEach { it.cancel() }
                view.removeOnAttachStateChangeListener(this)
            }
        })
    }
}

/** Sound-wave simulation visualizer: animated bars, lively while playing. */
class WaveView(ctx: Context) : View(ctx) {
    var playing = false
        set(v) { field = v; if (v) postInvalidateOnAnimation() else invalidate() }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private var phase = 0f
    private val bars = 36

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat(); val h = height.toFloat()
        if (w == 0f) return
        val step = w / bars
        val bw = step * 0.55f
        for (i in 0 until bars) {
            val t = i.toFloat() / bars
            val base = if (playing) 0.25f + 0.7f * kotlin.math.abs(sin(phase + i * 0.55f)) *
                (0.6f + 0.4f * sin(phase * 1.7f + i))
            else 0.12f + 0.08f * sin(i * 0.8f)
            val bh = (h * base).coerceAtLeast(6f)
            paint.color = blend(Ui.accent1, Ui.accent2, t)
            val x = i * step + (step - bw) / 2
            canvas.drawRoundRect(x, (h - bh) / 2, x + bw, (h + bh) / 2, bw / 2, bw / 2, paint)
        }
        if (playing && isShown) {
            phase += 0.22f
            postInvalidateOnAnimation()
        }
    }
    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility == VISIBLE && playing) postInvalidateOnAnimation()
    }
    private fun blend(c1: Int, c2: Int, t: Float): Int {
        fun ch(a: Int, b: Int) = (a + (b - a) * t).toInt()
        return Color.rgb(ch(Color.red(c1), Color.red(c2)), ch(Color.green(c1), Color.green(c2)),
            ch(Color.blue(c1), Color.blue(c2)))
    }
}

/** Floating neon particles simulation overlay (transparent, non-touch). */
class ParticlesView(ctx: Context) : View(ctx) {
    private data class P(var x: Float, var y: Float, val r: Float, val sp: Float, val color: Int, val sway: Float)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val parts = mutableListOf<P>()
    private var tick = 0f
    init { isClickable = false; isFocusable = false }
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        if (parts.isEmpty() && w > 0) {
            val cols = intArrayOf(Ui.CYAN, Ui.PINK, Ui.GOLD, Color.WHITE)
            repeat(28) {
                parts.add(P(Random.nextFloat() * w, Random.nextFloat() * h,
                    Random.nextFloat() * 4f + 1.5f, Random.nextFloat() * 1.4f + 0.4f,
                    cols[Random.nextInt(cols.size)], Random.nextFloat() * 6.28f))
            }
        }
    }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        tick += 0.03f
        for (p in parts) {
            p.y -= p.sp
            if (p.y < -10) { p.y = height + 10f; p.x = Random.nextFloat() * width }
            val x = p.x + sin(tick + p.sway) * 14f
            paint.color = p.color; paint.alpha = 130
            canvas.drawCircle(x, p.y, p.r, paint)
        }
        if (isShown) postInvalidateOnAnimation()
    }
    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility == VISIBLE) postInvalidateOnAnimation()
    }
}
