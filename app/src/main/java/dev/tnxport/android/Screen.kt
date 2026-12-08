package dev.tnxport.android

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast

/** A scrolling page in the app's look. Subclasses fill [content] in render(), called again when saves change. */
abstract class Screen : Activity() {
    protected lateinit var content: LinearLayout
    private val refresh: () -> Unit = { render() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Ui.BG
        window.navigationBarColor = Ui.BG
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(20), dp(18), dp(40))
        }
        setContentView(ScrollView(this).apply {
            setBackgroundColor(Ui.BG)
            isVerticalScrollBarEnabled = false
            addView(content)
        })
        Sounds.preload()
    }

    override fun onResume() {
        super.onResume()
        SaveWatcher.addListener(refresh)
        render()
    }

    override fun onPause() {
        SaveWatcher.removeListener(refresh)
        super.onPause()
    }

    abstract fun render()

    fun dp(v: Number) = Ui.dp(this, v)
    fun add(v: View, topDp: Int = 0): View {
        content.addView(v, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            .apply { topMargin = dp(topDp) })
        return v
    }
    fun section(title: String, topDp: Int = 26) = add(Ui.label(this, title), topDp)

    /** A round icon button (back, settings). */
    fun iconButton(icon: Int, onClick: () -> Unit) = ImageView(this).apply {
        setImageResource(icon)
        setColorFilter(Ui.TEXT)
        setPadding(dp(10), dp(10), dp(10), dp(10))
        background = Ui.rounded(Ui.SURFACE, dp(100).toFloat(), dp(1))
        layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
        setOnClickListener { Sounds.tap(); onClick() }
    }

    /** Title row: optional back button, title, optional view at the end. */
    fun header(title: String, sub: String? = null, back: Boolean = false, end: View? = null) {
        val row = Ui.row(this)
        if (back) { row.addView(iconButton(R.drawable.ic_back) { finish() }); row.addView(Ui.space(this, 1).apply { layoutParams = LinearLayout.LayoutParams(dp(12), 1) }) }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(Ui.text(this, title, if (back) 22f else 30f, Ui.TEXT, bold = true, lines = 1))
        if (sub != null) col.addView(Ui.text(this, sub, 13f, Ui.DIM, lines = 1))
        row.addView(Ui.weight(col))
        if (end != null) row.addView(end)
        add(row)
    }

    fun dialog(title: String, message: String) =
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle(title).setMessage(message)

    fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    /** The "12 / 33" progress line used on cards. */
    fun progressRow(p: Float, colors: IntArray): View = ProgressBarView(this, 6).apply { progress = p; this.colors = colors }

    fun gameTile(titleId: String, name: String, sizeDp: Int) = android.widget.TextView(this).apply {
        val initials = name.split(' ', ':', '-').filter { w -> w.isNotEmpty() && w[0].isLetterOrDigit() }
            .filter { it.lowercase() !in setOf("the", "of", "a", "and") }.take(2).joinToString("") { it.take(1).uppercase() }
        text = initials.ifEmpty { "?" }
        gravity = Gravity.CENTER
        setTextColor(Ui.TEXT)
        setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, sizeDp * 0.34f)
        typeface = android.graphics.Typeface.create("sans-serif-black", android.graphics.Typeface.BOLD)
        background = Ui.gradient(Ui.gameColors(titleId), dp(sizeDp * 0.28f).toFloat())
        layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
    }
}
