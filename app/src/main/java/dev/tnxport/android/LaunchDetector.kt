package dev.tnxport.android

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Intent
import android.net.Uri
import android.os.Process
import android.provider.Settings

/**
 * Notices when a Peanuts game comes to the screen. Peanuts runs every game in its own GameActivity, so the usage
 * events Android keeps (with "Usage access") say when one started. A save folder alone can't tell that.
 */
object LaunchDetector {
    /** Peanuts' packages: the release, test builds (dev.nxnative.android.<id>) and the live build. */
    private fun isPeanutsGame(pkg: String?, cls: String?) =
        pkg != null && cls != null && (pkg.startsWith("dev.nxnative.android") || pkg.startsWith("dev.bananative")) &&
            cls.endsWith(".GameActivity")

    private var since = System.currentTimeMillis()

    fun hasAccess(): Boolean {
        val ops = App.instance.getSystemService(AppOpsManager::class.java)
        val mode = ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), App.instance.packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun settingsIntent() = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
        data = Uri.parse("package:${App.instance.packageName}")
    }

    /** True when a Peanuts game came to the foreground since the last call. */
    fun gameStarted(): Boolean {
        if (!Prefs.launchRescan || !hasAccess()) return false
        val now = System.currentTimeMillis()
        val usm = App.instance.getSystemService(UsageStatsManager::class.java)
        val events = usm.queryEvents(since, now)
        since = now
        val e = UsageEvents.Event()
        var started = false
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            if (e.eventType == UsageEvents.Event.ACTIVITY_RESUMED && isPeanutsGame(e.packageName, e.className)) started = true
        }
        return started
    }
}
