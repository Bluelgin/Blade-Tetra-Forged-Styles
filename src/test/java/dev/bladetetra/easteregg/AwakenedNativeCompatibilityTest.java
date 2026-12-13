package dev.bladetetra.easteregg;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;

final class AwakenedNativeCompatibilityTest {
    @Test
    void unverifiedBackportsAndFutureVersionsDoNotOptIntoNativeAwakenings() {
        assertFalse(AwakenedNativeCompatibility.supportsAuditedCombos(""));
        assertFalse(AwakenedNativeCompatibility.supportsAuditedCombos("1.9.64"));
        assertFalse(AwakenedNativeCompatibility.supportsAuditedCombos("1.9.66"));
        assertFalse(AwakenedNativeCompatibility.supportsAuditedCombos("1.9.68"));
        assertFalse(AwakenedNativeCompatibility.supportsAuditedCombos("1.9.67-SNAPSHOT"));
    }
}
