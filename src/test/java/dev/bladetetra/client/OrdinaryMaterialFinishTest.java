package dev.bladetetra.client;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.HashSet;
import java.util.Set;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import dev.bladetetra.visual.MaterialAppearance;
import static org.junit.jupiter.api.Assertions.*;
import static dev.bladetetra.client.MaterialTextureStyleEngine.*;

class OrdinaryMaterialFinishTest {
    private static final int BASE = 0x746E78;
    private static final Palette NEUTRAL = new Palette(0x242328,0x747077,0xDDDEE0);

    static OrdinaryFinishSheet realSheet() throws IOException {
        try (var stream = OrdinaryMaterialFinishTest.class.getResourceAsStream(
                "/assets/blade_tetra/textures/material/ordinary_finish_index.png")) {
            assertNotNull(stream);
            BufferedImage png = ImageIO.read(stream);
            // Indexed value sheet is grayscale, so RGBA/ABGR are identical. Read the raw gray samples,
            // not ColorSpace-converted ARGB: this is value data, not a display-profiled illustration.
            var raster = png.getRaster();
            return OrdinaryFinishSheet.decode(png.getWidth(),png.getHeight(), (x,y) -> {
                int value = raster.getSample(x,y,0);
                return 0xFF000000 | value*0x010101;
            });
        }
    }

    @Test void assetHasDistinctReadableToneStudiesInsteadOfFlatTintSwatches() throws Exception {
        var sheet = realSheet(); assertNotSame(OrdinaryFinishSheet.EMPTY,sheet);
        Set<String> shapes = new HashSet<>();
        for (var tile : OrdinaryFinishSheet.Tile.values()) {
            StringBuilder shape = new StringBuilder(); Set<Integer> tones = new HashSet<>();
            for(int y=0;y<16;y++) for(int x=0;x<48;x++) {
                int n = sheet.tone(tile,(x+.5F)/48,(y+.5F)/16); tones.add(n); shape.append(n);
            }
            assertTrue(tones.size()>=4,tile.toString());
            assertTrue(shapes.add(shape.toString()),tile.toString());
            assertEquals(sheet.tone(tile,0,1),sheet.tone(tile,-10,9));
        }
    }

    @Test void cleanGemFinishIsOnlyForStockOrdinaryGemBladeFaces() {
        for (String gem : new String[] {"diamond", "emerald", "amethyst", "pristine_amethyst"}) {
            assertTrue(OrdinaryMaterialFinish.usesCleanGemBlade(true, gem, gem));
            assertTrue(OrdinaryMaterialFinish.usesCleanGemBlade(true, gem, "tetra:gem/" + gem));
            assertFalse(OrdinaryMaterialFinish.usesCleanGemBlade(false, gem, "tetra:gem/" + gem));
            assertFalse(OrdinaryMaterialFinish.usesCleanGemBlade(true, gem, "addon:gem/" + gem));
        }
        for (String other : new String[] {"iron", "refined_obsidian", "dragonsteel_ice", "infinity"}) {
            assertFalse(OrdinaryMaterialFinish.usesCleanGemBlade(true, other, other));
        }
    }

    @Test void authoredOnlyScopeExplicitlyProtectsNamedSoulFoxAndPotatoArt() {
        assertTrue(OrdinaryMaterialFinish.usesAuthoredMaterialOnly(true, false, false, false));
        assertFalse(OrdinaryMaterialFinish.usesAuthoredMaterialOnly(false, false, false, false));
        assertFalse(OrdinaryMaterialFinish.usesAuthoredMaterialOnly(true, true, false, false));
        assertFalse(OrdinaryMaterialFinish.usesAuthoredMaterialOnly(true, false, true, false));
        assertFalse(OrdinaryMaterialFinish.usesAuthoredMaterialOnly(true, false, false, true));
    }

    @Test void removingLegacyTextureRetainsPaletteWithoutCracksOrTheirLight() {
        for (String material : new String[] {"dragonsteel_fire", "dragonsteel_ice", "dragonsteel_lightning", "infinity"}) {
            var legacy = MaterialStyleCatalog.styleFor(material);
            var authored = legacy.withoutLegacyTexture();
            assertEquals(legacy.palette(), authored.palette());
            assertEquals(legacy.pattern(), authored.pattern());
            assertSame(authored, authored.withoutLegacyTexture());
            int base = legacy.palette().sample(.56f);
            int oldVisible = 0, oldGlow = 0;
            for (int y = 1; y < 31; y++) for (int x = 1; x < 63; x++) {
                if (legacy.sampleBlade(.56f, x, y) != base) oldVisible++;
                if (legacy.emissionAlpha(x, y, x, y, true) > 0) oldGlow++;
                assertEquals(base, authored.sampleBlade(.56f, x, y));
                assertEquals(base, authored.sample(.56f, x, y));
                assertEquals(0, authored.emissionAlpha(x, y, x, y, true));
                assertEquals(0, authored.emissionAlpha(x, y, x, y, false));
            }
            assertTrue(oldVisible > 0, material);
            assertTrue(oldGlow > 0, material);
        }
    }

    @Test void invalidOrTransparentOverridesPreserveExactLegacyPixel() {
        assertSame(OrdinaryFinishSheet.EMPTY,OrdinaryFinishSheet.decode(128,1,(x,y)->0));
        var transparent=OrdinaryFinishSheet.decode(128,32*OrdinaryFinishSheet.Tile.values().length,(x,y)->0x00222222);
        for (var s : new OrdinaryFinishSheet[]{OrdinaryFinishSheet.EMPTY,transparent}) {
            var finish = OrdinaryMaterialFinish.forPart(s,"iron",new MaterialStyle(NEUTRAL,SurfacePattern.FORGED_METAL,4),true);
            assertEquals(BASE,finish.blade(BASE,8,12));assertEquals(BASE,finish.guard(BASE,54,61));
            assertEquals(BASE,finish.saya(BASE,32,45));assertEquals(BASE,finish.braid(BASE,.1F,.3F));
        }
    }

    @Test void resolvesTheExistingMaterialFamiliesAndPreservesAddonPigment() throws Exception {
        var sheet=realSheet();
        for(var p:SurfacePattern.values()) assertNotNull(OrdinaryMaterialFinish.family(p,"example:ore"));
        assertNotEquals(OrdinaryMaterialFinish.family(SurfacePattern.WOOD,"oak"),
                OrdinaryMaterialFinish.family(SurfacePattern.WOOD,"crimson"));
        var provider = new MaterialStyle(new Palette(0x164422,0x408950,0x8CDEA2),SurfacePattern.TOXIC,13);
        int old=0x55BA48;
        var f=OrdinaryMaterialFinish.forPart(sheet,"example:ore",provider,true);
        for(int y=1;y<31;y+=3) for(int x=1;x<63;x+=3) {
            int out=f.blade(old,x,y);
            assertTrue(((out>>8)&255)>((out>>16)&255)+40);
            for(int shift:new int[]{0,8,16}) assertTrue(Math.abs(((out>>shift)&255)-((old>>shift)&255))<=46);
        }
    }

    @Test void materialIdentitiesAreLegibleInTwoReadDirectionsAndMetalBrightnessIsOrdered() throws Exception {
        var s=realSheet();
        var iron=OrdinaryMaterialFinish.forPart(s,"iron",MaterialStyleCatalog.styleFor("iron"),true);
        var nether=OrdinaryMaterialFinish.forPart(s,"netherite",MaterialStyleCatalog.styleFor("netherite"),true);
        var birch=OrdinaryMaterialFinish.forPart(s,"birch",MaterialStyleCatalog.styleFor("birch"),true);
        var crimson=OrdinaryMaterialFinish.forPart(s,"crimson",MaterialStyleCatalog.styleFor("crimson"),true);
        int separated=0;int changed=0;
        for(int x=0;x<24;x++)for(int y=0;y<8;y++){
            float t=(x+.5F)/24,u=(y+.5F)/8;
            int a=iron.blade(BASE,1+62*t,1+30*u),b=nether.blade(BASE,1+62*t,1+30*u);
            if(((a>>8)&255)>((b>>8)&255)+45) separated++;
            if(birch.saya(BASE,1+t*62,35+u*20)!=crimson.saya(BASE,1+t*62,35+u*20)) changed++;
        }
        assertTrue(separated>165);assertEquals(24*8,changed);
    }

    @Test void inheritedFoxAndPotatoIdentityAreUntouchedAndBraidDoesNotPaintTheRaySkinOrCollars() throws Exception {
        var s=realSheet(); var wrap=new MaterialStyle(NEUTRAL,SurfacePattern.WOOD,8);
        assertSame(OrdinaryMaterialFinish.NONE, OrdinaryMaterialFinish.forPart(s,"iron",wrap,false));
        assertSame(OrdinaryMaterialFinish.NONE, OrdinaryMaterialFinish.forPart(s,"potato",wrap,true));
        var detail=OrdinaryMaterialFinish.forPart(s,"oak",wrap,true);
        int changed=0;
        for(int x=2;x<47;x++) for(int y=59;y<81;y++) {
            var profile=MaterialAppearance.TsukaProfile.STANDARD;
            int base=MaterialTextureComponentPainter.applyTsukaProfile(wrap,wrap,.5F,x,y,x*2,y*2,profile,null);
            int got=MaterialTextureComponentPainter.applyTsukaProfile(wrap,wrap,.5F,x,y,x*2,y*2,profile,null,detail);
            float l=MaterialTextureComponentPainter.positiveModulo(x-2.4F,7.6F);
            boolean protectedPixel=Math.min(x-1,47-x)<2.15F
                    || Math.abs(l-3.8F)/2.05F+Math.abs(y-70)/5.5F<=1;
            if(protectedPixel) assertEquals(base,got);
            if(base!=got)changed++;
        }
        assertTrue(changed>120);
    }
}
