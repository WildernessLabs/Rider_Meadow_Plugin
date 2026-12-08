package com.jetbrains.rider.plugins.meadow.dap

import org.testng.Assert.assertEquals
import org.testng.annotations.AfterMethod
import org.testng.annotations.BeforeMethod
import org.testng.annotations.Test
import java.io.File
import java.nio.file.Files
import java.nio.file.Path

class MeadowAdapterCommandLineTest {
    private lateinit var adapterDir: Path

    @BeforeMethod
    fun createDirectory() {
        adapterDir = Files.createTempDirectory("meadow-adapter-test")
    }

    @AfterMethod
    fun removeDirectory() {
        adapterDir.toFile().deleteRecursively()
    }

    @Test
    fun runsThePortableBuildWithDotnetAndKeepsALog() {
        val dll = Files.createFile(adapterDir.resolve("meadow-debugging.dll"))
        val logs = adapterDir.resolve("logs")

        val commandLine = adapterCommandLine(adapterDir, logs)

        assertEquals(commandLine.exePath, "dotnet")
        assertEquals(
            commandLine.parametersList.list,
            listOf(dll.toString(), "--trace", "--log-dir=${logs.resolve("meadow-adapter")}")
        )
        assertEquals(commandLine.workDirectory, adapterDir.toFile())
    }

    @Test
    fun fallsBackToTheWindowsLauncher() {
        val commandLine = adapterCommandLine(adapterDir, adapterDir.resolve("logs"))

        assertEquals(File(commandLine.exePath).name, "meadow-debugging.exe")
        assertEquals(commandLine.parametersList.list, emptyList<String>())
    }
}
