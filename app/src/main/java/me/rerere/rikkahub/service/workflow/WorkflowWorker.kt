package me.rerere.rikkahub.service.workflow

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import me.rerere.rikkahub.R

// Rokka (downstream feature): Workflows

private const val TAG = "WorkflowWorker"
const val WORKFLOW_NOTIFICATION_CHANNEL_ID = "workflows"
private const val NOTIFICATION_ID = 2003

/**
 * Runs one workflow that its alarm handed over. Created by WorkManager, so it is constructed through the Koin worker
 * factory.
 *
 * It stays in the foreground while the reply is generated, which keeps the process alive and lifts the background
 * restriction on starting a foreground service. When that isn't allowed the run goes ahead without it.
 */
class WorkflowWorker(
    context: Context,
    params: WorkerParameters,
    private val workflowManager: WorkflowManager,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val target = WorkflowScheduler.readTarget(inputData) ?: return Result.failure()
        try {
            runCatching { setForeground(foregroundInfo()) }
                .onFailure { Log.w(TAG, "Running without foreground", it) }
            workflowManager.runFromWorker(target.assistantId, target.workflowId, target.scheduledAt)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // A retry would spend tokens on a prompt that may simply be failing; the next trigger is the retry
            Log.e(TAG, "Workflow run failed", e)
        }
        return Result.success()
    }

    /** Expedited work shows a notification on its own below Android 12, where it runs as a foreground service. */
    override suspend fun getForegroundInfo(): ForegroundInfo = foregroundInfo()

    private fun foregroundInfo(): ForegroundInfo {
        val channelId = WORKFLOW_NOTIFICATION_CHANNEL_ID
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                channelId,
                applicationContext.getString(R.string.notification_channel_workflows),
                NotificationManager.IMPORTANCE_LOW
            )
        )
        val notification = NotificationCompat.Builder(applicationContext, channelId)
            .setSmallIcon(R.drawable.ic_stat_rikkahub)
            .setContentTitle(applicationContext.getString(R.string.workflow_notification_running))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }
}
