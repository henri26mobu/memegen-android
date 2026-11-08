package dev.rangermobu.memegen

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LogicTest {
    @Test fun bandeauHaut() = assertArrayEquals(intArrayOf(200, 130, 0, 30), canvasGeometry(200, 100, Side.Top, 0.3f))
    @Test fun bandeauGauche() = assertArrayEquals(intArrayOf(260, 100, 60, 0), canvasGeometry(200, 100, Side.Left, 0.3f))
    @Test fun sansBandeau() = assertArrayEquals(intArrayOf(200, 100, 0, 0), canvasGeometry(200, 100, Side.None, 0.3f))
    @Test fun filtreNeutreEstIdentite() {
        val m = filterMatrix(Filters())
        for (i in 0..2) for (k in 0..4) assertEquals(if (i == k) 1f else 0f, m[i * 5 + k], 1e-5f)
    }
    @Test fun noirEtBlancDonneDuGris() {
        val m = filterMatrix(Filters(saturation = -1f))
        for (k in 0..2) { assertEquals(m[k], m[5 + k], 1e-5f); assertEquals(m[k], m[10 + k], 1e-5f) }
    }
    @Test fun luminositeMaxSature() = assertEquals(255f, filterMatrix(Filters(brightness = 1f))[4], 1e-3f)
    @Test fun retourALaLigne() = assertEquals(listOf("aa bb", "cc"), wrap("aa bb cc", 5f) { it.length.toFloat() })
    @Test fun texteTientDansLaZone() {
        val (px, lines) = fitText("hello world this is a long meme text", 100f, 40f, 30f) { p, s -> s.length * p * 0.5f }
        assertTrue(lines.size * px * 1.1f <= 40f || px <= 6f)
        assertTrue(lines.all { it.length * px * 0.5f <= 100f } || px <= 6f)
    }
    @Test fun zoneDuBandeau() {
        assertNull(bandBoxRect(Side.None, 0.3f))
        assertArrayEquals(floatArrayOf(0.5f, 0.15f / 1.3f, 0.95f, 0.3f / 1.3f), bandBoxRect(Side.Top, 0.3f)!!, 1e-5f)
    }
}
