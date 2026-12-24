package com.toytao.dice.core

import java.io.File
import java.net.URLClassLoader
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Regression test for a class-initialization cycle: whichever [DieType] subclass was touched
 * first used to appear as null inside [DieType.standard] and [DieType.polyhedral].
 * Each case runs in a fresh class loader so it controls which class is initialized first.
 */
class DieTypeInitOrderTest {
    private val classPath = System.getProperty("java.class.path")
        .split(File.pathSeparator)
        .filter { it.isNotEmpty() }
        .map { File(it).toURI().toURL() }
        .toTypedArray()

    @Test
    fun listsAreCompleteWhicheverTypeIsInitializedFirst() {
        val firstTouched = listOf("D4", "D6", "D8", "D10", "D12", "D20", "D100", "Coin", "Fudge", "Custom", "Companion")
        for (name in firstTouched) {
            URLClassLoader(classPath, ClassLoader.getPlatformClassLoader()).use { loader ->
                Class.forName("com.toytao.dice.core.DieType\$$name", true, loader)
                val dieType = Class.forName("com.toytao.dice.core.DieType", true, loader)
                assertTrue(dieType.classLoader === loader, "DieType must come from the fresh loader")
                val companion = dieType.getField("Companion").get(null)
                val standard = companion.javaClass.getMethod("getStandard").invoke(companion) as List<*>
                val polyhedral = companion.javaClass.getMethod("getPolyhedral").invoke(companion) as List<*>
                assertEquals(9, standard.size, "standard after touching $name first")
                assertTrue(standard.none { it == null }, "standard has a null after touching $name first")
                assertEquals(7, polyhedral.size, "polyhedral after touching $name first")
                assertTrue(polyhedral.none { it == null }, "polyhedral has a null after touching $name first")
            }
        }
    }
}
