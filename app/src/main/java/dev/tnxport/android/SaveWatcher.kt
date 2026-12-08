package dev.tnxport.android

import android.os.Handler
import android.os.Looper
import android.util.Log
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/** One save folder of one game. user: "" for the first user, else Peanuts' user id (<id>_user_<uid>). */
data class SaveFolder(val titleId: String, val dir: File) {
    val user: String get() = dir.name.substringAfter("_user_", "")
}

/** One achievement of a game, as the engine reports it. */
data class Ach(val id: String, val name: String, val desc: String, val tier: String, val points: Int,
               val unlocked: Boolean, val time: Long)

/** The latest state of a save folder, for the app's screens. */
data class GameState(
    val folder: SaveFolder,
    val name: String,
    val status: String,
    val unlocked: Int,
    val total: Int,
    val points: Int,
    val maxPoints: Int,
    val achs: List<Ach>,
) {
    val progress get() = if (total == 0) 0f else unlocked.toFloat() / total
}

data class Unlock(val titleId: String, val game: String, val id: String, val name: String,
                  val desc: String, val tier: String, val points: Int, val done: Int, val total: Int)

/**
 * Finds the <TITLE ID> save folders under the configured roots, notices when a save changes (size or time of
 * any of its files), waits until the game has finished writing, then asks the engine what unlocked. Also re-reads
 * everything a few seconds after a Peanuts game starts (LaunchDetector), so reset achievements pop over the game.
 * All work happens on one background thread.
 */
object SaveWatcher {
    private const val TAG = "tnx"
    /** A save must stay unchanged this long before it's read: Peanuts writes a journal, then the files. */
    private const val SETTLE_MS = 1500L
    /** After a game starts: re-read then (its intro is over and the pop-ups land on the game), and once more. */
    private val LAUNCH_RESCANS_MS = longArrayOf(6000, 25000)

    private val exec = Executors.newSingleThreadScheduledExecutor { Thread(it, "tnx-watch").apply { isDaemon = true } }
    private val main = Handler(Looper.getMainLooper())
    private var task: ScheduledFuture<*>? = null

    private val signatures = HashMap<String, String>()            // folder path -> signature last read
    private val pending = HashMap<String, Pair<String, Long>>()   // folder path -> (new signature, first seen)
    private val states = LinkedHashMap<String, GameState>()

    private val listeners = mutableSetOf<() -> Unit>()
    fun addListener(l: () -> Unit) { listeners += l }
    fun removeListener(l: () -> Unit) { listeners -= l }
    private fun changed() = main.post { listeners.toList().forEach { it() } }

    fun states(): List<GameState> = synchronized(states) { states.values.sortedWith(compareBy({ it.name.lowercase() }, { it.folder.user })) }
    fun state(path: String): GameState? = synchronized(states) { states[path] }

    val running get() = task != null

    @Synchronized
    fun start() {
        if (task != null) return
        task = exec.scheduleWithFixedDelay({ safely { tick() } }, 0, Prefs.pollSeconds.toLong(), TimeUnit.SECONDS)
    }

    @Synchronized
    fun stop() { task?.cancel(false); task = null }

    /** Reads every save now, even unchanged ones. */
    fun scanAll(done: (() -> Unit)? = null) = exec.execute {
        safely {
            App.ensureEngine()
            for (f in findFolders()) read(f, signature(f.dir))
        }
        changed()
        if (done != null) main.post(done)
    }

    /**
     * Forgets the unlocks of a game (titleId "" = every game). now: read the saves at once, so they pop up now;
     * otherwise they pop the next time the game starts (with usage access) or saves.
     */
    fun reset(titleId: String, now: Boolean, done: (Int) -> Unit) = exec.execute {
        var n = 0
        safely {
            App.ensureEngine()
            n = NativeEngine.resetUnlocks(titleId)
            Log.i(TAG, "reset ${titleId.ifEmpty { "all" }}: $n unlocks forgotten")
            for (f in findFolders()) {
                if (titleId.isNotEmpty() && f.titleId != titleId) continue
                Prefs.markSynced(f.dir.absolutePath)   // what comes back pops up, one by one, instead of a summary
                if (now) read(f, signature(f.dir)) else refreshState(f)
            }
        }
        changed()
        main.post { done(n) }
    }

    private fun safely(block: () -> Unit) {
        try { block() } catch (t: Throwable) { Log.e(TAG, "watcher", t) }
    }

    private fun tick() {
        App.ensureEngine()
        if (LaunchDetector.gameStarted()) {
            Log.i(TAG, "a Peanuts game started: re-reading saves")
            for (delay in LAUNCH_RESCANS_MS)
                exec.schedule({ safely { for (f in findFolders()) read(f, signature(f.dir)) } }, delay, TimeUnit.MILLISECONDS)
        }
        val now = System.currentTimeMillis()
        val folders = findFolders()
        for (f in folders) {
            val key = f.dir.absolutePath
            val sig = signature(f.dir)
            if (signatures[key] == sig) { pending.remove(key); continue }
            val p = pending[key]
            when {
                !Prefs.isSynced(key) -> read(f, sig)                          // never read before: sync it now
                p == null || p.first != sig -> pending[key] = sig to now     // still being written: wait
                now - p.second >= SETTLE_MS -> { pending.remove(key); read(f, sig) }
            }
        }
        // A folder that disappeared (game removed, folder moved) drops out of the list.
        val live = folders.map { it.dir.absolutePath }.toSet()
        val gone = synchronized(states) { states.keys.filter { it !in live } }
        if (gone.isNotEmpty()) {
            synchronized(states) { gone.forEach { states.remove(it) } }
            gone.forEach { signatures.remove(it) }
            changed()
        }
    }

    private fun read(f: SaveFolder, sig: String) {
        val key = f.dir.absolutePath
        signatures[key] = sig
        val firstScan = !Prefs.isSynced(key)
        val r = JSONObject(NativeEngine.scan(f.titleId, key))
        val st = refreshState(f, r.optString("status"))
        val news = r.optJSONArray("new")
        val count = news?.length() ?: 0
        val base = r.optInt("unlocked") - count
        val unlocks = (0 until count).map { i ->
            val o = news!!.getJSONObject(i)
            Unlock(o.getString("title_id"), o.getString("game"), o.getString("id"), o.getString("name"),
                o.optString("desc"), o.optString("tier"), o.optInt("points"), base + i + 1, r.optInt("total"))
        }
        Log.i(TAG, "scan ${f.titleId} ${r.optString("status")} ${r.optInt("unlocked")}/${r.optInt("total")} +${unlocks.size}")
        if (r.optString("status") != "ok") {   // why a save wasn't read: the engine's own explanation
            val dbg = r.optJSONArray("debug")
            for (i in 0 until (dbg?.length() ?: 0)) Log.w(TAG, "  ${f.titleId}: ${dbg!!.getString(i)}")
        }
        if (r.optBoolean("known")) Prefs.markSynced(key)
        if (unlocks.isNotEmpty()) {
            if (firstScan) Popups.summary(st.name, unlocks)   // an old save: one notification, not 20 pop-ups
            else main.post { Popups.show(unlocks) }
        }
        changed()
    }

    /** Rebuilds a folder's state from the engine's list (status: the last scan's, kept when null). */
    private fun refreshState(f: SaveFolder, status: String? = null): GameState {
        val key = f.dir.absolutePath
        val g = JSONObject(NativeEngine.gameJson(f.titleId))
        val arr = g.optJSONArray("achievements")
        val achs = (0 until (arr?.length() ?: 0)).map { i ->
            val o = arr!!.getJSONObject(i)
            Ach(o.optString("id"), o.optString("name"), o.optString("desc"), o.optString("tier"), o.optInt("points"),
                o.optBoolean("unlocked"), o.optLong("time"))
        }
        val name = g.optString("name").ifEmpty { f.titleId }
        val st = GameState(f, name, status ?: state(key)?.status ?: "ok", achs.count { it.unlocked }, achs.size,
            achs.filter { it.unlocked }.sumOf { it.points }, achs.sumOf { it.points }, achs)
        synchronized(states) { states[key] = st }
        return st
    }

    /** Save folders: every child of a root named <TITLE ID> or <TITLE ID>_user_<uid>, or a root named so itself. */
    fun findFolders(): List<SaveFolder> {
        val out = ArrayList<SaveFolder>()
        for (path in Prefs.roots) {
            val root = File(path)
            val own = NativeEngine.titleIdFromFolder(root.name)
            if (own.isNotEmpty()) {
                if (root.isDirectory && NativeEngine.hasList(own)) out += SaveFolder(own, root)
                continue
            }
            root.listFiles()?.forEach { child ->
                if (!child.isDirectory) return@forEach
                val id = NativeEngine.titleIdFromFolder(child.name)
                if (id.isNotEmpty() && NativeEngine.hasList(id)) out += SaveFolder(id, child)
            }
        }
        return out
    }

    /** Cheap fingerprint of a folder: name, size and time of each file (8 levels deep, 2000 files at most). */
    private fun signature(dir: File): String {
        val sb = StringBuilder()
        var count = 0
        fun walk(d: File, depth: Int) {
            val files = d.listFiles() ?: return
            files.sortBy { it.name }
            for (f in files) {
                if (count >= 2000) return
                if (f.isDirectory) { if (depth < 8) walk(f, depth + 1) }
                else { count++; sb.append(f.path).append(':').append(f.length()).append(':').append(f.lastModified()).append('\n') }
            }
        }
        walk(dir, 0)
        return sb.toString()
    }
}
