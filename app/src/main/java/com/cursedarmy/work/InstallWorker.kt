package com.cursedarmy.work

import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.WorkManager
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.ExistingWorkPolicy
import androidx.work.workDataOf
import com.cursedarmy.CursedArmyApp
import com.cursedarmy.R
import com.cursedarmy.data.VmProfile
import com.cursedarmy.install.RootfsInstaller
import java.io.IOException
import java.util.concurrent.TimeUnit

class InstallWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun getForegroundInfo(): ForegroundInfo {
        val channel = "cursedarmy_install"
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        if (android.os.Build.VERSION.SDK_INT >= 26 && manager.getNotificationChannel(channel) == null) {
            manager.createNotificationChannel(android.app.NotificationChannel(channel, "Linux installation", android.app.NotificationManager.IMPORTANCE_LOW))
        }
        val notification = NotificationCompat.Builder(applicationContext, channel)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("CursedArmy")
            .setContentText("Installing Linux environment")
            .setOngoing(true)
            .build()
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            ForegroundInfo(
                41,
                notification,
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(41, notification)
        }
    }

    override suspend fun doWork(): Result {
        val vmId = inputData.getString("vmId") ?: return Result.failure()
        val db = (applicationContext as CursedArmyApp).database
        val profile = db.vmDao().get(vmId) ?: return Result.failure()
        return try {
            setForeground(getForegroundInfo())
            db.vmDao().update(profile.copy(status = "DOWNLOADING"))
            RootfsInstaller(applicationContext).install(profile) { percent, stage ->
                setProgress(workDataOf("progress" to percent, "stage" to stage))
                val status = if (stage.startsWith("Downloading")) "DOWNLOADING" else "INSTALLING"
                db.vmDao().update(profile.copy(status = status))
            }
            db.vmDao().update(profile.copy(status = "READY"))
            Result.success()
        } catch (e: IOException) {
            if (runAttemptCount < 3) Result.retry()
            else {
                db.vmDao().update(profile.copy(status = "ERROR"))
                Result.failure(workDataOf("error" to (e.message ?: "I/O error")))
            }
        } catch (t: Throwable) {
            db.vmDao().update(profile.copy(status = "ERROR"))
            Result.failure(workDataOf("error" to (t.message ?: "Install failed")))
        }
    }

    companion object {
        fun enqueue(context: Context, vmId: String) {
            val request = OneTimeWorkRequestBuilder<InstallWorker>()
                .setInputData(workDataOf("vmId" to vmId))
                .setBackoffCriteria(androidx.work.BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .addTag("install-$vmId")
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork("install-$vmId", ExistingWorkPolicy.REPLACE, request)
        }
    }
}
