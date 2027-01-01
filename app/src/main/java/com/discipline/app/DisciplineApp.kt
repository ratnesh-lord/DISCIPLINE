package com.discipline.app

import android.app.Application
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.discipline.app.data.Repo
import com.discipline.app.timer.Notify
import com.discipline.app.timer.RefreshWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

class DisciplineApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Notify.channels(this)
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch { Repo.get(this@DisciplineApp).seed() }
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "refresh", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<RefreshWorker>(1, TimeUnit.HOURS).build()
        )
    }
}
