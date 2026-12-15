package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.TaskRepository
import com.example.data.local.RappelDatabase
import com.example.data.local.RappelPreferences
import com.example.update.AppUpdateScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED &&
            action != Intent.ACTION_TIME_CHANGED &&
            action != Intent.ACTION_TIMEZONE_CHANGED
        ) {
            return
        }

        val pendingResult = goAsync()
        val appContext = context.applicationContext

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = RappelDatabase.getInstance(appContext)
                val prefs = RappelPreferences(appContext)
                val scheduler = ReminderScheduler(appContext)
                val repo = TaskRepository(db.taskDao(), scheduler, prefs, appContext)
                repo.rescheduleAllActiveTasks()
                if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
                    AppUpdateScheduler.ensureScheduled(appContext)
                }
                if (action == Intent.ACTION_MY_PACKAGE_REPLACED) {
                    NotificationHelper.dismissAppUpdateNotification(appContext)
                    runCatching {
                        java.io.File(appContext.cacheDir, "shared_apk/Rappel-update.apk").delete()
                        java.io.File(appContext.cacheDir, "shared_apk/Rappel-update.apk.part").delete()
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
