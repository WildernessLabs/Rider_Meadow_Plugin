package com.jetbrains.rider.plugins.meadow.progress

import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.progress.Task
import com.intellij.openapi.project.Project
import com.jetbrains.dap.impl.DapClientHandlersBuilder
import com.jetbrains.dap.protocol.ProgressEndEvent
import com.jetbrains.dap.protocol.ProgressStartEvent
import com.jetbrains.dap.protocol.ProgressUpdateEvent
import com.jetbrains.dap.protocol.TerminatedEvent
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Shows the adapter's standard DAP progress events (progressStart, progressUpdate, progressEnd) as a
 * background task in Rider's status bar. The adapter sends one progress per file it deploys.
 */
class MeadowDeployProgress(private val project: Project) {
    private class Shown(val progressId: String) {
        @Volatile var title: String = ""
        @Volatile var message: String? = null
        @Volatile var percentage: Double? = null
        val done = CountDownLatch(1)
    }

    private val lock = Any()
    private var current: Shown? = null

    fun start(progressId: String, title: String, message: String?, percentage: Double?) {
        val shown = Shown(progressId).also { it.title = title; it.message = message; it.percentage = percentage }
        synchronized(lock) {
            // files are sent one after another; a new one replaces the one still on screen
            current?.done?.countDown()
            current = shown
        }

        ProgressManager.getInstance().run(object : Task.Backgroundable(project, title, false) {
            override fun run(indicator: ProgressIndicator) {
                indicator.isIndeterminate = false
                while (!shown.done.await(100, TimeUnit.MILLISECONDS)) {
                    indicator.text = shown.title
                    indicator.text2 = shown.message ?: ""
                    shown.percentage?.let { indicator.fraction = (it / 100.0).coerceIn(0.0, 1.0) }
                }
            }
        })
    }

    fun update(progressId: String, message: String?, percentage: Double?) {
        val shown = synchronized(lock) { current?.takeIf { it.progressId == progressId } } ?: return
        if (message != null) shown.message = message
        if (percentage != null) shown.percentage = percentage
    }

    fun end(progressId: String) {
        synchronized(lock) {
            val shown = current?.takeIf { it.progressId == progressId } ?: return
            shown.done.countDown()
            current = null
        }
    }

    /** Ends whatever is on screen, for example when the session finishes in the middle of a file. */
    fun endAll() {
        synchronized(lock) {
            current?.done?.countDown()
            current = null
        }
    }
}

/**
 * Subscribes to the progress events, which Rider itself ignores. These handlers are added to Rider's own, and a
 * failure here must never get in the way of the debugger.
 */
fun DapClientHandlersBuilder.showProgress(progress: MeadowDeployProgress) {
    event(ProgressStartEvent) { args -> progress.start(args.progressId, args.title, args.message, args.percentage) }
    event(ProgressUpdateEvent) { args -> progress.update(args.progressId, args.message, args.percentage) }
    event(ProgressEndEvent) { args -> progress.end(args.progressId) }
    event(TerminatedEvent) { progress.endAll() }
}
