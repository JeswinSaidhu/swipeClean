package com.local.swipeclean

import android.app.Application
import com.local.swipeclean.di.AppContainer

class SwipeCleanApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(applicationContext)
        // Purge any leftover temp files streamed from Shizuku in prior runs
        container.tempFileOpener.purgeTempFiles(maxAgeMs = 0L)
    }
}
