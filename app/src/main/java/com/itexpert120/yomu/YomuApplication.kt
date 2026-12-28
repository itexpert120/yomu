package com.itexpert120.yomu

import android.app.Application
import com.itexpert120.yomu.app.shortcuts.ContinueReadingShortcut
import com.itexpert120.yomu.data.books.SeriesFill
import com.itexpert120.yomu.data.diagnostics.CrashLog
import com.itexpert120.yomu.data.sync.SyncRepository
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class YomuApplication : Application() {
    @Inject lateinit var sync: SyncRepository

    @Inject lateinit var crashLog: CrashLog

    @Inject lateinit var continueShortcut: ContinueReadingShortcut

    @Inject lateinit var seriesFill: SeriesFill

    override fun onCreate() {
        super.onCreate()
        crashLog.install(this)
        // Resumes sync if this device has a phrase; does nothing otherwise.
        sync.start()
        // The launcher's "Continue <book>" follows the book in progress.
        continueShortcut.start()
        // Books from before the app kept a series.
        seriesFill.start()
    }
}
