package com.wasimaster.wmkeyboard.core.settings.sync

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.os.PersistableBundle
import com.wasimaster.wmkeyboard.core.settings.AutoBackupSettings
import com.wasimaster.wmkeyboard.core.settings.BackupDestination
import com.wasimaster.wmkeyboard.core.settings.sync.SyncScheduler.waitForBattery
import com.wasimaster.wmkeyboard.core.settings.sync.SyncScheduler.waitsForBattery
import com.wasimaster.wmkeyboard.core.settings.targets

/**
 * The background look for devices synced over KDE Connect (#308): with
 * "Look for them in the background" on, a job every [INTERVAL_MS] on Wi-Fi
 * brings the link up for a short window, so a phone whose keyboard is closed
 * can still meet the other one and swap what each holds for it. What the
 * window does is in the keyboard (it owns the link); this only keeps the job
 * in line with the settings.
 *
 * Both devices have to be listening at the same moment for anything to cross:
 * there is no third party to hold a file in between. The window makes those
 * moments more frequent; the queue ([com.wasimaster.wmkeyboard.core.settings.sink.NearbySyncQueue])
 * makes sure nothing is lost before one comes.
 *
 * The same job service as the other sync jobs, told apart by [EXTRA_WINDOW].
 */
object NearbySyncScheduler {

    /** Arbitrary and permanent, beside the sync jobs' own. */
    private const val JOB_ID = 20260926

    /** In the job's extras: run the look for nearby devices, not a sync pass. */
    const val EXTRA_WINDOW = "nearby_window"

    /** The shortest period JobScheduler allows. */
    const val INTERVAL_MS = 15L * 60L * 1000L

    /** Whether the job should exist: switched on, sync on, and a Nearby device location ticked under Sync through. */
    fun wanted(auto: AutoBackupSettings, background: Boolean): Boolean =
        background && auto.sync.enabled && auto.sync.targets(auto.locations).any { it.type == BackupDestination.NEARBY }

    /** Brings the job in line with [on]. Leaves a correct job alone, so a process start does not restart its period. */
    fun sync(context: Context, on: Boolean) {
        val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
        if (!on) {
            runCatching { scheduler.cancel(JOB_ID) }
            return
        }
        val pending = runCatching { scheduler.getPendingJob(JOB_ID) }.getOrNull()
        if (pending != null && pending.intervalMillis == INTERVAL_MS && pending.waitsForBattery()) return
        val extras = PersistableBundle().apply { putBoolean(EXTRA_WINDOW, true) }
        val job = JobInfo.Builder(JOB_ID, ComponentName(context.packageName, SyncScheduler.SERVICE_CLASS))
            .setPeriodic(INTERVAL_MS)
            // The link is the local network: on mobile data there is no one
            // to meet, and the window would only cost battery.
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
            .setExtras(extras)
            .waitForBattery()
            .build()
        runCatching { scheduler.schedule(job) }
    }
}
