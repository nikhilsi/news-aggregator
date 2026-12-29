package com.omspark.clearnews.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

class ThemeTest {
    /** Every color role of a scheme, by name. */
    private fun roles(scheme: ColorScheme): Map<String, Long> =
        ColorScheme::class.java.methods
            .filter { it.name.startsWith("get") && it.returnType == Long::class.javaPrimitiveType && it.parameterCount == 0 }
            .associate { it.name.removePrefix("get").substringBefore('-') to it.invoke(scheme) as Long }

    @Test
    fun `no role is left at Android's own color`() {
        // Black and white are the same in both on purpose.
        val white = setOf("Scrim", "OnPrimary", "OnSecondary", "OnTertiary", "OnError", "SurfaceContainerLowest")
        for ((ours, theirs, same) in listOf(
            Triple(LightColors, lightColorScheme(), white),
            Triple(DarkColors, darkColorScheme(), setOf("Scrim")),
        )) {
            val android = roles(theirs)
            val left = roles(ours).filter { (name, color) -> android[name] == color }.keys - same
            assertTrue("roles: ${roles(ours).size}", roles(ours).size > 40)
            assertEquals(emptySet<String>(), left)
        }
    }

    @Test
    fun `text reads on its background`() {
        for ((name, c, news) in listOf(Triple("light", LightColors, LightNewsColors), Triple("dark", DarkColors, DarkNewsColors))) {
            val pairs = mapOf(
                "text on the page" to (c.onBackground to c.background),
                "text on a card" to (c.onSurface to c.surface),
                "small text on the page" to (c.onSurfaceVariant to c.background),
                "small text on a card" to (c.onSurfaceVariant to c.surface),
                "the search hint" to (c.onSurfaceVariant to c.surfaceVariant),
                "text in a dialog" to (c.onSurface to c.surfaceContainerHigh),
                "small text in a dialog" to (c.onSurfaceVariant to c.surfaceContainerHigh),
                "the chosen tab" to (c.onSecondaryContainer to c.secondaryContainer),
                "a chip" to (c.onPrimaryContainer to c.primaryContainer),
                "a gray chip" to (c.onSurface to c.surfaceContainerHighest),
                "another outlet's headline" to (c.onSurface to c.surfaceVariant),
                "a button" to (c.onPrimary to c.primary),
                "a blue link on the page" to (c.primary to c.background),
                "a blue link on a card" to (c.primary to c.surface),
                "a short message" to (c.inverseOnSurface to c.inverseSurface),
                "an error" to (c.error to c.background),
                "Covered by, on the page" to (news.link to c.background),
                "caught up" to (news.caughtUp to c.background),
                "the New mark" to (news.onNewMark to news.newMark),
            )
            for ((what, pair) in pairs) {
                val ratio = contrast(pair.first, pair.second)
                assertTrue("$name, $what: ${"%.2f".format(ratio)}", ratio >= 4.5)
            }
            for ((what, dot) in listOf("Fox" to news.fox, "NPR" to news.npr)) {
                assertTrue("$name, the $what dot", contrast(dot, c.background) >= 3.0)
            }
        }
    }

    @Test
    fun `the contrast sum is right`() {
        assertEquals(21.0, contrast(Color.Black, Color.White), 0.01)
        assertEquals(4.39, contrast(Color(0xFF6B7280), Color(0xFFF3F4F6)), 0.01)
    }

    private fun contrast(a: Color, b: Color): Double {
        fun light(c: Color): Double {
            fun part(v: Float) = if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
            return 0.2126 * part(c.red) + 0.7152 * part(c.green) + 0.0722 * part(c.blue)
        }
        return (max(light(a), light(b)) + 0.05) / (min(light(a), light(b)) + 0.05)
    }
}
