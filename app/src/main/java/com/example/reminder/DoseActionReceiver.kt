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

class DoseActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val doseId = intent.getStringExtra(DoseScheduler.EXTRA_DOSE_ID) ?: return
        AlarmAlertService.stop(context)
        AlarmAudioController.getInstance(context).stopAlarm()
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = MediTimeRepository(
                    context = context.applicationContext,
                    dao = MediTimeDatabase.getInstance(context).mediTimeDao(),
                    settingsRepository = SettingsRepository(context),
                )
                when (intent.action) {
                    DoseScheduler.ACTION_TAKEN -> repo.confirmDoseTaken(doseId)
                    DoseScheduler.ACTION_SNOOZE_10 -> {
                        val mins = intent.getIntExtra(DoseScheduler.EXTRA_SNOOZE_MINUTES, 10).coerceIn(5, 60)
                        repo.snoozeDose(doseId, mins)
                    }
                    DoseScheduler.ACTION_SKIP -> repo.skipDose(doseId)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
