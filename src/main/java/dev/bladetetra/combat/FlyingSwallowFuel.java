package dev.bladetetra.combat;

/** Clock for native Rank consumption, using exact half-rate units instead of rounding each tick. */
final class FlyingSwallowFuel {
    // 240 ticks at base rate (2/480 of maximum per tick).
    private static final int RATE_DENOMINATOR = 480;

    enum Rate {
        BEWITCHED(2), INSCRIBED(3), SEALED(4);

        private final int units;

        Rate(int units) {
            this.units = units;
        }

        static Rate forBlade(boolean sealed, boolean bewitched, boolean enchanted) {
            return sealed ? SEALED : bewitched ? BEWITCHED : enchanted ? INSCRIBED : SEALED;
        }
    }

    private final long capacity;
    private long remaining;
    private int remainder;

    FlyingSwallowFuel(long capacity, long initialRank) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("Rank capacity must be positive");
        }
        this.capacity = capacity;
        this.remaining = Math.max(0L, Math.min(initialRank, capacity));
    }

    long charge(long rank, Rate rate) {
        // A summon or combat effect may grant Rank during flight. Do not use those gains
        // to extend this flight past what was available when it started.
        remaining = available(rank);
        int fraction = remainder + (int) (capacity % RATE_DENOMINATOR) * rate.units;
        long cost = capacity / RATE_DENOMINATOR * rate.units + fraction / RATE_DENOMINATOR;
        remainder = fraction % RATE_DENOMINATOR;
        long paid = Math.min(remaining, cost);
        remaining -= paid;
        return paid;
    }

    private long available(long rank) {
        return Math.max(0L, Math.min(rank, remaining));
    }

    boolean depleted(long rank) {
        return available(rank) == 0L;
    }

    float fraction(long rank) {
        return (float) ((double) available(rank) / capacity);
    }
}
