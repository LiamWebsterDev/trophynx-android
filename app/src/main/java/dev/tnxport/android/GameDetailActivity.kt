package dev.tnxport.android

import android.graphics.Color
import android.view.Gravity
import android.widget.LinearLayout
import java.text.DateFormat
import java.util.Date

/** One game: its progress, medals and every achievement, with a reset. */
class GameDetailActivity : Screen() {
    private var filter = "all"

    override fun render() {
        content.removeAllViews()
        val path = intent.getStringExtra("path") ?: return finish()
        val s = SaveWatcher.state(path) ?: run {
            header("Loading…", back = true); return
        }
        header(s.name, if (s.folder.user.isNotEmpty()) "User ${s.folder.user}" else s.folder.titleId, back = true)
        add(hero(s), 16)
        if (s.status != "ok") add(Ui.card(this, Color.rgb(48, 32, 20)).apply {
            addView(Ui.text(context, when (s.status) {
                "no_save" -> "No save in ${s.folder.dir.name} yet. Play until the game saves."
                "needs_key" -> "This game's save is encrypted. Put its key file in ${Prefs.keysDir()} (see TrophyNX's docs/encrypted-saves.md)."
                else -> "The save couldn't be read. adb logcat -s tnx shows why."
            }, 13f, Ui.WARN))
        }, 12)

        // Filter chips
        val chips = Ui.row(this)
        val unlocked = s.achs.count { it.unlocked }
        for ((key, label) in listOf("all" to "All ${s.achs.size}", "unlocked" to "Unlocked $unlocked", "locked" to "Locked ${s.achs.size - unlocked}")) {
            chips.addView(Ui.pill(this, label, primary = filter == key) { filter = key; render() }.apply {
                layoutParams = LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(8) }
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13f)
            })
        }
        add(chips, 20)

        val list = s.achs.filter { when (filter) { "unlocked" -> it.unlocked; "locked" -> !it.unlocked; else -> true } }
            .sortedWith(compareByDescending<Ach> { it.unlocked }.thenByDescending { it.time }.thenBy { Ui.TIERS.indexOf(it.tier) })
        for (a in list) add(achRow(a), 8)
        if (list.isEmpty()) add(Ui.text(this, "Nothing here yet.", 13f, Ui.DIM), 12)

        section("Start over")
        add(Ui.text(this, "Clears this game's achievements so they unlock, and pop up, again. Your save isn't touched.", 13f, Ui.DIM), 6)
        add(Ui.row(this).apply { addView(Ui.pill(context, "Reset achievements…", color = Ui.BAD) { confirmReset(s) }) }, 10)
    }

    private fun hero(s: GameState): LinearLayout {
        val colors = Ui.gameColors(s.folder.titleId)
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.gradient(intArrayOf(colors[0], colors[1], Color.rgb(16, 16, 24)), dp(26).toFloat())
            setPadding(dp(20), dp(20), dp(20), dp(18))
        }
        val top = Ui.row(this)
        top.addView(ProgressRing(this, 104, 10f).apply {
            progress = s.progress
            this.colors = intArrayOf(Color.WHITE, Ui.ACCENT)
            centerText = "${(s.progress * 100).toInt()}%"
            subText = "complete"
        })
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), 0, 0, 0) }
        col.addView(Ui.text(this, "${s.unlocked} / ${s.total}", 30f, Ui.TEXT, bold = true))
        col.addView(Ui.label(this, "achievements", Color.argb(210, 255, 255, 255)))
        col.addView(Ui.text(this, "${s.points} of ${s.maxPoints} points", 14f, Color.argb(220, 255, 255, 255)).apply { setPadding(0, dp(10), 0, 0) })
        top.addView(Ui.weight(col))
        card.addView(top)
        val medals = Ui.row(this).apply { setPadding(0, dp(16), 0, 0) }
        for (t in Ui.TIERS) {
            val all = s.achs.count { it.tier == t }
            if (all == 0) continue
            val got = s.achs.count { it.tier == t && it.unlocked }
            val cell = Ui.row(this)
            cell.addView(Ui.medal(this, t, 24, locked = got == 0))
            cell.addView(Ui.text(this, "$got/$all", 14f, Ui.TEXT, bold = true).apply { setPadding(dp(6), 0, 0, 0) })
            medals.addView(Ui.weight(cell))
        }
        card.addView(medals)
        return card
    }

    private fun achRow(a: Ach) = Ui.card(this, if (a.unlocked) Ui.SURFACE else Color.rgb(16, 17, 24)).apply {
        val row = Ui.row(context)
        row.addView(Ui.medal(context, a.tier, 46, locked = !a.unlocked))
        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), 0, dp(10), 0) }
        col.addView(Ui.text(context, a.name, 15f, if (a.unlocked) Ui.TEXT else Ui.DIM, bold = true, lines = 2))
        col.addView(Ui.text(context, a.desc.ifEmpty { "Hidden achievement: keep playing" }, 12.5f, if (a.unlocked) Ui.DIM else Ui.FAINT, lines = 3))
        if (a.unlocked && a.time > 0)
            col.addView(Ui.text(context, "Unlocked " + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(a.time * 1000)),
                11f, Ui.tierColor(a.tier)).apply { setPadding(0, dp(4), 0, 0) })
        row.addView(Ui.weight(col))
        row.addView(Ui.text(context, "${a.points}", 13f, if (a.unlocked) Color.rgb(20, 16, 6) else Ui.FAINT, bold = true).apply {
            gravity = Gravity.CENTER
            minWidth = dp(40)
            setPadding(dp(8), dp(4), dp(8), dp(4))
            background = Ui.rounded(if (a.unlocked) Ui.tierColor(a.tier) else Ui.SURFACE_HI, dp(100).toFloat())
        })
        addView(row)
    }

    private fun confirmReset(s: GameState) {
        val whenNext = if (LaunchDetector.hasAccess() && Prefs.launchRescan) "the next time you start the game" else "the next time the game saves"
        dialog("Reset ${s.name}?", "Its ${s.unlocked} unlocked achievements are cleared. Anything your save has already earned unlocks again " +
            "and pops up: $whenNext, or right now.")
            .setPositiveButton("Pop up next time") { _, _ -> doReset(s, now = false) }
            .setNeutralButton("Pop up now") { _, _ -> doReset(s, now = true) }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun doReset(s: GameState, now: Boolean) {
        Sounds.reset()
        SaveWatcher.reset(s.folder.titleId, now) { n -> toast("$n achievements reset"); render() }
    }
}
