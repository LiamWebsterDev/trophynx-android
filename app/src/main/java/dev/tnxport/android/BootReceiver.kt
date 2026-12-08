package dev.tnxport.android

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Environment

/** Starts watching again after a reboot or an app update, if it was on. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (Prefs.watching && Environment.isExternalStorageManager()) WatcherService.start(c)
    }
}
