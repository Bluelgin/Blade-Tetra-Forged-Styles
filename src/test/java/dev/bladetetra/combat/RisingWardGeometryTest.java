package dev.bladetetra.combat;

import org.junit.jupiter.api.Test;

import static dev.bladetetra.combat.RisingWardGeometry.*;
import static org.junit.jupiter.api.Assertions.*;

class RisingWardGeometryTest {
    private static final double EPS = 1.0e-7D;
    private static final Volume ZOMBIE = Frame.ofDegrees(0.0F).volume(0.3D, 0.3D, 1.95D);

    @Test
    void minecraftYawUsesNegativeXAtNinetyAndKeepsGroundHeight() {
        Frame frame = Frame.ofDegrees(90.0F);
        Point forward = frame.world(new Point(0, 2.6, 4));
        assertEquals(-4, forward.x(), EPS);
        assertEquals(2.6, forward.y(), EPS);
        assertEquals(0, forward.z(), EPS);
        Point original = new Point(1.1, 0.6, 5.5);
        Point world = frame.world(original);
        Point inverse = frame.local(world.x(), world.y(), world.z());
        assertEquals(original.x(), inverse.x(), EPS);
        assertEquals(original.y(), inverse.y(), EPS);
        assertEquals(original.z(), inverse.z(), EPS);
    }

    @Test
    void aFastCrossingWithBothEndpointsOutsideStillHitsEntryFace() {
        Point start = new Point(-12, 0, 5), end = new Point(12, 0, 5);
        assertFalse(ZOMBIE.contains(start));
        assertFalse(ZOMBIE.contains(end));
        Crossing crossing = ZOMBIE.crossing(start, end);
        assertNotNull(crossing);
        assertEquals(Face.LEFT, crossing.face());
        assertEquals(-HALF_WIDTH - .3, crossing.contact().x(), EPS);
        assertFalse(ZOMBIE.contains(ZOMBIE.justOutside(crossing.face(), crossing.contact(), .025)));
    }

    @Test
    void protectsFrontRearAndRoofButHasAVisibleHeightLimit() {
        assertEquals(Face.FRONT, ZOMBIE.crossing(new Point(0, 0, 12), new Point(0, 0, 3)).face());
        assertEquals(Face.BACK, ZOMBIE.crossing(new Point(0, 0, -12), new Point(0, 0, 3)).face());
        var above = ZOMBIE.crossing(new Point(0, 4, 3), new Point(0, 0, 3));
        assertEquals(Face.TOP, above.face());
        assertEquals(HEIGHT, above.contact().y(), EPS);
        assertNull(ZOMBIE.crossing(new Point(-10, HEIGHT + .02, 3), new Point(10, HEIGHT + .02, 3)));
    }

    @Test
    void stationaryInitialOverlapHasNoEntryFaceAndSupportsSafeCandidateExit() {
        Point mob = new Point(0.7, 0.5, 4.0);
        Crossing overlap = ZOMBIE.crossing(mob, mob);
        assertNotNull(overlap);
        assertNull(overlap.face());
        assertEquals(0, overlap.t(), EPS);
        assertTrue(ZOMBIE.distanceTo(Face.RIGHT, mob) < ZOMBIE.distanceTo(Face.FRONT, mob));
        assertFalse(ZOMBIE.contains(ZOMBIE.justOutside(Face.RIGHT, mob, .025)));
    }

    @Test
    void bodyExtentMattersEvenWhenItsCenterDoesNotCrossThePaintedWall() {
        Point beside = new Point(1.31, 0.1, 4.1);
        assertTrue(ZOMBIE.contains(beside));
        assertFalse(Frame.ofDegrees(0).volume(0, 0, 0).contains(beside));
    }

    @Test
    void bladeTravelsDownTheCenterAndOnlyItsWakeCanWiden() {
        assertEquals(0, bladeFront(0), EPS);
        assertEquals(FRONT / 2, bladeFront(3.5), EPS);
        assertEquals(REAR / 2, openedRear(1), EPS);
        assertEquals(REAR, openedRear(2), EPS);
        assertEquals(0, widthAt(3, 3.5), EPS);
        assertEquals(HALF_WIDTH / 2, widthAt(3, 6), EPS);
        assertEquals(0, widthAt(FRONT, TRAVEL_TICKS), EPS);
        assertEquals(HALF_WIDTH, widthAt(FRONT, OPEN_TICKS), EPS);
        assertEquals(HALF_WIDTH, widthAt(REAR, OPEN_TICKS), EPS);
        assertEquals(100, TOTAL_TICKS - OPEN_TICKS);
    }

    @Test
    void noInvisibleEarlyRailAtTheFrontButTheNearLaneOpensFirst() {
        Frame frame = Frame.ofDegrees(0);
        assertNull(frame.openedVolume(.3, .3, 1.95, 0, 0));
        assertNull(frame.openedVolume(.3, .3, 1.95, 5, 3));
        var near = frame.openedVolume(.3, .3, 1.95, 0, 3);
        assertNotNull(near);
        assertNotNull(near.crossing(new Point(-2, 0, 0), new Point(0, 0, 0)));
        assertFalse(near.contains(new Point(1.3, 0, 0)));
        var full = frame.openedVolume(.3, .3, 1.95, 5, OPEN_TICKS);
        assertEquals(ZOMBIE, full);
        assertTrue(full.contains(new Point(1.3, 0, 5)));
        assertFalse(full.contains(new Point(0, HEIGHT + .02, 5)));
    }

    @Test
    void rankCostRoundsUpFifteenPercentAndDoesNotOverflow() {
        assertEquals(270L, rankCost(1799));
        assertEquals(1L, rankCost(1));
        assertEquals(0L, rankCost(0));
        assertEquals(1_383_505_805_528_216_372L, rankCost(Long.MAX_VALUE));
    }
}
