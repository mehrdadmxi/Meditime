package com.example.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.local.MediTimeDatabase
import com.example.data.local.SettingsRepository
import com.example.data.repository.MediTimeRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val appCtx = context.applicationContext
                    val dao = MediTimeDatabase.getInstance(appCtx).mediTimeDao()
                    val settingsRepo = SettingsRepository(appCtx)
                    MediTimeRepository(appCtx, dao, settingsRepo).refreshUpcomingDosesAndSweepMissed()
                    val settings = settingsRepo.currentSettings()
                    if (settings.notificationsEnabled) {
                        dao.getPendingDosesOnce().forEach { dose ->
                            DoseScheduler.scheduleDoseAlarm(appCtx, dose)
                        }
                    }
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}
