package dev.bladetetra.architecture;

import dev.bladetetra.network.BladeTechniqueVfxPacket;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/** Compatibility constraints stronger than a legacy constant-count budget. */
class ExecutableGuardrailsTest {
    @Test
    void legacyTechniqueWireIdsAreFrozen() throws Exception {
        // Position is the legacy on-wire integer, not a new registry ordinal.
        var expected = List.of(
                "PURSUIT_RETURN",
                "MIRROR_DUEL",
                "SEAL_LINK",
                "SEAL_BREAK",
                "SEAL_SUCCESS",
                "SEAL_FAILURE",
                "COUNTER_CLASH",
                "BOUNDARY_STRIKE",
                "TORII_CAGE",
                "CAGE_PULSE",
                "CAGE_SUCCESS",
                "CAGE_FAILURE",
                "BOUNDARY_FLASH",
                "TORII_SWEEP",
                "PURSUIT_LOCK",
                "PURSUIT_SWORD",
                "MOON_ECHO_FIELD",
                "MOON_ECHO_FALSE",
                "MOON_ECHO_TRUE",
                "MOON_ECHO_FAILURE",
                "SWORD_WHEEL",
                "SWORD_WHEEL_BREAK",
                "MIRROR_DUEL_FAILURE",
                "SCISSOR_FEINT",
                "SCISSOR_GUARD",
                "SCISSOR_FAILURE",
                "SCISSOR_BREAK",
                "BOUNDARY_FLASH_RELEASE",
                "BOUNDARY_WALL",
                "BOUNDARY_WALL_BREAK",
                "BOUNDARY_FLASH_IMPACT",
                "BOUNDARY_CHARGE",
                "BOUNDARY_WALL_GAP",
                "BOUNDARY_WALL_GAP_WARNING",
                "BOUNDARY_SUPPRESSION_FLAME",
                "AKATSUKI_FINAL_MOON",
                "AKATSUKI_FINAL_MOON_END",
                "TWIN_FOX_MOONHUNT",
                "TWIN_FOX_MOONHUNT_IMPACT",
                "TWIN_FOX_PURSUIT_MARK",
                "TWIN_FOX_PURSUIT_CROSS",
                "TWIN_PHASE_YASHA",
                "TWIN_PHASE_KIKOUKU");
        var fields = Arrays.stream(BladeTechniqueVfxPacket.class.getDeclaredFields())
                .filter(f -> f.getType() == int.class
                        && Modifier.isPublic(f.getModifiers())
                        && Modifier.isStatic(f.getModifiers())
                        && Modifier.isFinal(f.getModifiers()))
                .toList();
        assertEquals(expected.size(), fields.size(), "Use the modular VFX registry for new families");
        for (int i = 0; i < expected.size(); i++) {
            assertEquals(i, BladeTechniqueVfxPacket.class.getField(expected.get(i)).getInt(null),
                    "Existing network ID changed: " + expected.get(i));
        }
    }

    @Test
    void damageFilterCannotDirectlyReenterOwnerHurt() throws Exception {
        var source = read("challenge/MikageDamageService.java");
        assertFalse(Pattern.compile("\\bowner\\s*\\.\\s*hurt\\s*\\(").matcher(source).find(),
                "Route damage through the injected vanillaHurt callback, never owner.hurt");
    }

    @Test
    void textureManagerDoesNotContainKnownProviderIds() throws Exception {
        var source = read("client/MaterialTextureManager.java").toLowerCase(java.util.Locale.ROOT);
        for (String provider : List.of("sjap", "yakumo", "more_mod_tetra")) {
            assertFalse(source.contains(provider), "Provider-specific visuals belong outside the atlas manager: " + provider);
        }
    }

    private static String read(String file) throws Exception {
        return Files.readString(Path.of("src/main/java/dev/bladetetra", file));
    }
}
