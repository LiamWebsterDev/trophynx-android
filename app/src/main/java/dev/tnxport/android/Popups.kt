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
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.view.animation.OvershootInterpolator
import android.widget.LinearLayout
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

    /** A sample pop-up of each kind (Settings). */
    fun test(tier: String = "gold") = show(listOf(Unlock("0000000000000000", "TrophyNX Android", "test",
        when (tier) { "platinum" -> "Completionist"; "gold" -> "It works!"; "silver" -> "Silver Lining"; else -> "First Steps" },
        "This is what an unlock looks like over your game", tier,
        when (tier) { "platinum" -> 100; "gold" -> 50; "silver" -> 25; else -> 10 }, 12, 33)))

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
        Sounds.unlock(u.tier)
        view.alpha = 0f
        view.translationY = -dp(50).toFloat()
        view.scaleX = 0.92f
        view.scaleY = 0.92f
        view.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f).setDuration(ANIM_MS)
            .setInterpolator(OvershootInterpolator(1.4f)).start()
        // The medal pops in a beat later.
        view.findViewWithTag<View>("medal")?.let { m ->
            m.scaleX = 0.3f; m.scaleY = 0.3f
            m.animate().scaleX(1f).scaleY(1f).setStartDelay(ANIM_MS / 2).setDuration(ANIM_MS)
                .setInterpolator(OvershootInterpolator(3f)).start()
        }
        main.postDelayed({
            view.animate().alpha(0f).translationY(-dp(40).toFloat()).setDuration(ANIM_MS)
                .setInterpolator(null)
                .setListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(a: Animator) {
                        try { wm.removeView(view) } catch (_: Exception) {}
                        next()
                    }
                }).start()
        }, SHOW_MS)
    }

    /** Debug aid: draws the pop-up card of each tier into one PNG (no window needed). */
    fun renderPreview(out: java.io.File) {
        val cards = listOf("bronze", "silver", "gold", "platinum").map { t ->
            card(Unlock("0", "The Legend of Zelda: Breath of the Wild", "x",
                when (t) { "platinum" -> "Completionist"; "gold" -> "The Sword That Seals the Darkness"; "silver" -> "Divine Beast Vah Ruta"; else -> "Sheikah Slate" },
                "", t, when (t) { "platinum" -> 100; "gold" -> 50; "silver" -> 25; else -> 5 }, 12, 33))
        }
        val spec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        cards.forEach { it.measure(spec, spec); it.layout(0, 0, it.measuredWidth, it.measuredHeight) }
        val w = cards.maxOf { it.measuredWidth } + dp(32)
        val h = cards.sumOf { it.measuredHeight + dp(16) } + dp(16)
        val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        canvas.drawColor(Color.rgb(40, 60, 50))   // stands in for a game behind the pop-up
        var y = dp(16).toFloat()
        for (v in cards) {
            canvas.save(); canvas.translate(dp(16).toFloat(), y); v.draw(canvas); canvas.restore()
            y += v.measuredHeight + dp(16)
        }
        out.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun card(u: Unlock): View {
        val c = ctx
        val tier = Ui.tierColor(u.tier)
        // Outer frame: a gradient border in the tier colour; inner: the dark card.
        val frame = FrameLayout(c).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(tier, Color.argb(120, Color.red(tier), Color.green(tier), Color.blue(tier)), Ui.ACCENT2)).apply {
                cornerRadius = dp(22).toFloat()
            }
            setPadding(dp(2), dp(2), dp(2), dp(2))
            elevation = dp(10).toFloat()
        }
        val root = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(12), dp(16), dp(12))
            background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.rgb(28, 26, 38), Color.rgb(14, 15, 22))).apply { cornerRadius = dp(20).toFloat() }
            minimumWidth = dp(320)
        }
        frame.addView(root)
        root.addView(Ui.medal(c, u.tier, 52).apply { tag = "medal" })

        val text = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), 0, dp(12), 0) }
        text.addView(Ui.text(c, "ACHIEVEMENT UNLOCKED", 10.5f, tier, bold = true).apply { letterSpacing = 0.14f })
        text.addView(Ui.text(c, u.name, 17f, Ui.TEXT, bold = true, lines = 1).apply { maxWidth = dp(260) })
        text.addView(Ui.text(c, u.game, 12f, Ui.DIM, lines = 1).apply { maxWidth = dp(260) })
        if (u.total > 0) text.addView(LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6), 0, 0)
            addView(ProgressBarView(c, 4).apply {
                progress = u.done.toFloat() / u.total
                colors = intArrayOf(tier, Ui.ACCENT2)
                layoutParams = LinearLayout.LayoutParams(dp(170), LinearLayout.LayoutParams.WRAP_CONTENT)
            })
            addView(Ui.text(c, "${u.done}/${u.total}", 11f, Ui.TEXT, bold = true).apply { setPadding(dp(8), 0, 0, 0) })
        })
        root.addView(text)

        root.addView(Ui.text(c, "+${u.points}", 15f, Color.rgb(20, 16, 6), bold = true).apply {
            setPadding(dp(10), dp(5), dp(10), dp(5))
            background = Ui.rounded(tier, dp(100).toFloat())
        })
        return frame
    }

    private fun dp(v: Int) = Ui.dp(ctx, v)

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
