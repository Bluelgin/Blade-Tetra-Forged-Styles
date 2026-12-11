package dev.bladetetra.client;

import com.mojang.blaze3d.platform.NativeImage;
import dev.bladetetra.visual.MaterialAppearance.TsubaProfile;
import java.awt.Color;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Objects;
import mods.flammpfeil.slashblade.client.renderer.model.obj.WavefrontObject;
import org.junit.jupiter.api.Test;
import static dev.bladetetra.client.MaterialTextureStyleEngine.Palette;
import static org.junit.jupiter.api.Assertions.*;

class ModularPolishMaterialTest {
    private static final int DARK=0x3F2B20, PALE=0xC5A86C;
    private static final Palette IRON=new Palette(0x52636D,0xAEBCC4,0xEEF4F3);

    @Test void opposingNaturalValuesButNeverForceAnyExplicitDyeToTheOppositePigment() {
        for (float across:new float[]{.05F,.37F,.74F,.95F}) for (int fibre=0;fibre<9;fibre++) {
            int a=RaisedCordAtlas.pigment(DARK,-1,across,fibre), b=RaisedCordAtlas.pigment(PALE,-1,across,fibre);
            assertTrue(RaisedCordAtlas.luma(a)>=RaisedCordAtlas.luma(DARK)+42);
            assertTrue(RaisedCordAtlas.luma(b)<=RaisedCordAtlas.luma(PALE)-39);
            // A wood's warm hue is revealed on dark wood, not replaced by a universal ivory/silver.
            assertTrue((a>>16&255)>(a>>8&255) && (a>>8&255)>(a&255));
            for (int dye:new int[]{0x17181C,0xF9F9F9,0xB02F26,0x169C9C,0x5B36B1}) {
                int dark=RaisedCordAtlas.pigment(DARK,dye,across,fibre), pale=RaisedCordAtlas.pigment(PALE,dye,across,fibre);
                assertEquals(dark,pale);
                if (dye==0x17181C) assertTrue(RaisedCordAtlas.luma(dark)<32);
                if (dye==0xF9F9F9) assertTrue(RaisedCordAtlas.luma(dark)>158);
                if (dye==0xB02F26||dye==0x169C9C||dye==0x5B36B1) {
                    float h=hue(dye),h2=hue(dark);
                    assertTrue(Math.min(Math.abs(h-h2),1-Math.abs(h-h2))<.012);
                }
            }
        }
    }
    private static float hue(int rgb) {
        return Color.RGBtoHSB(rgb>>16&255,rgb>>8&255,rgb&255,null)[0];
    }

    @Test void mirrorIsPixelExactForTransparentTranslucentAndSolidPaintAndCannotTouchTheOriginal() {
        for (int n:new int[]{128,256,512}) try (var img=new NativeImage(n,n,true)) {
            for (int y=0;y<n;y++) for (int x=0;x<n;x++) img.setPixelRGBA(x,y,pattern(x,y));
            RaisedCordAtlas.copyLegacy(img);
            int affected=0;
            for (int y=0;y<n;y++) for (int x=0;x<n;x++) {
                boolean cord=RaisedCordAtlas.contains((x+.5F)*128/n,(y+.5F)*128/n);
                int expected=pattern(x,y-(cord?28*n/128:0));
                assertEquals(expected,img.getPixelRGBA(x,y));
                if(cord) affected++;
            }
            assertEquals(46*22*(n/128)*(n/128),affected);
        }
    }

    @Test void bothShippedFallbackTemplatesContainStrictlyReversibleOldUvIncludingAlpha() throws Exception {
        for (String name:new String[]{"standard.png","standard_256.png"}) {
            try (var in=Objects.requireNonNull(getClass().getResourceAsStream("/assets/blade_tetra/model/modular/"+name));
                 var img=NativeImage.read(in)) {
                assertTrue(RaisedCordAtlas.supportsTemplate(img),name);
                int n=img.getHeight(), k=n/128;
                for(int y=87*k;y<109*k;y++)for(int x=k;x<47*k;x++) {
                    assertEquals(img.getPixelRGBA(x,y-28*k),img.getPixelRGBA(x,y));
                    img.setPixelRGBA(x,y,0);
                }
                assertFalse(RaisedCordAtlas.supportsTemplate(img),"old/overridden template");
            }
        }
    }

    @Test void onlyAnEmptyV2GroupClaimsTheNewUvContract() {
        String src="v 0 0 0\nv 1 0 0\nv 0 1 0\nvt 0 0\ng blade\nf 1/1 2/1 3/1\ng bt_ordinary_assembly_v1\n";
        assertFalse(RaisedCordAtlas.supportsModel(model(src)));
        assertTrue(RaisedCordAtlas.supportsModel(model(src+"g "+RaisedCordAtlas.MARKER+"\n")));
        assertFalse(RaisedCordAtlas.supportsModel(model(src+"g "+RaisedCordAtlas.MARKER+"\nf 1/1 2/1 3/1\n")));
    }
    private static WavefrontObject model(String obj) {
        return new WavefrontObject("cord_contract",new ByteArrayInputStream(obj.getBytes(StandardCharsets.UTF_8)));
    }

    @Test void sameIronGetsTwoOpposedWingCutsAndFourSteppedCornersRatherThanAnotherTurnedRing() {
        int b=0x81929D;
        // Two real wing notches, facing 180 degrees apart, but not four symmetric clock ticks.
        for(int s:new int[]{-1,1}) {
            int cut=ink(b,TsubaProfile.MOKKO,s*(-.54F),s*(-.53F)),
                    open=ink(b,TsubaProfile.MOKKO,s*(.54F),s*(-.53F));
            assertTrue(RaisedCordAtlas.luma(cut)+20<RaisedCordAtlas.luma(open));
        }
        for(int a:new int[]{-1,1}) for(int c:new int[]{-1,1}) {
            int step=ink(b,TsubaProfile.KAKU,a*.54F,c*.80F), deck=ink(b,TsubaProfile.KAKU,a*.21F,c*.67F);
            assertTrue(RaisedCordAtlas.luma(step)+20<RaisedCordAtlas.luma(deck));
        }
        // On this free radial interval the classic MARU engraving has a sharp circular trough.
        // The same coordinates on the two other faces are unengraved metal and must not retain that trough.
        float angle=-.12F;
        double[] std=new double[3], wing=std.clone(), armour=std.clone();
        float[] radii={.65F,.79F,.85F};
        for(int i=0;i<radii.length;i++) {
            double r=radii[i]*ForgedGuardModel.outline(TsubaProfile.MARU,angle);
            float x=(float)(64+11.4*r*Math.cos(angle)), y=(float)(70+11.4*r*Math.sin(angle));
            std[i]=RaisedCordAtlas.luma(ForgedGuardPainter.color(b,IRON,x,y,TsubaProfile.MARU));
            wing[i]=RaisedCordAtlas.luma(OrdinaryGuardInlay.color(b,IRON,x,y,TsubaProfile.MOKKO));
            armour[i]=RaisedCordAtlas.luma(OrdinaryGuardInlay.color(b,IRON,x,y,TsubaProfile.KAKU));
        }
        assertTrue(span(std)>12,Arrays.toString(std));
        assertTrue(span(wing)<5,Arrays.toString(wing));
        assertTrue(span(armour)<5,Arrays.toString(armour));
    }
    private static double span(double[] x) {return Arrays.stream(x).max().orElseThrow()-Arrays.stream(x).min().orElseThrow();}
    private static int ink(int b,TsubaProfile p,float u,float v) {
        float k=p==TsubaProfile.KAKU?9.55F:10.4F;
        return OrdinaryGuardInlay.color(b,IRON,64+k*u,70+k*v,p);
    }
    private static int pattern(int x,int y) {return ((x+y)%5==0?0:(37*x+13*y)&255)<<24 | (0x21903A+x*811+y*53)&0xFFFFFF;}
}
