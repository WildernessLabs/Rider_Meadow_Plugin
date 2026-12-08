package com.jetbrains.rider.plugins.meadow

import com.intellij.openapi.project.Project
import com.jetbrains.rider.plugins.meadow.configurations.MeadowConfigurationParameters
import org.testng.Assert.assertEquals
import org.testng.Assert.assertFalse
import org.testng.Assert.assertSame
import org.testng.Assert.assertTrue
import org.testng.annotations.Test
import java.lang.reflect.Proxy

class MeadowConfigurationParametersTest {
    // The parameters only hold on to the project, so one that does nothing is enough
    private val project = Proxy.newProxyInstance(
        Project::class.java.classLoader, arrayOf(Project::class.java)
    ) { _, _, _ -> null } as Project

    @Test
    fun copyKeepsEveryValue() {
        val original = MeadowConfigurationParameters("Demo.csproj", project)
        original.allowMethodEvaluation = true

        val copy = original.copyParameters()

        assertEquals(copy.projectFilePath, "Demo.csproj")
        assertSame(copy.project, project)
        assertTrue(copy.allowMethodEvaluation)
    }

    // Run configurations cloned from a template once shared one object, so all of them got the same project
    @Test
    fun changingACopyLeavesTheOthersAlone() {
        val template = MeadowConfigurationParameters("", project)
        val first = template.copyParameters()
        val second = template.copyParameters()

        first.projectFilePath = "Demo.csproj"
        first.allowMethodEvaluation = true
        second.projectFilePath = "Driver.csproj"

        assertEquals(template.projectFilePath, "")
        assertFalse(template.allowMethodEvaluation)
        assertEquals(first.projectFilePath, "Demo.csproj")
        assertEquals(second.projectFilePath, "Driver.csproj")
        assertFalse(second.allowMethodEvaluation)
    }
}
