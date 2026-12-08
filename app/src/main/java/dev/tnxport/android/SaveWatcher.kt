package dev.tnxport.android

import android.os.Handler
import android.os.Looper
import android.util.Log
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/** One save folder of one game. */
data class SaveFolder(val titleId: String, val dir: File)

/** The latest state of a save folder, for the app's list. */
data class GameState(
    val folder: SaveFolder,
    val name: String,
    val status: String,
    val unlocked: Int,
    val total: Int,
)

data class Unlock(val titleId: String, val game: String, val id: String, val name: String,
                  val desc: String, val tier: String, val points: Int)

/**
 * Finds the <TITLE ID> save folders under the configured roots, notices when a save changes (size or time of
 * any of its files), waits until the game has finished writing, then asks the engine what unlocked.
 * All work happens on one background thread.
 */
object SaveWatcher {
    private const val TAG = "tnx"
    /** A save must stay unchanged this long before it's read: Peanuts writes a journal, then the files. */
    private const val SETTLE_MS = 1500L

    private val exec = Executors.newSingleThreadScheduledExecutor { Thread(it, "tnx-watch").apply { isDaemon = true } }
    private val main = Handler(Looper.getMainLooper())
    private var task: ScheduledFuture<*>? = null

    private val signatures = HashMap<String, String>()      // folder path -> signature last read
    private val pending = HashMap<String, Pair<String, Long>>()   // folder path -> (new signature, first seen)
    private val states = LinkedHashMap<String, GameState>()

    private val listeners = mutableSetOf<() -> Unit>()
    fun addListener(l: () -> Unit) { listeners += l }
    fun removeListener(l: () -> Unit) { listeners -= l }
    private fun changed() = main.post { listeners.toList().forEach { it() } }

    fun states(): List<GameState> = synchronized(states) { states.values.sortedBy { it.name.lowercase() } }

    val running get() = task != null

    @Synchronized
    fun start() {
        if (task != null) return
        task = exec.scheduleWithFixedDelay({ safely { tick() } }, 0, Prefs.pollSeconds.toLong(), TimeUnit.SECONDS)
    }

    @Synchronized
    fun stop() { task?.cancel(false); task = null }

    /** Reads every save now, even unchanged ones (the "Scan now" button). */
    fun scanAll(done: (() -> Unit)? = null) = exec.execute {
        safely {
            App.ensureEngine()
            for (f in findFolders()) read(f, signature(f.dir))
        }
        changed()
        if (done != null) main.post(done)
    }

    private fun safely(block: () -> Unit) {
        try { block() } catch (t: Throwable) { Log.e(TAG, "watcher", t) }
    }

    private fun tick() {
        App.ensureEngine()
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
        // A folder that disappeared (game uninstalled, folder moved) drops out of the list.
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
        val name = NativeEngine.gameName(f.titleId).ifEmpty { f.titleId }
        synchronized(states) {
            states[key] = GameState(f, name, r.optString("status"), r.optInt("unlocked"), r.optInt("total"))
        }
        val news = r.optJSONArray("new")
        val unlocks = (0 until (news?.length() ?: 0)).map { i ->
            val o = news!!.getJSONObject(i)
            Unlock(o.getString("title_id"), o.getString("game"), o.getString("id"), o.getString("name"),
                o.optString("desc"), o.optString("tier"), o.optInt("points"))
        }
        Log.i(TAG, "scan ${f.titleId} ${r.optString("status")} ${r.optInt("unlocked")}/${r.optInt("total")} +${unlocks.size}")
        if (r.optString("status") != "ok") {   // why a save wasn't read: the engine's own explanation
            val dbg = r.optJSONArray("debug")
            for (i in 0 until (dbg?.length() ?: 0)) Log.w(TAG, "  ${f.titleId}: ${dbg!!.getString(i)}")
        }
        if (r.optBoolean("known")) Prefs.markSynced(key)
        if (unlocks.isNotEmpty()) {
            if (firstScan) Popups.summary(name, unlocks)   // an old save: one notification, not 20 pop-ups
            else main.post { Popups.show(unlocks) }
        }
        changed()
    }

    /** Save folders: every child of a root named <TITLE ID>[_user_N], or a root that is named so itself. */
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
