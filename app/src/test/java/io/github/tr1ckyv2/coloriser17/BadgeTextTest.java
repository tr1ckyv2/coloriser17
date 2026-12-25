package io.github.tr1ckyv2.coloriser17;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class BadgeTextTest {
    @Test public void capsCountAboveNinetyNine() {
        assertEquals("0", BadgeText.label(0));
        assertEquals("3", BadgeText.label(3));
        assertEquals("48", BadgeText.label(48));
        assertEquals("99", BadgeText.label(99));
        assertEquals("99+", BadgeText.label(100));
        assertEquals("99+", BadgeText.label(150));
    }
}
