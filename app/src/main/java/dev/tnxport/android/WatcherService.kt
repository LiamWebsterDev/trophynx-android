package dev.tnxport.android

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder

/** Keeps the process alive while the player games, so the watcher can see saves change. */
class WatcherService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            Prefs.watching = false
            SaveWatcher.stop()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, Intent(this, WatcherService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, App.CH_SERVICE)
            .setSmallIcon(R.drawable.ic_trophy)
            .setContentTitle("Watching your saves for achievements")
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, "Stop", stop).build())
            .setOngoing(true)
            .build()
        // The "specialUse" type exists from Android 14; older versions take the plain call.
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(1, n)
        SaveWatcher.start()
        return START_STICKY
    }

    override fun onDestroy() {
        SaveWatcher.stop()
        super.onDestroy()
    }

    companion object {
        private const val ACTION_STOP = "stop"
        fun start(c: Context) { Prefs.watching = true; c.startForegroundService(Intent(c, WatcherService::class.java)) }
        fun stop(c: Context) { c.startService(Intent(c, WatcherService::class.java).setAction(ACTION_STOP)) }
    }
}
