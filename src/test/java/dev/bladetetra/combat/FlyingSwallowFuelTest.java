package dev.bladetetra.combat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlyingSwallowFuelTest {
    @Test
    void fullNativeRankPaysExactlyTwentyFourSixteenAndTwelveSeconds() {
        assertDuration(FlyingSwallowFuel.Rate.BEWITCHED, 480);
        assertDuration(FlyingSwallowFuel.Rate.INSCRIBED, 320);
        assertDuration(FlyingSwallowFuel.Rate.SEALED, 240);
    }

    @Test
    void usesNativeTypeLabelOrderAndTreatsPlainBladeAsSealed() {
        assertEquals(FlyingSwallowFuel.Rate.BEWITCHED, FlyingSwallowFuel.Rate.forBlade(false, true, true));
        assertEquals(FlyingSwallowFuel.Rate.INSCRIBED, FlyingSwallowFuel.Rate.forBlade(false, false, true));
        assertEquals(FlyingSwallowFuel.Rate.SEALED, FlyingSwallowFuel.Rate.forBlade(false, false, false));
        assertEquals(FlyingSwallowFuel.Rate.SEALED, FlyingSwallowFuel.Rate.forBlade(true, true, true));
    }

    @Test
    void lowRankPaysItsLastPointAndVisualFuelNeverStartsFull() {
        var fuel = new FlyingSwallowFuel(1799, 1);
        assertEquals(1.0F / 1799, fuel.fraction(1), 0.000001F);
        assertEquals(1L, fuel.charge(1, FlyingSwallowFuel.Rate.BEWITCHED));
        assertTrue(fuel.depleted(0));
        assertEquals(0.0F, fuel.fraction(0), 0.000001F);
    }

    @Test
    void rankGrantedAfterTakeoffDoesNotBecomeFlightFuel() {
        var fuel = new FlyingSwallowFuel(1800, 20);
        long actualNativeRank = 1800;
        actualNativeRank -= fuel.charge(actualNativeRank, FlyingSwallowFuel.Rate.BEWITCHED);
        assertFalse(fuel.depleted(actualNativeRank));
        assertEquals(17.0F / 1800, fuel.fraction(actualNativeRank), 0.000001F);
        actualNativeRank -= fuel.charge(actualNativeRank, FlyingSwallowFuel.Rate.SEALED);
        assertFalse(fuel.depleted(actualNativeRank));
        actualNativeRank -= fuel.charge(actualNativeRank, FlyingSwallowFuel.Rate.SEALED);
        actualNativeRank -= fuel.charge(actualNativeRank, FlyingSwallowFuel.Rate.SEALED);
        assertEquals(1780, actualNativeRank);
        assertTrue(fuel.depleted(actualNativeRank));
    }

    @Test
    void anotherAbilitySpendingRankStopsFlightWithoutOverdraft() {
        var fuel = new FlyingSwallowFuel(1799, 900);
        assertEquals(2L, fuel.charge(2, FlyingSwallowFuel.Rate.SEALED));
        assertTrue(fuel.depleted(0));
        assertEquals(0L, fuel.charge(-10, FlyingSwallowFuel.Rate.SEALED));
    }

    private static void assertDuration(FlyingSwallowFuel.Rate rate, int expectedTicks) {
        for (long nativeCapacity : new long[] {1, 299, 1799, 1800, 5001}) {
            var flight = new FlyingSwallowFuel(nativeCapacity, nativeCapacity);
            long rank = nativeCapacity;
            for (int i = 0; i < expectedTicks; i++) {
                assertFalse(flight.depleted(rank));
                rank -= flight.charge(rank, rate);
            }
            assertTrue(flight.depleted(rank));
            assertEquals(0L, rank);
        }
    }
}
