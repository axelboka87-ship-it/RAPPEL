package com.example.analytics

import android.content.Context
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.analytics.analytics
import com.google.firebase.analytics.logEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Collecte anonyme et asynchrone via Firebase Analytics :
 * aucune opération d'initialisation ou d'envoi ne bloque le thread UI.
 */
object RappelAnalytics {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var analyticsInstance: FirebaseAnalytics? = null

    @Volatile
    private var initRequested = false

    private val pendingEvents = ArrayDeque<() -> Unit>()

    fun initAsync(context: Context) {
        if (analyticsInstance != null || initRequested) return
        val appContext = context.applicationContext ?: return
        initRequested = true
        scope.launch {
            runCatching {
                val apps = FirebaseApp.getApps(appContext).ifEmpty {
                    listOfNotNull(FirebaseApp.initializeApp(appContext))
                }
                if (apps.isNotEmpty()) {
                    val instance = Firebase.analytics.apply {
                        setAnalyticsCollectionEnabled(true)
                    }
                    analyticsInstance = instance
                    flushPendingEvents()
                }
            }
        }
    }

    fun logScreenView(screenName: String) {
        enqueueOrRun {
            analyticsInstance?.logEvent(FirebaseAnalytics.Event.SCREEN_VIEW) {
                param(FirebaseAnalytics.Param.SCREEN_NAME, screenName)
            }
        }
    }

    fun logTaskCreated(isRecurring: Boolean, slotCount: Int) {
        enqueueOrRun {
            analyticsInstance?.logEvent("task_created") {
                param("task_type", if (isRecurring) "recurring" else "one_time")
                param("slot_count", slotCount.toLong())
            }
        }
    }

    fun logTaskCompleted() {
        enqueueOrRun {
            analyticsInstance?.logEvent("task_completed") {}
        }
    }

    private fun enqueueOrRun(block: () -> Unit) {
        if (analyticsInstance != null) {
            scope.launch { runCatching(block) }
            return
        }
        synchronized(pendingEvents) {
            if (pendingEvents.size < 12) {
                pendingEvents.addLast(block)
            }
        }
    }

    private fun flushPendingEvents() {
        val snapshot = synchronized(pendingEvents) {
            if (pendingEvents.isEmpty()) emptyList() else pendingEvents.toList().also { pendingEvents.clear() }
        }
        snapshot.forEach { action ->
            runCatching(action)
        }
    }
}
