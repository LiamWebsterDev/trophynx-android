package dev.tnxport.android

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Switch
import android.content.res.ColorStateList
import java.io.File

/** Permissions, save folders, watching, sounds and resets. */
class SettingsActivity : Screen() {
    override fun render() {
        content.removeAllViews()
        header("Settings", back = true)

        // Permissions
        section("Permissions")
        val files = Environment.isExternalStorageManager()
        val notif = Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        val group = group()
        group.addView(perm("Read save folders", "All files access: reads Peanuts' save folders", files) {
            startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName")))
        })
        group.addView(perm("Pop-ups over the game", "Display over other apps", Settings.canDrawOverlays(this)) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        })
        group.addView(perm("Notice when a game starts", "Usage access: re-reads saves at launch, so reset achievements pop over the game", LaunchDetector.hasAccess()) {
            startActivity(LaunchDetector.settingsIntent())
        })
        group.addView(perm("Notifications", "Watcher status, and unlocks when pop-ups are off", notif, last = true) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        })
        add(group, 10)

        // Save folders
        section("Save folders")
        add(Ui.text(this, "In Peanuts: game page › Folders › Save folder › Pick…, then a folder named after the game's title ID inside " +
            "one of these (e.g. PeanutsSaves/0100000000010000).", 13f, Ui.DIM), 8)
        val folders = group()
        Prefs.roots.forEachIndexed { i, root ->
            val exists = File(root).isDirectory
            val r = Ui.row(this).apply { setPadding(dp(16), dp(12), dp(10), dp(12)) }
            val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            col.addView(Ui.text(this, root.removePrefix(Environment.getExternalStorageDirectory().path).ifEmpty { "/" }.let { "Internal storage$it" }, 14f, Ui.TEXT, lines = 2))
            col.addView(Ui.text(this, if (!files) "" else if (exists) "${SaveWatcher.states().count { it.folder.dir.parent == root || it.folder.dir.path == root }} games" else "Not found", 12f, if (exists || !files) Ui.DIM else Ui.WARN))
            r.addView(Ui.weight(col))
            r.addView(Ui.pill(this, "Remove") { Prefs.roots = Prefs.roots - root; render() })
            folders.addView(r)
            if (i < Prefs.roots.size - 1) folders.addView(divider())
        }
        if (Prefs.roots.isEmpty()) folders.addView(Ui.text(this, "No folders", 14f, Ui.DIM).apply { setPadding(dp(16), dp(14), dp(16), dp(14)) })
        add(folders, 10)
        val fRow = Ui.row(this)
        fRow.addView(Ui.pill(this, "Pick folder…") { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), PICK) }.apply { margin(this) })
        fRow.addView(Ui.pill(this, "Type a path…") { typePath() }.apply { margin(this) })
        if (files && Prefs.roots.none { File(it).isDirectory })
            fRow.addView(Ui.pill(this, "Create ${File(Prefs.defaultRoot).name}", primary = true) {
                File(Prefs.defaultRoot).mkdirs(); Prefs.roots = Prefs.roots + Prefs.defaultRoot; render()
            })
        add(fRow, 10)

        // Watching
        section("Watching")
        val watch = group()
        watch.addView(toggle("Watch saves", "Checks every ${Prefs.pollSeconds} s; a pop-up comes a moment after the game saves",
            SaveWatcher.running, enabled = files) { on ->
            if (on) WatcherService.start(this) else WatcherService.stop(this)
            content.postDelayed({ render() }, 300)
        })
        watch.addView(divider())
        watch.addView(toggle("Re-check when a game starts", "Needs usage access (above)", Prefs.launchRescan, last = true) { Prefs.launchRescan = it })
        add(watch, 10)

        // Sounds
        section("Sounds")
        val snd = group()
        snd.addView(toggle("Unlock sounds", "A chime for each medal tier", Prefs.unlockSounds) { Prefs.unlockSounds = it })
        snd.addView(divider())
        snd.addView(toggle("Interface sounds", "Taps and page changes", Prefs.uiSounds) { Prefs.uiSounds = it })
        snd.addView(divider())
        snd.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(14))
            addView(Ui.text(context, "Volume", 15f, Ui.TEXT, bold = true))
            addView(SeekBar(context).apply {
                max = 100
                progress = Prefs.soundVolume
                progressTintList = ColorStateList.valueOf(Ui.ACCENT)
                thumbTintList = ColorStateList.valueOf(Ui.ACCENT)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: SeekBar, v: Int, user: Boolean) { if (user) Prefs.soundVolume = v }
                    override fun onStartTrackingTouch(s: SeekBar) {}
                    override fun onStopTrackingTouch(s: SeekBar) { Sounds.unlock("silver") }
                })
            })
        })
        add(snd, 10)

        // Try it
        section("Try a pop-up")
        val tiers = Ui.row(this)
        for (t in listOf("bronze", "silver", "gold", "platinum")) {
            tiers.addView(Ui.pill(this, t.replaceFirstChar { it.uppercase() }, primary = true, color = Ui.tierColor(t)) {
                if (!Settings.canDrawOverlays(this)) toast("Allow “Display over other apps” first")
                Popups.test(t)
            }.apply { margin(this) })
        }
        add(tiers, 10)

        // Reset
        section("Start over")
        add(Ui.text(this, "Clears every game's achievements; what your saves have earned unlocks and pops up again. Saves aren't touched.", 13f, Ui.DIM), 6)
        add(Ui.row(this).apply {
            addView(Ui.pill(context, "Reset all achievements…", color = Ui.BAD) { confirmResetAll() })
        }, 10)

        // About
        section("About")
        add(Ui.text(this, "${App.listCount} achievement lists. Your own lists (TrophyNX format) go in ${Prefs.customListsDir()}, " +
            "passwords of encrypted saves in ${Prefs.keysDir()}.\n\nRules engine and achievement lists: TrophyNX by Imp3r1us (GPL-2.0). " +
            "This is an unofficial Android port.", 12f, Ui.FAINT), 8)
    }

    private fun group() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = Ui.rounded(Ui.SURFACE, dp(20).toFloat(), dp(1))
    }

    private fun divider() = View(this).apply {
        setBackgroundColor(Ui.LINE)
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1).apply { marginStart = dp(16) }
    }

    private fun margin(v: View) {
        v.layoutParams = LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(8) }
    }

    private fun perm(title: String, sub: String, granted: Boolean, last: Boolean = false, grant: () -> Unit): View {
        val r = Ui.row(this).apply { setPadding(dp(16), dp(12), dp(12), dp(12)) }
        r.addView(Ui.text(this, if (granted) "✓" else "!", 16f, if (granted) Ui.GOOD else Ui.WARN, bold = true).apply {
            gravity = android.view.Gravity.CENTER
            background = Ui.rounded(Color.argb(40, Color.red(if (granted) Ui.GOOD else Ui.WARN), Color.green(if (granted) Ui.GOOD else Ui.WARN),
                Color.blue(if (granted) Ui.GOOD else Ui.WARN)), dp(100).toFloat())
            layoutParams = LinearLayout.LayoutParams(dp(32), dp(32))
        })
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), 0, dp(10), 0) }
        col.addView(Ui.text(this, title, 15f, Ui.TEXT, bold = true))
        col.addView(Ui.text(this, sub, 12f, Ui.DIM))
        r.addView(Ui.weight(col))
        if (!granted) r.addView(Ui.pill(this, "Allow", primary = true) { grant() })
        if (last) return r
        return LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(r); addView(divider()) }
    }

    private fun toggle(title: String, sub: String, on: Boolean, enabled: Boolean = true, last: Boolean = false, set: (Boolean) -> Unit): View {
        val r = Ui.row(this).apply { setPadding(dp(16), dp(12), dp(12), dp(12)) }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, dp(10), 0) }
        col.addView(Ui.text(this, title, 15f, if (enabled) Ui.TEXT else Ui.FAINT, bold = true))
        col.addView(Ui.text(this, sub, 12f, Ui.DIM))
        r.addView(Ui.weight(col))
        r.addView(Switch(this).apply {
            isChecked = on
            isEnabled = enabled
            thumbTintList = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(Ui.ACCENT, Ui.DIM))
            trackTintList = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                intArrayOf(Color.argb(120, 255, 196, 64), Ui.SURFACE_HI))
            setOnCheckedChangeListener { _, v -> Sounds.tap(); set(v) }
        })
        return r
    }

    private fun confirmResetAll() {
        val n = SaveWatcher.states().sumOf { it.unlocked }
        dialog("Reset every game?", "All $n unlocked achievements are cleared. What your saves have already earned unlocks again and pops up: " +
            "the next time each game starts or saves, or right now.")
            .setPositiveButton("Pop up next time") { _, _ -> doResetAll(false) }
            .setNeutralButton("Pop up now") { _, _ -> doResetAll(true) }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun doResetAll(now: Boolean) {
        Sounds.reset()
        SaveWatcher.reset("", now) { n -> toast("$n achievements reset") }
    }

    // ---- save folder choosing ----

    @Deprecated("Activity API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != PICK || resultCode != RESULT_OK) return
        val path = data?.data?.let { treeToPath(it) }
        if (path == null) { toast("Pick a folder on the internal storage"); return }
        Prefs.roots = Prefs.roots + path
        SaveWatcher.scanAll()
        render()
    }

    /** content://…/tree/primary:PeanutsSaves -> /storage/emulated/0/PeanutsSaves (the app reads files directly). */
    private fun treeToPath(uri: Uri): String? {
        val id = DocumentsContract.getTreeDocumentId(uri)
        val (volume, rel) = id.split(':', limit = 2).let { it[0] to it.getOrElse(1) { "" } }
        val base = if (volume == "primary") Environment.getExternalStorageDirectory().path else "/storage/$volume"
        return File(base, rel).path.takeIf { File(it).isDirectory }
    }

    private fun typePath() {
        val input = EditText(this).apply {
            setText(Prefs.defaultRoot); inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        }
        dialog("Folder with save folders", "").setView(input)
            .setPositiveButton("Add") { _, _ ->
                val p = input.text.toString().trim().trimEnd('/')
                if (p.isNotEmpty()) { Prefs.roots = Prefs.roots + p; SaveWatcher.scanAll(); render() }
            }.setNegativeButton("Cancel", null).show()
    }

    companion object { private const val PICK = 7 }
}
