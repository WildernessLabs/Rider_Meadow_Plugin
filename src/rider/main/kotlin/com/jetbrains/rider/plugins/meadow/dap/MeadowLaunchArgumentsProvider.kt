package com.jetbrains.rider.plugins.meadow.dap

import com.intellij.execution.configurations.RunProfile
import com.intellij.execution.executors.DefaultDebugExecutor
import com.intellij.openapi.project.Project
import com.intellij.platform.dap.DapLaunchArgumentsProvider
import com.intellij.platform.dap.DapStartRequest
import com.intellij.platform.dap.LaunchRequestArguments
import com.jetbrains.rider.plugins.meadow.configurations.MeadowConfiguration

/** Tells Rider that a Meadow run configuration can be debugged, and with which launch arguments. */
class MeadowLaunchArgumentsProvider : DapLaunchArgumentsProvider {
    override fun isApplicable(executorId: String, profile: RunProfile): Boolean =
        executorId == DefaultDebugExecutor.EXECUTOR_ID && profile is MeadowConfiguration

    override fun getLaunchArguments(project: Project, profile: RunProfile): LaunchRequestArguments =
        LaunchRequestArguments(MeadowDebugAdapterId, DapStartRequest.Launch, (profile as MeadowConfiguration).launchArguments())
}
