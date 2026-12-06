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
import com.intellij.platform.dap.DapClient
import com.intellij.platform.dap.DapEventConsumer
import com.intellij.platform.dap.DebugAdapterDescriptor
import com.intellij.platform.dap.DebugAdapterSupportProvider
import com.intellij.platform.dap.connection.CommandLineDebugAdapterHandle
import com.intellij.platform.dap.connection.DebugAdapterHandle
import com.jetbrains.rider.plugins.meadow.configurations.MeadowConfiguration
import com.jetbrains.rider.plugins.meadow.configurations.toExecutable
import com.jetbrains.rider.plugins.meadow.model.meadowPluginModel
import com.jetbrains.rider.plugins.meadow.progress.MeadowDeployProgress
import com.jetbrains.rider.plugins.meadow.progress.withProgress
import com.jetbrains.rider.projectView.solution
import org.eclipse.lsp4j.debug.InitializeRequestArguments
import java.nio.file.Files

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
                val adapterDll = adapterDir.resolve("meadow-debugging.dll")

                // Run the portable build with dotnet, as the VS Code extension does, so it works on Windows,
                // macOS and Linux. The .exe is a Windows only launcher. Keep it as a fallback.
                val commandLine = if (Files.exists(adapterDll)) {
                    // a log file for every session, so a problem can be investigated afterwards
                    val logDir = PathManager.getLogDir().resolve("meadow-adapter")
                    GeneralCommandLine("dotnet", adapterDll.toString(), "--trace", "--log-dir=$logDir")
                } else {
                    GeneralCommandLine(adapterDir.resolve("meadow-debugging.exe").toString())
                }
                commandLine.workDirectory = adapterDir.toFile()

                return CommandLineDebugAdapterHandle(commandLine)
            }

            // Deployment progress arrives as standard DAP events; show them in the status bar.
            override fun createClient(consumer: DapEventConsumer): DapClient =
                super.createClient(consumer.withProgress(MeadowDeployProgress(project)))

            override fun createInitializeParams(): InitializeRequestArguments =
                super.createInitializeParams().apply {
                    clientID = "rider"
                    clientName = "JetBrains Rider"
                    supportsProgressReporting = true
                }

            override val breakpointsDescription = DapBreakpointsDescription(
                MeadowLineBreakpointType::class.java,
                MeadowExceptionBreakpointType::class.java
            )
        }
}
