package dev.bladetetra.client;

import java.security.MessageDigest;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;
import dev.bladetetra.forging.FoxLegacyParts;
import dev.bladetetra.visual.MaterialAppearance.FullerProfile;
import static dev.bladetetra.client.MaterialTextureStyleEngine.Palette;
import static org.junit.jupiter.api.Assertions.*;

class LegacyMaterialSurfaceTest {
    @Test void allAwakenedThemesAndAnyMixedFoxPieceRetainOldBaseArt() {
        for (var theme : AwakenedWeaponArt.Theme.values()) {
            for (var b : FoxLegacyParts.Color.values()) for (var s : FoxLegacyParts.Color.values())
            for (var g : FoxLegacyParts.Color.values()) for (var h : FoxLegacyParts.Color.values()) {
                var fox = new FoxLegacyParts(b,s,g,h);
                assertEquals(theme == AwakenedWeaponArt.Theme.NONE
                        && b == FoxLegacyParts.Color.NONE && s == FoxLegacyParts.Color.NONE
                        && g == FoxLegacyParts.Color.NONE && h == FoxLegacyParts.Color.NONE,
                        LegacyMaterialSurface.useOrdinary(theme,fox));
            }
        }
    }

    @Test void legacyFluteSamplesAreIdenticalToPreOverhaulPainter() throws Exception {
        var steel = new Palette(0x315267,0x7391A7,0xC9DBE4);
        var insert = new Palette(0x372141,0x8C428F,0xCC95E1);
        var hash = MessageDigest.getInstance("SHA-256");
        for (var profile : FullerProfile.values()) for (int iy=0; iy<120; iy++) for (int ix=0; ix<248; ix++) {
            int rgb=LegacyMaterialSurface.fuller(0x86A0B3,steel,insert,profile,1+ix*.25F,1+iy*.25F);
            hash.update((byte)(rgb>>16)); hash.update((byte)(rgb>>8)); hash.update((byte)rgb);
        }
        // Independent output of the previous 650b9df painter, sampled over all three profiles at quarter-texel increments.
        assertEquals("214533cabd9c8eb2b6daaf41605e797687ece7ebb2b74382c94cae8d520fcc1f",
                HexFormat.of().formatHex(hash.digest()));
    }
}
