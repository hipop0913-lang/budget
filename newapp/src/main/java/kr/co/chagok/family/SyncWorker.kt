package kr.co.chagok.family

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kr.co.chagok.ChagokApp
import java.util.concurrent.TimeUnit

/** 뒤에서 맞추기: 하루 한 번(앱을 안 열어도 cal. 이 보는 nextDate 를 오늘 기준으로) + 인터넷 연결되면 다시 */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as ChagokApp
        if (!app.family.ui.value.inFamily) return Result.success()
        return if (app.family.syncNow()) Result.success() else Result.retry()
    }
}

class WorkSyncScheduler(private val context: Context) : SyncScheduler {
    private val net = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    override fun daily(on: Boolean) {
        val wm = WorkManager.getInstance(context)
        if (on) wm.enqueueUniquePeriodicWork(DAILY, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<SyncWorker>(1, TimeUnit.DAYS).setConstraints(net).build())
        else { wm.cancelUniqueWork(DAILY); wm.cancelUniqueWork(RETRY) }
    }

    override fun retry() {
        WorkManager.getInstance(context).enqueueUniqueWork(RETRY, ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<SyncWorker>().setConstraints(net).setInitialDelay(30, TimeUnit.SECONDS).build())
    }

    companion object { const val DAILY = "family-daily"; const val RETRY = "family-retry" }
}
