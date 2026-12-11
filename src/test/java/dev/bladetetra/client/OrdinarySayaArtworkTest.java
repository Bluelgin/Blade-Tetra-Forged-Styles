package dev.bladetetra.client;

import dev.bladetetra.visual.SayaPresetSkin;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OrdinarySayaArtworkTest {
    @Test void oldModelsAndUnchangedArtKeepTheirOwnSource() {
        for (SayaPresetSkin preset : SayaPresetSkin.values()) {
            assertFalse(OrdinarySayaArtwork.hasComposition(false, preset));
            assertEquals(preset == SayaPresetSkin.SEIGAIHA || preset == SayaPresetSkin.SAKURA,
                    OrdinarySayaArtwork.hasComposition(true, preset));
        }
    }

    @Test void oldPathOverridesStillBeatLowerAlternateAndOptionalNewOverridesWork() {
        var order = List.of("base", "artist", "personal");
        assertTrue(OrdinarySayaArtwork.prefersAlternate("base", "base", order));
        assertFalse(OrdinarySayaArtwork.prefersAlternate("artist", "base", order));
        assertFalse(OrdinarySayaArtwork.prefersAlternate("personal", "artist", order));
        assertTrue(OrdinarySayaArtwork.prefersAlternate("artist", "personal", order));
        assertFalse(OrdinarySayaArtwork.prefersAlternate("unknown old source", "base", order));
        assertFalse(OrdinarySayaArtwork.prefersAlternate("base", "unknown new source", order));
    }
}
