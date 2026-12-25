package com.kuberbassi.savewave.updater

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.util.Log

class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_INSTALL_STATUS) return
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmIntent: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                confirmIntent?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (confirmIntent != null) {
                    runCatching { context.startActivity(confirmIntent) }
                        .onFailure { Log.w(TAG, "Failed to launch installer confirmation", it) }
                }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                Log.i(TAG, "Savewave update installed successfully")
                AppUpdater.cleanupUpdatesDir(context)
            }
            else -> {
                Log.w(TAG, "Savewave update install status=$status msg=$message")
            }
        }
    }

    companion object {
        const val ACTION_INSTALL_STATUS = "com.kuberbassi.savewave.action.INSTALL_STATUS"
        private const val TAG = "SavewaveUpdater"
    }
}
