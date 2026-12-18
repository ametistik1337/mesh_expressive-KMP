package ru.mesh.expressive.feature.cdz

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CdzNumberInputTest {

    @Test
    fun normalizeCdzNumberInputConvertsDotToCommaAndPrependsLeadingZero() {
        assertEquals("3,", normalizeCdzNumberInput("3."))
        assertEquals("3,", normalizeCdzNumberInput("3,"))
        assertEquals("3,5", normalizeCdzNumberInput("3.5"))
        assertEquals("0,5", normalizeCdzNumberInput(".5"))
        assertEquals("-0,25", normalizeCdzNumberInput("-.25"))
        assertEquals("-12,3", normalizeCdzNumberInput("−12.3"))
        assertEquals("0,5", normalizeCdzNumberInput("00.5"))
        assertEquals("5", normalizeCdzNumberInput("05"))
        assertEquals("-5", normalizeCdzNumberInput("-05"))
        assertNull(normalizeCdzNumberInput("1,2."))
        assertNull(normalizeCdzNumberInput("12a"))
    }

    @Test
    fun parseCdzNumberParsesCommaAndDotWhileIgnoringIncompleteInput() {
        assertEquals(3.5, parseCdzNumber("3,5") ?: 0.0, 0.0001)
        assertEquals(-0.25, parseCdzNumber("-0.25") ?: 0.0, 0.0001)
        assertEquals(0.0, parseCdzNumber("-0") ?: 1.0, 0.0001)
        assertNull(parseCdzNumber("-"))
        assertNull(parseCdzNumber("3,"))
        assertNull(parseCdzNumber(""))
    }

    @Test
    fun formatCdzNumberDisplayFormatsDotNumbersAsRussianDecimalCommas() {
        assertEquals("0,5", formatCdzNumberDisplay("0.5"))
        assertEquals("-3,14", formatCdzNumberDisplay("-3.14"))
        assertEquals("0,75", formatCdzNumberDisplay("00,75"))
        assertEquals("5", formatCdzNumberDisplay("05"))
        assertEquals("-5", formatCdzNumberDisplay("-05"))
    }
}
