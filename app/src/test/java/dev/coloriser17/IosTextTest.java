package dev.coloriser17;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class IosTextTest {
    @Test
    public void stripsLeadingZeroFromSingleDigitHours() {
        assertEquals("9:41", IosText.formatClock("09:41"));
        assertEquals("1:05", IosText.formatClock("01:05"));
        assertEquals("9:41", IosText.formatClock("9:41"));
    }

    @Test
    public void keepsDoubleDigitAndMidnightHours() {
        assertEquals("10:09", IosText.formatClock("10:09"));
        assertEquals("12:30", IosText.formatClock("12:30"));
        assertEquals("00:30", IosText.formatClock("00:30"));
    }

    @Test
    public void keepsSuffixAndIgnoresNonClockText() {
        assertEquals("9:41 AM", IosText.formatClock("09:41 AM"));
        assertEquals("Pazartesi 09:41", IosText.formatClock("Pazartesi 09:41"));
        assertEquals("09:4", IosText.formatClock("09:4"));
        assertEquals("", IosText.formatClock(""));
        assertNull(IosText.formatClock(null));
    }
}
