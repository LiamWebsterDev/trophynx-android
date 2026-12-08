package dev.tnxport.android

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.Settings
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject
import java.io.File

class MainActivity : Activity() {
    private lateinit var content: LinearLayout
    private val refresh: () -> Unit = { render() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = BG
        window.navigationBarColor = BG
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(24), dp(18), dp(32)) }
        setContentView(ScrollView(this).apply { setBackgroundColor(BG); addView(content) })
    }

    override fun onResume() {
        super.onResume()
        SaveWatcher.addListener(refresh)
        if (Environment.isExternalStorageManager()) {
            SaveWatcher.scanAll()      // fills the list (and starts the engine) in the background
            if (Prefs.watching && !SaveWatcher.running) WatcherService.start(this)
        }
        render()
    }

    override fun onPause() {
        SaveWatcher.removeListener(refresh)
        super.onPause()
    }

    private fun render() {
        content.removeAllViews()
        content.addView(text(getString(R.string.app_name), 26f, Color.WHITE, bold = true))
        content.addView(text("Achievements for Peanuts Native games, from your saves. Unofficial Android port of TrophyNX.",
            13f, DIM).apply { setPadding(0, dp(4), 0, dp(12)) })

        // 1. Permissions
        val files = Environment.isExternalStorageManager()
        val overlay = Settings.canDrawOverlays(this)
        // Notifications need asking from Android 13; before that they are allowed by default.
        val notif = Build.VERSION.SDK_INT < 33 ||
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        section("Permissions")
        permRow("Read save folders", "All files access", files) {
            startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName")))
        }
        permRow("Pop-ups over the game", "Display over other apps", overlay) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        permRow("Notifications", "Watcher status, and unlocks when pop-ups are off", notif) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }

        // 2. Save folders
        section("Save folders")
        content.addView(text("In Peanuts, open the game's page › Folders (\"Game, pack and save folders\") › Save folder › Pick…, and choose a folder named after the " +
            "game's title ID inside one of these folders (for example PeanutsSaves/0100F2C0115B6000). " +
            "Peanuts asks before copying your current save there.", 12f, DIM).apply { setPadding(0, 0, 0, dp(8)) })
        for (root in Prefs.roots) {
            val exists = File(root).isDirectory
            content.addView(row(
                text(root + if (files && !exists) "  (not found)" else "", 13f, if (exists || !files) Color.WHITE else WARN),
                button("Remove") { Prefs.roots = Prefs.roots - root; render() },
            ))
        }
        content.addView(row(
            button("Pick folder…") { pickFolder() },
            button("Type a path…") { typePath() },
            if (files && Prefs.roots.none { File(it).isDirectory }) button("Create ${File(Prefs.defaultRoot).name}") {
                File(Prefs.defaultRoot).mkdirs(); Prefs.roots = Prefs.roots + Prefs.defaultRoot; render()
            } else null,
        ))

        // 3. Watching
        section("Watching")
        val running = SaveWatcher.running
        content.addView(text(when {
            !files -> "Allow “All files access” first."
            running -> "On: a pop-up appears a moment after a game saves. Checking every ${Prefs.pollSeconds} s."
            else -> "Off."
        }, 13f, if (running) OK else DIM))
        content.addView(row(
            if (running) button("Stop watching") { WatcherService.stop(this); content.postDelayed({ render() }, 300) }
            else button("Start watching", enabled = files) { WatcherService.start(this); content.postDelayed({ render() }, 300) },
            button("Scan now", enabled = files) { toast("Scanning…"); SaveWatcher.scanAll { toast("Scan done") } },
            button("Test pop-up") { Popups.test() },
        ))

        // 4. Games
        val states = SaveWatcher.states()
        section("Games (${states.size})")
        if (states.isEmpty()) content.addView(text(if (files)
            "No save folders found yet. ${App.listCount} games have achievement lists; their folders must be named after the title ID."
            else "—", 12f, DIM))
        for (s in states) content.addView(gameRow(s))

        content.addView(text("\nYour own lists (TrophyNX format) go in ${Prefs.customListsDir()}, passwords of encrypted saves " +
            "in ${Prefs.keysDir()}. Achievement lists and rules engine: TrophyNX by Imp3r1us (GPL-2.0).", 11f, DIM))
    }

    private fun gameRow(s: GameState): View {
        val status = when (s.status) {
            "ok" -> "${s.unlocked} / ${s.total}"
            "no_save" -> "no save yet"
            "needs_key" -> "encrypted: needs its key file"
            "unreadable" -> "save not readable"
            else -> s.status
        }
        val v = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = GradientDrawable().apply { cornerRadius = dp(12).toFloat(); setColor(CARD) }
            addView(text(s.name, 15f, Color.WHITE, bold = true))
            addView(text("$status  ·  ${s.folder.dir.name}", 12f, if (s.status == "ok") OK else WARN))
            setOnClickListener { showGame(s) }
        }
        return v.apply { layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) } }
    }

    private fun showGame(s: GameState) {
        val g = JSONObject(NativeEngine.gameJson(s.folder.titleId))
        val arr = g.optJSONArray("achievements") ?: return
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), dp(8)) }
        for (i in 0 until arr.length()) {
            val a = arr.getJSONObject(i)
            val unlocked = a.optBoolean("unlocked")
            list.addView(text((if (unlocked) "🏆 " else "🔒 ") + a.optString("name") + "  (${a.optInt("points")})", 14f,
                if (unlocked) Color.WHITE else DIM, bold = unlocked))
            val desc = a.optString("desc").ifEmpty { "Hidden achievement" }
            list.addView(text(desc, 12f, DIM).apply { setPadding(dp(24), 0, 0, dp(8)) })
        }
        AlertDialog.Builder(this).setTitle("${s.name} — ${s.unlocked}/${s.total}")
            .setView(ScrollView(this).apply { addView(list) })
            .setPositiveButton("Close", null).show()
    }

    // ---- save folder choosing ----

    private fun pickFolder() {
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), PICK)
    }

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

    /** content://…/tree/primary:PeanutsSaves -> /storage/emulated/0/PeanutsSaves (we read files directly). */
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
        AlertDialog.Builder(this).setTitle("Folder with save folders").setView(input)
            .setPositiveButton("Add") { _, _ ->
                val p = input.text.toString().trim().trimEnd('/')
                if (p.isNotEmpty()) { Prefs.roots = Prefs.roots + p; SaveWatcher.scanAll(); render() }
            }.setNegativeButton("Cancel", null).show()
    }

    // ---- small view helpers ----

    private fun section(title: String) = content.addView(text(title.uppercase(), 12f, ACCENT, bold = true).apply {
        setPadding(0, dp(20), 0, dp(6)); letterSpacing = 0.08f
    })

    private fun permRow(title: String, sub: String, granted: Boolean, grant: () -> Unit) {
        val left = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(text((if (granted) "✓ " else "✗ ") + title, 14f, if (granted) OK else WARN, bold = true))
            addView(text(sub, 12f, DIM))
        }
        content.addView(row(left, if (granted) null else button("Allow") { grant() }))
    }

    private fun row(vararg views: View?): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(4), 0, dp(4))
        views.filterNotNull().forEachIndexed { i, v ->
            val lp = if (i == 0 && v !is Button) LinearLayout.LayoutParams(0, -2, 1f)
                     else LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(8) }
            addView(v, lp)
        }
    }

    private fun button(label: String, enabled: Boolean = true, onClick: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        isEnabled = enabled
        setOnClickListener { onClick() }
    }

    private fun text(s: String, sp: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = s
        setTextColor(color)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        if (bold) typeface = Typeface.DEFAULT_BOLD
        layoutParams = ViewGroup.LayoutParams(-1, -2)
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    companion object {
        private const val PICK = 7
        private val BG = Color.rgb(14, 15, 19)
        private val CARD = Color.rgb(28, 30, 38)
        private val DIM = Color.rgb(150, 155, 165)
        private val OK = Color.rgb(110, 210, 140)
        private val WARN = Color.rgb(240, 170, 90)
        private val ACCENT = Color.rgb(255, 200, 46)
    }
}
