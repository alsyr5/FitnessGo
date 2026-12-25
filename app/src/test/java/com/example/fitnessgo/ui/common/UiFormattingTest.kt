package com.example.fitnessgo.ui.common

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneOffset

class UiFormattingTest {
    @Test
    fun integerCellsTrimZerosIgnoreNonDigitsAndRespectTheirDigitLimit() {
        assertEquals("0", sanitizeNumber("000", decimal = false, maxDigits = 3))
        assertEquals("123", sanitizeNumber("00123", decimal = false, maxDigits = 3))
        assertEquals("42", sanitizeNumber("42 reps", decimal = false, maxDigits = 4))
        assertEquals("123", sanitizeNumber("12345", decimal = false, maxDigits = 3))
        assertEquals("1234", sanitizeNumber("12345", decimal = false, maxDigits = 4))
    }

    @Test
    fun weightCellsAcceptOneDecimalSeparatorAndKeepPartialTyping() {
        assertEquals("9.5", sanitizeNumber("9,5", decimal = true, maxDigits = 3))
        assertEquals("0.50", sanitizeNumber("00,50", decimal = true, maxDigits = 3))
        assertEquals("0.", sanitizeNumber("0.", decimal = true, maxDigits = 3))
        assertEquals("999.99", sanitizeNumber("999.999", decimal = true, maxDigits = 3))
        assertEquals("12.3456", sanitizeNumber("12.3456", decimal = true, maxDigits = 4))
        assertEquals("12.34", sanitizeNumber("12.3.4", decimal = true, maxDigits = 3))
    }

    @Test
    fun weightCellsRequireAWholePart() {
        assertEquals("", sanitizeNumber(".", decimal = true, maxDigits = 3))
        assertEquals("", sanitizeNumber(".5", decimal = true, maxDigits = 3))
    }

    @Test
    fun labelsUseSingularAndPluralForms() {
        assertEquals("0 workouts", countLabel(0, "workout"))
        assertEquals("1 workout", countLabel(1, "workout"))
        assertEquals("2 workouts", countLabel(2, "workout"))
        assertEquals("1 exercise file", countLabel(1, "exercise file"))
        assertEquals("2 exercise files", countLabel(2, "exercise file"))
    }

    @Test
    fun timestampsUseTheRequestedPatternAndZone() {
        assertEquals("00:00", formatTime(0L, zone = ZoneOffset.UTC))
        assertEquals("1970-01-01", formatTime(0L, "yyyy-MM-dd", ZoneOffset.UTC))
        assertEquals(
            "1970-01-01 00:00",
            formatTimestamp("1970-01-01T00:00:00Z", "yyyy-MM-dd HH:mm", ZoneOffset.UTC)
        )
        assertEquals("not-a-date", formatTimestamp("not-a-date", zone = ZoneOffset.UTC))
    }
}
