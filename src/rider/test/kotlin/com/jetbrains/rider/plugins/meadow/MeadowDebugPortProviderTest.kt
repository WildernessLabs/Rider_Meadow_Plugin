package com.jetbrains.rider.plugins.meadow

import com.jetbrains.rider.plugins.meadow.configurations.MeadowDebugPortProvider
import org.testng.Assert.assertTrue
import org.testng.annotations.Test

class MeadowDebugPortProviderTest {
    @Test
    fun portsStayInTheirRangeAndChangeFromOneSessionToTheNext() {
        val ports = List(250) { MeadowDebugPortProvider.getNextDebuggingPort() }

        assertTrue(ports.all { it in 55898..55998 })
        assertTrue(ports.zipWithNext().all { (first, second) -> first != second })
    }
}
