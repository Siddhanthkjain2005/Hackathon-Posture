package com.fitsense.rehabcoach

import android.app.Application
import com.fitsense.rehabcoach.data.db.FitSenseDatabase
import com.fitsense.rehabcoach.domain.repository.UserRepository
import com.fitsense.rehabcoach.inference.InferenceManager

/**
 * FitSense Rehab Coach Application class.
 * Provides singleton access to database and inference manager.
 */
class FitSenseApp : Application() {

    val database: FitSenseDatabase by lazy { FitSenseDatabase.getInstance(this) }
    val inferenceManager: InferenceManager by lazy { InferenceManager() }
    val userRepository: UserRepository by lazy { UserRepository(database.userDao()) }

    override fun onCreate() {
        super.onCreate()
        instance = this

        // Initialize inference manager models in a background thread if native lib is loaded
        if (inferenceManager.isNativeLoaded()) {
            Thread {
                try {
                    // Use a watchdog so this never hangs the app forever
                    val initThread = Thread {
                        try {
                            inferenceManager.initModels(this, "NPU")
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    }
                    initThread.start()
                    initThread.join(NPU_INIT_TIMEOUT_MS)
                    if (initThread.isAlive) {
                        initThread.interrupt()
                        android.util.Log.w("FitSenseApp", "NPU model init timed out after ${NPU_INIT_TIMEOUT_MS}ms")
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }.start()
        }
    }

    companion object {
        private const val NPU_INIT_TIMEOUT_MS = 60_000L

        lateinit var instance: FitSenseApp
            private set
    }
}
