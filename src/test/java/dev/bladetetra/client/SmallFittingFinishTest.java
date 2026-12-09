package dev.bladetetra.client;

import dev.bladetetra.visual.FittingProfiles;
import dev.bladetetra.visual.FittingProfiles.Habaki;
import dev.bladetetra.visual.FittingProfiles.Kashira;
import org.junit.jupiter.api.Test;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class SmallFittingFinishTest {
    private static final int BASE=0x927458, SHADOW=0x483E3C, LIGHT=0xF1D5A3;
    private static final Path ART=Path.of("src/main/resources/assets/blade_tetra");

    @Test void sameMaterialDifferentFittingModulesGetIndependentCacheKeys() {
        var keys=new HashSet<String>();
        for (String h:new String[]{"basic_habaki","precision_habaki","reinforced_habaki"})
            for (String k:new String[]{"simple_kashira","light_kashira","heavy_kashira","socket_kashira"})
                assertTrue(keys.add(FittingProfiles.fromModules("slashblade/"+h,"slashblade/"+k).key()));
        assertEquals(FittingProfiles.DEFAULT,FittingProfiles.fromModules("provider/missing",""));
        assertEquals(FittingProfiles.DEFAULT,FittingProfiles.fromModules("slashblade/basic_habaki","slashblade/simple_kashira"));
    }

    @Test void metalCrownFootAndReadableLargeFacetsRemainDifferentOnOneMaterial() {
        Set<Long> collars=new HashSet<>(), caps=new HashSet<>();
        for (Habaki profile:Habaki.values()) {
            long signature=0;
            for(int x=0;x<32;x++)for(int y=0;y<48;y++) signature=31*signature+SmallFittingFinish.collar(
                    BASE,SHADOW,LIGHT,profile,(x+.5F)/32,(y+.5F)/48);
            assertTrue(collars.add(signature));
        }
        for (Kashira profile:Kashira.values()) {
            long signature=0;
            for(int x=87;x<94;x++)for(int y=118;y<162;y++) signature=31*signature+SmallFittingFinish.kashira(
                    BASE,SHADOW,LIGHT,profile,(x+.5F)/2,(y+.5F)/2);
            assertTrue(caps.add(signature));
            assertEquals(BASE,SmallFittingFinish.kashira(BASE,SHADOW,LIGHT,profile,33,69));
            assertEquals(BASE,SmallFittingFinish.kashira(BASE,SHADOW,LIGHT,profile,45,40));
            assertEquals(SmallFittingFinish.kashira(BASE,SHADOW,LIGHT,Kashira.SIMPLE,2,70),
                    SmallFittingFinish.kashira(BASE,SHADOW,LIGHT,profile,2,70));
        }
        assertNotEquals(SmallFittingFinish.band(BASE,SHADOW,LIGHT,Habaki.REINFORCED,4.25F,43),
                SmallFittingFinish.band(BASE,SHADOW,LIGHT,Habaki.REINFORCED,4.75F,43));
    }

    @Test void recessedChannelIsDirectionalAndNeverRepaintsTheEdgeOrPoint() {
        for(int x=8;x<=56;x++) {
            for(float y:new float[]{2F,18F,23F,29F}) {
                assertEquals(BASE,SmallFittingFinish.wide(BASE,LIGHT,0x75948C,x,y));
                assertEquals(BASE,SmallFittingFinish.twin(BASE,LIGHT,0x75948C,x,y));
            }
        }
        for(float x:new float[]{2F,7F,57F,62F}) {
            assertEquals(BASE,SmallFittingFinish.wide(BASE,LIGHT,0x75948C,x,10));
            assertEquals(BASE,SmallFittingFinish.twin(BASE,LIGHT,0x75948C,x,8.6F));
        }
        assertTrue(luma(SmallFittingFinish.wide(BASE,LIGHT,0x75948C,30,13))>
                luma(SmallFittingFinish.wide(BASE,LIGHT,0x75948C,30,8))+36);
        assertNotEquals(SmallFittingFinish.wide(BASE,LIGHT,0x75948C,30,10),
                SmallFittingFinish.wide(BASE,LIGHT,0xBB4090,30,10));
        assertTrue(luma(SmallFittingFinish.twin(BASE,LIGHT,0x75948C,30,10.4F))>
                luma(SmallFittingFinish.twin(BASE,LIGHT,0x75948C,30,8.5F)));
    }

    @Test void wideDarkCenterAndTwinSteelLandSurviveCoarseVerticalSampling() {
        int wide = 0, twin = 0;
        for (float y : new float[]{9.8F, 10.3F, 10.8F, 11.3F}) {
            wide += luma(SmallFittingFinish.wide(BASE, LIGHT, 0x75948C, 30, y));
            twin += luma(SmallFittingFinish.twin(BASE, LIGHT, 0x75948C, 30, y));
        }
        assertTrue((twin - wide) / 4 >= 38, "a full pixel band should distinguish the steel land");
    }

    @Test void sevenAuthoredCanvasesAndBannerDyesKeepInkWhileBothMetalBandsStaySeparate() throws Exception {
        BufferedImage template=ImageIO.read(ART.resolve("model/modular/standard_256.png").toFile());
        boolean inBand=false; int bands=0,paint=0;
        for(int x=2;x<126;x++) {
            int p=template.getRGB(x,90); boolean band=SmallFittingFinish.sayaBand(p>>16&255,p>>8&255);
            if(!inBand && band) bands++;
            if(!band && (p>>>24)>0) paint++;
            inBand=band;
        }
        assertEquals(2,bands); assertTrue(paint>100);
        for(String id:new String[]{"black_gold","vermilion_cloud","seigaiha","sakura","purple_lightning","akatsuki","kyouka"}) {
            BufferedImage source=ImageIO.read(ART.resolve("textures/saya_skins/"+id+".png").toFile());
            assertEquals(128,source.getWidth());assertEquals(32,source.getHeight());
            for(int x=0;x<128;x+=4)for(int y=0;y<32;y+=4) {
                int ink=source.getRGB(x,y)&0xffffff;
                assertTrue(maxChannelDelta(ink,SmallFittingFinish.protectInk(ink,0xffffff-ink))<=16);
            }
        }
        for(int dye:new int[]{0x1D1D21,0xB02E26,0x3AB3DA,0xF9FFFE})
            assertTrue(maxChannelDelta(dye,SmallFittingFinish.protectInk(dye,0xDAAF38))<=16);
    }
    private static int luma(int c){return ((c>>16&255)*30+(c>>8&255)*59+(c&255)*11)/100;}
    private static int maxChannelDelta(int a,int b){int k=0;for(int n:new int[]{0,8,16})k=Math.max(k,Math.abs((a>>n&255)-(b>>n&255)));return k;}
}
