package dev.coloriser17;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class BatteryGeometryTest {
    private static final float EPS = 0.001f;

    @Test
    public void laysOutBodyNubAndFillInsideBounds() {
        BatteryGeometry g = new BatteryGeometry(30f, 16f, 3f);

        assertTrue(g.bodyLeft >= 0f);
        assertTrue(g.bodyTop >= 0f);
        assertTrue(g.bodyRight < g.width);
        assertTrue(g.bodyBottom <= g.height);
        assertTrue(g.bodyCorner > 0f);
        assertTrue(g.nubLeft > g.bodyRight);
        assertTrue(g.nubRight <= g.width + EPS);
        assertTrue(g.nubTop >= 0f);
        assertTrue(g.nubBottom <= g.height + EPS);
        assertTrue(g.stroke > 0f);
        assertTrue(g.innerLeft > g.bodyLeft);
        assertTrue(g.innerRight < g.bodyRight);
        assertTrue(g.innerTop > g.bodyTop);
        assertTrue(g.innerBottom < g.bodyBottom);
    }

    @Test
    public void fillFollowsLevelAndClampsOutOfRangeValues() {
        BatteryGeometry g = new BatteryGeometry(30f, 16f, 3f);

        assertEquals(g.innerLeft, g.fillRight(0), EPS);
        assertEquals(g.innerRight, g.fillRight(100), EPS);
        assertTrue(g.fillRight(1) > g.innerLeft);
        assertTrue(g.fillRight(20) > g.fillRight(5));
        assertTrue(g.fillRight(50) > g.fillRight(20));
        assertTrue(g.fillRight(100) > g.fillRight(50));
        assertEquals(g.fillRight(0), g.fillRight(-20), EPS);
        assertEquals(g.fillRight(100), g.fillRight(250), EPS);
    }

    @Test
    public void survivesTinyBounds() {
        BatteryGeometry g = new BatteryGeometry(1f, 1f, 3f);
        assertTrue(g.bodyRight >= g.bodyLeft);
        assertTrue(g.innerRight >= g.innerLeft);
        assertTrue(g.fillRight(50) >= g.innerLeft);
        assertTrue(g.fillRight(50) <= g.innerRight + EPS);
    }
}
