package dev.tnxport.android

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.util.ArrayDeque

/**
 * The "achievement unlocked" pop-up, drawn over whatever is on screen (the game) with "Display over other apps".
 * One at a time, from a queue. Without that permission each unlock becomes a notification instead.
 */
object Popups {
    private const val SHOW_MS = 4500L
    private const val ANIM_MS = 350L

    private val queue = ArrayDeque<Unlock>()
    private var showing = false
    private val main = Handler(Looper.getMainLooper())
    private var notifId = 1000

    private val ctx: Context get() = App.instance

    fun canOverlay() = Settings.canDrawOverlays(ctx)

    /** Main thread only. */
    fun show(unlocks: List<Unlock>) {
        if (!canOverlay()) { unlocks.forEach { notify(it) }; return }
        queue.addAll(unlocks)
        if (!showing) next()
    }

    fun test() = show(listOf(Unlock("0000000000000000", "TrophyNX Android", "test", "It works!",
        "This is what an unlock looks like over your game", "gold", 50)))

    private fun next() {
        val u = queue.poll() ?: run { showing = false; return }
        showing = true
        val wm = ctx.getSystemService(WindowManager::class.java)
        val view = card(u)
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            // Never takes focus or touches: the game keeps all input.
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(20)
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        try {
            wm.addView(view, lp)
        } catch (e: Exception) {   // permission revoked meanwhile
            notify(u); showing = false; next(); return
        }
        view.alpha = 0f
        view.translationY = -dp(40).toFloat()
        view.animate().alpha(1f).translationY(0f).setDuration(ANIM_MS).start()
        main.postDelayed({
            view.animate().alpha(0f).translationY(-dp(40).toFloat()).setDuration(ANIM_MS)
                .setListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(a: Animator) {
                        try { wm.removeView(view) } catch (_: Exception) {}
                        next()
                    }
                }).start()
        }, SHOW_MS)
    }

    private fun tierColor(tier: String) = when (tier.lowercase()) {
        "platinum" -> Color.rgb(0xB8, 0xE0, 0xF0)
        "gold" -> Color.rgb(0xFF, 0xC8, 0x2E)
        "silver" -> Color.rgb(0xC8, 0xCD, 0xD2)
        else -> Color.rgb(0xCD, 0x85, 0x45)   // bronze
    }

    private fun card(u: Unlock): View {
        val c = ctx
        val root = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(12), dp(20), dp(12))
            background = GradientDrawable().apply {
                cornerRadius = dp(18).toFloat()
                setColor(Color.argb(235, 18, 20, 26))
                setStroke(dp(1), Color.argb(90, 255, 255, 255))
            }
            elevation = dp(8).toFloat()
            minimumWidth = dp(300)
        }
        val medal = ImageView(c).apply {
            setImageResource(R.drawable.ic_trophy)
            setColorFilter(Color.rgb(24, 24, 28))
            setPadding(dp(9), dp(9), dp(9), dp(9))
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(tierColor(u.tier)) }
        }
        root.addView(medal, LinearLayout.LayoutParams(dp(46), dp(46)))
        val text = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), 0, 0, 0) }
        text.addView(label("Achievement unlocked  ·  ${u.points} pts", 11f, tierColor(u.tier), bold = true))
        text.addView(label(u.name, 16f, Color.WHITE, bold = true))
        text.addView(label(u.game, 12f, Color.argb(170, 255, 255, 255)))
        root.addView(text, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        return root
    }

    private fun label(s: String, sp: Float, color: Int, bold: Boolean = false) = TextView(ctx).apply {
        text = s
        setTextColor(color)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        if (bold) typeface = Typeface.DEFAULT_BOLD
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        maxWidth = dp(320)
    }

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), ctx.resources.displayMetrics).toInt()

    private fun openApp() = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun notify(u: Unlock) = post(Notification.Builder(ctx, App.CH_UNLOCK)
        .setSmallIcon(R.drawable.ic_trophy)
        .setContentTitle("🏆 ${u.name}")
        .setContentText("${u.game} · ${u.desc}")
        .setContentIntent(openApp())
        .setAutoCancel(true)
        .build())

    /** The first read of an existing save: everything it already earned, in one notification. */
    fun summary(game: String, unlocks: List<Unlock>) = post(Notification.Builder(ctx, App.CH_UNLOCK)
        .setSmallIcon(R.drawable.ic_trophy)
        .setContentTitle("$game: ${unlocks.size} achievements synced")
        .setContentText(unlocks.joinToString(", ") { it.name })
        .setStyle(Notification.BigTextStyle().bigText(unlocks.joinToString("\n") { "• ${it.name}" }))
        .setContentIntent(openApp())
        .setAutoCancel(true)
        .build())

    private fun post(n: Notification) {
        try { ctx.getSystemService(NotificationManager::class.java).notify(notifId++, n) } catch (_: SecurityException) {}
    }
}
