package com.jetbrains.rider.plugins.meadow.dap

import com.intellij.execution.ExecutionResult
import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.execution.runners.ExecutionEnvironment
import com.intellij.ide.plugins.PluginManagerCore
import com.intellij.openapi.application.PathManager
import com.intellij.openapi.extensions.PluginId
import com.intellij.openapi.project.Project
import com.intellij.openapi.rd.util.lifetime
import com.intellij.platform.dap.DapBreakpointsDescription
import com.intellij.platform.dap.DebugAdapterDescriptor
import com.intellij.platform.dap.DebugAdapterSupportProvider
import com.intellij.platform.dap.connection.CommandLineDebugAdapterHandle
import com.intellij.platform.dap.connection.DebugAdapterHandle
import com.jetbrains.rider.plugins.meadow.configurations.MeadowConfiguration
import com.jetbrains.rider.plugins.meadow.configurations.toExecutable
import com.jetbrains.rider.plugins.meadow.model.meadowPluginModel
import com.jetbrains.rider.plugins.meadow.progress.MeadowDeployProgress
import com.jetbrains.rider.plugins.meadow.progress.showProgress
import com.intellij.platform.dap.DapCustomization
import com.jetbrains.dap.impl.DapClientHandlersBuilder
import com.intellij.openapi.util.registry.Registry
import com.jetbrains.rider.projectView.solution
import java.nio.file.Files
import java.nio.file.Path

private const val LAUNCH_TIMEOUT_MS = 15 * 60 * 1000

/**
 * Runs the portable build with dotnet, as the VS Code extension does, so it works on Windows, macOS and Linux.
 * The .exe is a Windows only launcher, kept as a fallback.
 */
internal fun adapterCommandLine(adapterDir: Path, ideLogDir: Path): GeneralCommandLine {
    val adapterDll = adapterDir.resolve("meadow-debugging.dll")
    val commandLine = if (Files.exists(adapterDll)) {
        // a log file for every session, so a problem can be investigated afterwards
        GeneralCommandLine("dotnet", adapterDll.toString(), "--trace", "--log-dir=${ideLogDir.resolve("meadow-adapter")}")
    } else {
        GeneralCommandLine(adapterDir.resolve("meadow-debugging.exe").toString())
    }
    commandLine.workDirectory = adapterDir.toFile()
    return commandLine
}

class MeadowDebugAdapterSupportProvider : DebugAdapterSupportProvider<MeadowDebugAdapterId> {
    override val adapterId = MeadowDebugAdapterId

    override fun createDebugAdapterDescriptor(project: Project): DebugAdapterDescriptor<MeadowDebugAdapterId> =
        object : DebugAdapterDescriptor<MeadowDebugAdapterId>() {
            override val id = MeadowDebugAdapterId

            override suspend fun launchDebugAdapter(
                environment: ExecutionEnvironment,
                executionResult: ExecutionResult?,
                sessionId: String,
            ): DebugAdapterHandle {
                // The adapter answers the launch request only after deploying, which can take minutes
                allowForDeployTime()

                // Release serial port before adapter takes exclusive access
                val config = environment.runnerAndConfigurationSettings?.configuration as? MeadowConfiguration
                if (config != null) {
                    val executable = config.parameters.toExecutable(project)
                    try {
                        project.solution.meadowPluginModel.dropSessionForPort
                            .startSuspending(project.lifetime, executable.device.port)
                    } catch (_: Exception) {
                        // No existing session to drop — that's fine
                    }
                }

                // Resolve adapter binary path within plugin distribution
                val pluginPath = PluginManagerCore.getPlugin(
                    PluginId.getId("com.wildernesslabs.rider.meadow")
                )!!.pluginPath
                val adapterDir = pluginPath.resolve("DapAdapter")

                val commandLine = adapterCommandLine(adapterDir, PathManager.getLogDir())

                return CommandLineDebugAdapterHandle(commandLine)
            }

            // Rider warns "Program launch timeout" after dap.timeout.launch (10 seconds by default).
            // The setting is shared by all debug adapters, and is only ever raised.
            private fun allowForDeployTime() {
                val timeout = Registry.get("dap.timeout.launch")
                if (timeout.asInteger() < LAUNCH_TIMEOUT_MS) timeout.setValue(LAUNCH_TIMEOUT_MS)
            }

            // Deployment progress arrives as standard DAP events; show them in the status bar.
            override val customization = object : DapCustomization() {
                override fun registerProtocolHandlers(builder: DapClientHandlersBuilder) {
                    super.registerProtocolHandlers(builder)
                    builder.showProgress(MeadowDeployProgress(project))
                }
            }

            override val breakpointsDescription = DapBreakpointsDescription(
                MeadowLineBreakpointType::class.java,
                MeadowExceptionBreakpointType::class.java
            )
        }
}
