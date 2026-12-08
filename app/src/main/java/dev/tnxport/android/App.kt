package dev.tnxport.android

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.util.Log
import org.json.JSONObject
import java.io.File

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        instance = this
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_SERVICE, "Watching saves", NotificationManager.IMPORTANCE_MIN))
        nm.createNotificationChannel(NotificationChannel(CH_UNLOCK, "Achievements", NotificationManager.IMPORTANCE_HIGH))
    }

    companion object {
        const val CH_SERVICE = "watcher"
        const val CH_UNLOCK = "unlocks"
        lateinit var instance: App
            private set

        @Volatile private var engineReady = false
        var listCount = 0
            private set

        /** Copies the bundled lists out of the APK (the engine reads files) and starts the engine, once per process. */
        @Synchronized
        fun ensureEngine() {
            if (engineReady) return
            val app = instance
            val builtin = File(app.filesDir, "lists/builtin")
            val stamp = app.packageManager.getPackageInfo(app.packageName, 0).lastUpdateTime.toString()
            val stampFile = File(builtin, ".stamp")
            if (!stampFile.isFile || stampFile.readText() != stamp) {
                builtin.deleteRecursively()
                builtin.mkdirs()
                for (name in app.assets.list("games").orEmpty()) {
                    app.assets.open("games/$name").use { inp -> File(builtin, name).outputStream().use { inp.copyTo(it) } }
                }
                stampFile.writeText(stamp)
            }
            // Your own lists (TrophyNX format, docs/custom-achievements.md) override the built-in ones.
            val custom = Prefs.customListsDir().apply { mkdirs() }
            val res = JSONObject(NativeEngine.init(app.filesDir.absolutePath, Prefs.keysDir().absolutePath, arrayOf(builtin.absolutePath, custom.absolutePath)))
            listCount = res.optInt("lists")
            val errors = res.optString("errors")
            if (errors.isNotEmpty()) Log.w("tnx", "list errors:\n$errors")
            engineReady = true
        }

        /** Re-reads the lists (after the player adds custom ones). */
        @Synchronized
        fun reloadEngine() { engineReady = false; ensureEngine() }
    }
}
