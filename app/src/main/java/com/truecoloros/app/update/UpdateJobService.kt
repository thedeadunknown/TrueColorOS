package com.truecoloros.app.update

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import com.truecoloros.app.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

/** Daily background check that posts a notification when a newer release exists. */
class UpdateJobService : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartJob(params: JobParameters?): Boolean {
        scope.launch {
            UpdateChecker.fetchLatest().getOrNull()?.let { release ->
                if (UpdateChecker.isNewer(release, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)) {
                    UpdateNotifier.notifyIfNew(this@UpdateJobService, release)
                }
            }
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        scope.coroutineContext.cancelChildren()
        return true
    }
}

/** Queues the periodic update check; safe to call on every app start. */
object UpdateScheduler {
    private const val JOB_ID = 0x0ADC
    private const val INTERVAL_HOURS = 12L

    fun schedule(context: Context) {
        val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
        if (scheduler.getPendingJob(JOB_ID) != null) return

        val job = JobInfo.Builder(
            JOB_ID,
            ComponentName(context, UpdateJobService::class.java),
        )
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPeriodic(TimeUnit.HOURS.toMillis(INTERVAL_HOURS))
            .setPersisted(true)
            .build()

        runCatching { scheduler.schedule(job) }
    }
}
