package dev.tnxport.android

import android.content.Context
import android.os.Environment
import java.io.File

object Prefs {
    private val sp get() = App.instance.getSharedPreferences("prefs", Context.MODE_PRIVATE)

    /** The default place to keep Peanuts saves: one <TITLE ID> folder per game. */
    val defaultRoot: String get() = File(Environment.getExternalStorageDirectory(), "PeanutsSaves").absolutePath

    /** Folders that hold <TITLE ID> save folders, or are one themselves. */
    var roots: List<String>
        get() = sp.getString("roots", null)?.split('\n')?.filter { it.isNotBlank() } ?: listOf(defaultRoot)
        set(v) = sp.edit().putString("roots", v.distinct().joinToString("\n")).apply()

    /** The watcher should run (restarted at boot). */
    var watching: Boolean
        get() = sp.getBoolean("watching", false)
        set(v) = sp.edit().putBoolean("watching", v).apply()

    /** Save folders scanned at least once: their first scan syncs quietly instead of a pop-up per achievement. */
    fun isSynced(folder: String) = sp.getStringSet("synced", emptySet())!!.contains(folder)
    fun markSynced(folder: String) {
        val s = HashSet(sp.getStringSet("synced", emptySet())!!)
        if (s.add(folder)) sp.edit().putStringSet("synced", s).apply()
    }

    /** Seconds between checks of the save folders. */
    var pollSeconds: Int
        get() = sp.getInt("poll", 3)
        set(v) = sp.edit().putInt("poll", v.coerceIn(1, 60)).apply()

    var unlockSounds: Boolean
        get() = sp.getBoolean("unlock_sounds", true)
        set(v) = sp.edit().putBoolean("unlock_sounds", v).apply()

    var uiSounds: Boolean
        get() = sp.getBoolean("ui_sounds", true)
        set(v) = sp.edit().putBoolean("ui_sounds", v).apply()

    /** 0..100 */
    var soundVolume: Int
        get() = sp.getInt("sound_volume", 80)
        set(v) = sp.edit().putInt("sound_volume", v.coerceIn(0, 100)).apply()

    /** Re-read every save a few seconds after a Peanuts game starts (needs usage access). */
    var launchRescan: Boolean
        get() = sp.getBoolean("launch_rescan", true)
        set(v) = sp.edit().putBoolean("launch_rescan", v).apply()

    /** Player-facing folder: lists/ (custom achievement lists), keys/ (passwords of encrypted saves). */
    fun userDir(): File = File(Environment.getExternalStorageDirectory(), "TrophyNX-Android")
    fun customListsDir(): File = File(userDir(), "lists")
    fun keysDir(): File = File(userDir(), "keys")
}
