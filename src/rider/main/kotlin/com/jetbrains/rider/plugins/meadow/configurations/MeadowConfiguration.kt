package com.jetbrains.rider.plugins.meadow.configurations

import com.intellij.execution.configurations.ConfigurationFactory
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.JDOMExternalizerUtil
import com.intellij.platform.dap.DapLaunchArgumentsProvider
import com.intellij.platform.dap.DapStartRequest
import com.intellij.platform.dap.DebugAdapterId
import com.jetbrains.rider.plugins.meadow.dap.MeadowDebugAdapterId
import com.jetbrains.rider.plugins.meadow.devices.MeadowDevicesProvider
import com.jetbrains.rider.run.configurations.IProjectBasedRunConfiguration
import com.jetbrains.rider.run.configurations.RiderRunConfiguration
import com.intellij.internal.statistic.eventLog.events.EventPair
import com.jetbrains.rider.run.devices.DevicesConfiguration
import com.jetbrains.rider.run.devices.DevicesProvider
import org.jdom.Element
import java.io.File

class MeadowConfiguration(
    name: String,
    project: Project,
    factory: ConfigurationFactory,
    val parameters: MeadowConfigurationParameters
) : RiderRunConfiguration(name, project, factory, { MeadowConfigurationEditor(it) }, MeadowExecutorFactory(parameters)),
    DevicesConfiguration, IProjectBasedRunConfiguration,
    DapLaunchArgumentsProvider {

    companion object {
        private const val PROJECT_PATH = "PROJECT_PATH"
        private const val ALLOW_METHOD_EVALUATION = "ALLOW_METHOD_EVALUATION"
        private const val PROPERTY_FILE_PREFIX = "meadow_debug_"
        private const val STALE_PROPERTY_FILE_AGE_MS = 24L * 60 * 60 * 1000

        // the property file of the session that is running; the next session removes it
        private var lastPropertyFile: File? = null

        /** Removes the previous session's property file and any left behind by sessions that never cleaned up. */
        private fun deleteStalePropertyFiles() {
            lastPropertyFile?.delete()
            lastPropertyFile = null

            val tempDir = File(System.getProperty("java.io.tmpdir"))
            val cutoff = System.currentTimeMillis() - STALE_PROPERTY_FILE_AGE_MS
            tempDir.listFiles { f -> f.name.startsWith(PROPERTY_FILE_PREFIX) && f.name.endsWith(".props") && f.lastModified() < cutoff }
                ?.forEach { it.delete() }
        }
    }

    override val provider: DevicesProvider = MeadowDevicesProvider(project)

    override fun readExternal(element: Element) {
        parameters.projectFilePath = JDOMExternalizerUtil.readField(element, PROJECT_PATH) ?: ""
        parameters.allowMethodEvaluation = JDOMExternalizerUtil.readField(element, ALLOW_METHOD_EVALUATION) == "true"
    }

    override fun writeExternal(element: Element) {
        JDOMExternalizerUtil.writeField(element, PROJECT_PATH, parameters.projectFilePath)
        JDOMExternalizerUtil.writeField(element, ALLOW_METHOD_EVALUATION, parameters.allowMethodEvaluation.toString())
    }

    override fun getProjectFilePath(): String {
        return parameters.projectFilePath
    }

    override fun setProjectFilePath(path: String) {
        parameters.projectFilePath = path
    }

    // Required by updated RiderRunConfiguration API (usage data collection)
    // Return empty list for now; extend later with real usage metrics.
    override fun getAdditionalUsageData(): List<EventPair<*>> = emptyList()

    // DapLaunchArgumentsProvider — tells DapProgramRunner how to launch the DAP adapter
    override val adapterId: DebugAdapterId = MeadowDebugAdapterId
    override val request: DapStartRequest = DapStartRequest.Launch

    override fun arguments(): Map<String, Any?> {
        val executable = parameters.toExecutable(project)

        // Generate MSBuild property file — adapter reads OutputPath + AssemblyName from this
        val outputDir = executable.appPath.parentFile.absolutePath
        val assemblyName = executable.appPath.nameWithoutExtension
        deleteStalePropertyFiles()
        val tempFile = File.createTempFile(PROPERTY_FILE_PREFIX, ".props")
        tempFile.writeText("OutputPath=${outputDir}${File.separator}\nAssemblyName=${assemblyName}\n")
        tempFile.deleteOnExit()
        lastPropertyFile = tempFile

        val debugPort = MeadowDebugPortProvider.getNextDebuggingPort()

        val arguments = mutableMapOf<String, Any?>(
            "projectPath" to executable.projectFilePath,
            "projectConfiguration" to "Debug",
            "serial" to executable.device.port,
            "debugPort" to debugPort,
            "msbuildPropertyFile" to tempFile.absolutePath,
            "debuggerName" to "Rider"
        )
        if (parameters.allowMethodEvaluation) {
            arguments["allowMethodEvaluation"] = true
        }
        return arguments
    }
}