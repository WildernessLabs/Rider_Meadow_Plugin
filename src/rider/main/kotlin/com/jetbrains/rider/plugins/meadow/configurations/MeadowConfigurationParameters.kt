package com.jetbrains.rider.plugins.meadow.configurations

import com.intellij.openapi.project.Project

data class MeadowConfigurationParameters(var projectFilePath: String, val project: Project) {
    /** Lets the debugger run methods such as ToString() when showing variables. Off by default: it can disturb a suspended device. */
    var allowMethodEvaluation: Boolean = false

    /** An independent copy. The generated copy() would leave out the properties declared in the body. */
    fun copyParameters() = MeadowConfigurationParameters(projectFilePath, project).also {
        it.allowMethodEvaluation = allowMethodEvaluation
    }
}
