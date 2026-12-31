package com.example.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

class UpdateCleanupReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            val deleted = FajarAppUpdater.deleteAllUpdateFiles(context)
            Log.i("UpdateCleanupReceiver", "Package updated — auto-deleted $deleted downloaded APK file(s).")
        }
    }
}
