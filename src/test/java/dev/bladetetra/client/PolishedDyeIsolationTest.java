package dev.bladetetra.client;

import dev.bladetetra.visual.MaterialAppearance.TsukaProfile;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PolishedDyeIsolationTest {
    @Test void physicalAndFlatTexturesMustNotBothConsumeOneExplicitDye() {
        var complete=OrdinaryFinishSheet.decode(128,288,(x,y)->0xFF707070);
        assertTrue(RaisedCordAtlas.physicalCord(true,TsukaProfile.STANDARD,complete));
        assertTrue(RaisedCordAtlas.physicalCord(true,TsukaProfile.SWIFT,complete));
        assertFalse(RaisedCordAtlas.physicalCord(true,TsukaProfile.STABLE,complete));
        for(var profile:TsukaProfile.values()) {
            assertFalse(RaisedCordAtlas.physicalCord(false,profile,complete));
            assertFalse(RaisedCordAtlas.physicalCord(true,profile,OrdinaryFinishSheet.EMPTY));
        }
    }

    @Test void transparentTexelsOnlyInWeaveSelectTheLegacyDyedProjectionForAnOldPack() {
        var holeInWeave=OrdinaryFinishSheet.decode(128,288,(x,y)->x==113&&y==275 ? 0 : 0xFF707070);
        var holeInMetal=OrdinaryFinishSheet.decode(128,288,(x,y)->x==113&&y==33 ? 0 : 0xFF707070);
        assertFalse(RaisedCordAtlas.physicalCord(true,TsukaProfile.STANDARD,holeInWeave));
        assertTrue(RaisedCordAtlas.physicalCord(true,TsukaProfile.STANDARD,holeInMetal));
    }
}
