package dev.tnxport.android

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** The app's look: colours, type and the few custom views, shared by every screen. */
object Ui {
    val BG = Color.rgb(10, 11, 16)
    val SURFACE = Color.rgb(22, 24, 33)
    val SURFACE_HI = Color.rgb(32, 35, 48)
    val LINE = Color.argb(28, 255, 255, 255)
    val TEXT = Color.rgb(240, 242, 248)
    val DIM = Color.rgb(140, 146, 162)
    val FAINT = Color.rgb(90, 95, 110)
    val ACCENT = Color.rgb(255, 196, 64)
    val ACCENT2 = Color.rgb(124, 92, 255)
    val GOOD = Color.rgb(94, 214, 150)
    val WARN = Color.rgb(255, 160, 90)
    val BAD = Color.rgb(255, 99, 99)

    fun tierColor(tier: String) = when (tier.lowercase()) {
        "platinum" -> Color.rgb(160, 225, 245)
        "gold" -> Color.rgb(255, 200, 46)
        "silver" -> Color.rgb(200, 206, 214)
        else -> Color.rgb(214, 135, 72)
    }

    fun tierDark(tier: String) = when (tier.lowercase()) {
        "platinum" -> Color.rgb(40, 110, 140)
        "gold" -> Color.rgb(150, 95, 0)
        "silver" -> Color.rgb(95, 102, 115)
        else -> Color.rgb(110, 58, 25)
    }

    val TIERS = listOf("platinum", "gold", "silver", "bronze")

    /** Two colours for a game's tile, picked from its title id so each game keeps its own. */
    fun gameColors(titleId: String): IntArray {
        val h = (titleId.hashCode().toLong() and 0xffffffffL) % 360
        val a = Color.HSVToColor(floatArrayOf(h.toFloat(), 0.62f, 0.78f))
        val b = Color.HSVToColor(floatArrayOf(((h + 48) % 360).toFloat(), 0.72f, 0.42f))
        return intArrayOf(a, b)
    }

    fun dp(c: Context, v: Number) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), c.resources.displayMetrics).toInt()

    fun text(c: Context, s: CharSequence, sp: Float, color: Int = TEXT, bold: Boolean = false, lines: Int = 0) =
        TextView(c).apply {
            text = s
            setTextColor(color)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
            typeface = if (bold) Typeface.create("sans-serif-medium", Typeface.BOLD) else Typeface.create("sans-serif", Typeface.NORMAL)
            if (lines > 0) { maxLines = lines; ellipsize = TextUtils.TruncateAt.END }
        }

    fun label(c: Context, s: String, color: Int = DIM) = text(c, s.uppercase(), 11f, color, bold = true).apply { letterSpacing = 0.12f }

    fun rounded(color: Int, radius: Float, stroke: Int = 0, strokeColor: Int = LINE) = GradientDrawable().apply {
        cornerRadius = radius
        setColor(color)
        if (stroke > 0) setStroke(stroke, strokeColor)
    }

    fun gradient(colors: IntArray, radius: Float, orientation: GradientDrawable.Orientation = GradientDrawable.Orientation.TL_BR) =
        GradientDrawable(orientation, colors).apply { cornerRadius = radius }

    /** A tappable card: rounded surface with a ripple. */
    fun card(c: Context, color: Int = SURFACE, radius: Int = 20): LinearLayout = LinearLayout(c).apply {
        orientation = LinearLayout.VERTICAL
        background = RippleDrawable(ColorStateList.valueOf(Color.argb(40, 255, 255, 255)),
            rounded(color, dp(c, radius).toFloat(), dp(c, 1)), null)
        setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 14))
    }

    /** A pill button. primary: filled with the accent; otherwise a quiet outline. */
    fun pill(c: Context, s: String, primary: Boolean = false, color: Int = ACCENT, onClick: () -> Unit) = TextView(c).apply {
        text = s
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        setTextColor(if (primary) Color.rgb(20, 16, 6) else TEXT)
        setPadding(dp(c, 18), dp(c, 10), dp(c, 18), dp(c, 10))
        val bg = if (primary) rounded(color, dp(c, 100).toFloat()) else rounded(SURFACE_HI, dp(c, 100).toFloat(), dp(c, 1))
        background = RippleDrawable(ColorStateList.valueOf(Color.argb(70, 255, 255, 255)), bg, null)
        isClickable = true
        setOnClickListener { Sounds.tap(); onClick() }
    }

    fun chip(c: Context, s: String, dotColor: Int, fg: Int = TEXT) = TextView(c).apply {
        text = "●  $s"
        setTextColor(fg)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        setPadding(dp(c, 12), dp(c, 6), dp(c, 12), dp(c, 6))
        background = rounded(Color.argb(40, Color.red(dotColor), Color.green(dotColor), Color.blue(dotColor)), dp(c, 100).toFloat())
        val dot = android.text.SpannableString(text)
        dot.setSpan(android.text.style.ForegroundColorSpan(dotColor), 0, 1, 0)
        text = dot
    }

    /** The round medal: tier colour with the trophy, grey with a lock when still locked. */
    fun medal(c: Context, tier: String, sizeDp: Int, locked: Boolean = false) = ImageView(c).apply {
        setImageResource(if (locked) R.drawable.ic_lock else R.drawable.ic_trophy)
        val pad = dp(c, sizeDp * 0.22f)
        setPadding(pad, pad, pad, pad)
        if (locked) {
            setColorFilter(FAINT)
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(SURFACE_HI) }
        } else {
            setColorFilter(Color.argb(220, 20, 16, 10))
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(tierColor(tier), tierDark(tier))).apply {
                shape = GradientDrawable.OVAL
            }
        }
        layoutParams = LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp))
    }

    fun space(c: Context, hDp: Int) = View(c).apply { layoutParams = LinearLayout.LayoutParams(1, dp(c, hDp)) }

    fun row(c: Context, gravity: Int = Gravity.CENTER_VERTICAL) = LinearLayout(c).apply {
        orientation = LinearLayout.HORIZONTAL
        this.gravity = gravity
    }

    fun weight(v: View, w: Float = 1f): View { v.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, w); return v }
    fun gap(v: View, startDp: Int): View {
        v.layoutParams = (v.layoutParams as? LinearLayout.LayoutParams ?: LinearLayout.LayoutParams(-2, -2)).apply { marginStart = dp(v.context, startDp) }
        return v
    }
}

/** A progress ring with the percentage in the middle. */
class ProgressRing(c: Context, private val sizeDp: Int, private val strokeDp: Float = 10f) : View(c) {
    var progress = 0f
        set(v) { field = v.coerceIn(0f, 1f); invalidate() }
    var colors = intArrayOf(Ui.ACCENT, Ui.ACCENT2)
    var centerText = ""
    var subText = ""

    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.argb(45, 255, 255, 255); strokeCap = Paint.Cap.ROUND }
    private val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val big = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Ui.TEXT; textAlign = Paint.Align.CENTER; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD) }
    private val small = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Ui.DIM; textAlign = Paint.Align.CENTER; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); letterSpacing = 0.1f }

    override fun onMeasure(w: Int, h: Int) { val s = Ui.dp(context, sizeDp); setMeasuredDimension(s, s) }

    override fun onDraw(canvas: Canvas) {
        val s = width.toFloat()
        val sw = Ui.dp(context, strokeDp).toFloat()
        val r = RectF(sw / 2, sw / 2, s - sw / 2, s - sw / 2)
        track.strokeWidth = sw
        arc.strokeWidth = sw
        arc.shader = LinearGradient(0f, 0f, s, s, colors[0], colors[1], Shader.TileMode.CLAMP)
        canvas.drawArc(r, 0f, 360f, false, track)
        if (progress > 0f) canvas.drawArc(r, -90f, 360f * progress, false, arc)
        big.textSize = s * 0.24f
        small.textSize = s * 0.085f
        canvas.drawText(centerText, s / 2, s / 2 + big.textSize * 0.30f, big)
        if (subText.isNotEmpty()) canvas.drawText(subText.uppercase(), s / 2, s / 2 + big.textSize * 0.30f + small.textSize * 1.8f, small)
    }
}

/** A thin rounded progress bar. */
class ProgressBarView(c: Context, private val heightDp: Int = 6) : View(c) {
    var progress = 0f
        set(v) { field = v.coerceIn(0f, 1f); invalidate() }
    var colors = intArrayOf(Ui.ACCENT, Ui.ACCENT2)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(w), Ui.dp(context, heightDp))

    override fun onDraw(canvas: Canvas) {
        val h = height.toFloat()
        p.shader = null
        p.color = Color.argb(40, 255, 255, 255)
        canvas.drawRoundRect(0f, 0f, width.toFloat(), h, h / 2, h / 2, p)
        if (progress <= 0f) return
        val w = maxOf(h, width * progress)
        p.color = Color.WHITE   // full opacity: the track's alpha would otherwise dim the gradient
        p.shader = LinearGradient(0f, 0f, w, 0f, colors[0], colors[1], Shader.TileMode.CLAMP)
        canvas.drawRoundRect(0f, 0f, w, h, h / 2, h / 2, p)
    }
}
