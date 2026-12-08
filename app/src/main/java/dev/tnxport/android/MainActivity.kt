package dev.tnxport.android

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Environment
import android.provider.Settings
import android.view.Gravity
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import java.text.NumberFormat

/** Home: your totals, the latest unlocks and every game. */
class MainActivity : Screen() {
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

    override fun onResume() {
        // Debug builds only: `am start -n dev.tnxport.android/.MainActivity -e test_popup gold` shows a test pop-up.
        if (BuildConfig.DEBUG) {
            intent.getStringExtra("test_popup")?.let { intent.removeExtra("test_popup"); Popups.test(it) }
            if (intent.getBooleanExtra("render_popup", false)) { intent.removeExtra("render_popup"); Popups.renderPreview(java.io.File(filesDir, "popup_preview.png")) }
        }
        if (Environment.isExternalStorageManager()) {
            SaveWatcher.scanAll()      // fills the list (and starts the engine) in the background
            if (Prefs.watching && !SaveWatcher.running) WatcherService.start(this)
        }
        super.onResume()
    }

    override fun render() {
        content.removeAllViews()
        header("Trophies", "Peanuts Native achievements", end = iconButton(R.drawable.ic_settings) { open(SettingsActivity::class.java) })

        val states = SaveWatcher.states()
        val missing = listOf(Environment.isExternalStorageManager(), Settings.canDrawOverlays(this)).count { !it }
        if (missing > 0) add(setupBanner(missing), 18)

        add(hero(states), 18)
        add(statusRow(), 12)

        val recent = states.flatMap { s -> s.achs.filter { it.unlocked }.map { s to it } }.sortedByDescending { it.second.time }.take(12)
        if (recent.isNotEmpty()) {
            section("Latest unlocks")
            val strip = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            recent.forEach { (s, a) -> strip.addView(recentCard(s, a)) }
            add(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; clipToPadding = false; addView(strip) }, 10)
        }

        section("Games  ·  ${states.size}")
        if (states.isEmpty()) add(emptyCard(), 10)
        for (s in states) add(gameCard(s), 10)
    }

    private fun open(cls: Class<*>, extra: String? = null) {
        Sounds.open()
        startActivity(Intent(this, cls).apply { if (extra != null) putExtra("path", extra) })
    }

    private fun setupBanner(missing: Int) = Ui.card(this, Color.rgb(48, 32, 20)).apply {
        addView(Ui.text(context, "Finish setting up", 16f, Ui.WARN, bold = true))
        addView(Ui.text(context, "$missing permission${if (missing > 1) "s" else ""} still needed to read saves and show pop-ups. Tap to fix.", 13f, Ui.TEXT))
        setOnClickListener { Sounds.tap(); open(SettingsActivity::class.java) }
    }

    private fun hero(states: List<GameState>): LinearLayout {
        val unlocked = states.sumOf { it.unlocked }
        val total = states.sumOf { it.total }
        val points = states.sumOf { it.points }
        val nf = NumberFormat.getIntegerInstance()

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.gradient(intArrayOf(Color.rgb(74, 50, 180), Color.rgb(34, 24, 74), Color.rgb(18, 16, 32)), dp(26).toFloat())
            setPadding(dp(20), dp(20), dp(20), dp(18))
        }
        val top = Ui.row(this)
        top.addView(ProgressRing(this, 112, 11f).apply {
            progress = if (total == 0) 0f else unlocked.toFloat() / total
            centerText = if (total == 0) "–" else "${(progress * 100).toInt()}%"
            subText = "complete"
        })
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), 0, 0, 0) }
        col.addView(Ui.text(this, nf.format(points), 38f, Ui.TEXT, bold = true))
        col.addView(Ui.label(this, "points", Color.argb(200, 255, 255, 255)))
        col.addView(Ui.text(this, "$unlocked of $total achievements", 14f, Color.argb(220, 255, 255, 255)).apply { setPadding(0, dp(10), 0, 0) })
        col.addView(Ui.text(this, "${states.size} game${if (states.size == 1) "" else "s"}", 13f, Color.argb(160, 255, 255, 255)))
        top.addView(Ui.weight(col))
        card.addView(top)

        // Medals by tier
        val medals = Ui.row(this).apply { setPadding(0, dp(18), 0, 0) }
        for (t in Ui.TIERS) {
            val n = states.sumOf { s -> s.achs.count { it.unlocked && it.tier == t } }
            val cell = Ui.row(this)
            cell.addView(Ui.medal(this, t, 26, locked = n == 0))
            cell.addView(Ui.text(this, n.toString(), 16f, if (n > 0) Ui.TEXT else Ui.FAINT, bold = true).apply { setPadding(dp(8), 0, 0, 0) })
            medals.addView(Ui.weight(cell))
        }
        card.addView(medals)
        return card
    }

    private fun statusRow(): LinearLayout {
        val row = Ui.row(this)
        val files = Environment.isExternalStorageManager()
        val chip = when {
            !files -> Ui.chip(this, "Can't read saves yet", Ui.WARN)
            SaveWatcher.running -> Ui.chip(this, "Watching your saves", Ui.GOOD)
            else -> Ui.chip(this, "Paused", Ui.FAINT, Ui.DIM)
        }
        row.addView(chip)
        row.addView(Ui.weight(android.view.View(this)))
        if (files) {
            if (SaveWatcher.running) row.addView(Ui.pill(this, "Scan now") { toast("Scanning…"); SaveWatcher.scanAll { toast("Up to date") } })
            else row.addView(Ui.pill(this, "Start", primary = true) { WatcherService.start(this); content.postDelayed({ render() }, 300) })
        }
        return row
    }

    private fun recentCard(s: GameState, a: Ach) = Ui.card(this, Ui.SURFACE, 18).apply {
        layoutParams = LinearLayout.LayoutParams(dp(150), LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(10) }
        addView(Ui.medal(context, a.tier, 40))
        addView(Ui.text(context, a.name, 14f, Ui.TEXT, bold = true, lines = 2).apply { setPadding(0, dp(10), 0, 0) })
        addView(Ui.text(context, s.name, 11f, Ui.DIM, lines = 1))
        setOnClickListener { open(GameDetailActivity::class.java, s.folder.dir.absolutePath) }
    }

    private fun gameCard(s: GameState) = Ui.card(this).apply {
        val row = Ui.row(context)
        row.addView(gameTile(s.folder.titleId, s.name, 58))
        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), 0, dp(10), 0) }
        col.addView(Ui.text(context, s.name, 16f, Ui.TEXT, bold = true, lines = 1))
        val who = if (s.folder.user.isNotEmpty()) "  ·  user ${s.folder.user}" else ""
        val line = when (s.status) {
            "ok" -> "${s.unlocked}/${s.total}  ·  ${s.points} pts$who"
            "no_save" -> "No save yet$who"
            "needs_key" -> "Encrypted save: needs its key file$who"
            else -> "Save not readable$who"
        }
        col.addView(Ui.text(context, line, 12.5f, if (s.status == "ok") Ui.DIM else Ui.WARN, lines = 1).apply { setPadding(0, dp(2), 0, dp(8)) })
        col.addView(progressRow(s.progress, intArrayOf(Ui.gameColors(s.folder.titleId)[0], Ui.ACCENT)))
        row.addView(Ui.weight(col))
        row.addView(Ui.text(context, "${(s.progress * 100).toInt()}%", 15f, if (s.progress >= 1f) Ui.ACCENT else Ui.TEXT, bold = true))
        addView(row)
        setOnClickListener { open(GameDetailActivity::class.java, s.folder.dir.absolutePath) }
    }

    private fun emptyCard() = Ui.card(this).apply {
        addView(Ui.text(context, "No games yet", 16f, Ui.TEXT, bold = true))
        addView(Ui.text(context, "In Peanuts, open a game's page › Folders › Save folder › Pick…, and choose a folder named after " +
            "the game's title ID inside ${Prefs.roots.firstOrNull() ?: Prefs.defaultRoot} " +
            "(for example …/0100000000010000 for Super Mario Odyssey). ${App.listCount} games have achievements.", 13f, Ui.DIM)
            .apply { setPadding(0, dp(6), 0, dp(12)) })
        addView(Ui.row(context).apply { addView(Ui.pill(context, "Open settings", primary = true) { open(SettingsActivity::class.java) }) })
    }
}
