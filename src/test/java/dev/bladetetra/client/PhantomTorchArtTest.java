package dev.bladetetra.client;

import dev.bladetetra.combat.PhantomTorch;
import mods.flammpfeil.slashblade.client.renderer.model.obj.WavefrontObject;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class PhantomTorchArtTest {
    @Test void nativeSsPassHasWoodFacingBackwardAndEmbersAtTheNose() throws Exception {
        String root = "src/main/resources/assets/" + PhantomTorch.MODEL.replace(':','/');
        try (var in = Files.newInputStream(Path.of(root + ".obj"))) {
            var model = new WavefrontObject("phantom_torch",in);
            var block = ImageIO.read(Path.of(root + ".png").toFile());
            assertEquals(1,model.groupObjects.size());
            var ss = model.groupObjects.get(0);
            assertEquals("ss",ss.name);
            assertTrue(ss.faces.size() > 12 && ss.faces.size() <= 64);
            float lo=1e4f,hi=-1e4f; boolean bright=false,wood=false;
            for (var face : ss.faces) for (int i = 0; i < face.vertices.length; i++) {
                var v=face.vertices[i]; var uv=face.textureCoordinates[i];
                lo=Math.min(lo,v.z); hi=Math.max(hi,v.z);
                int c=block.getRGB((int)(uv.u*block.getWidth()), (int)(uv.v*block.getHeight()));
                assertEquals(255,c>>>24);
                int r=c>>16&255,g=c>>8&255,b=c&255;
                if(v.z>=42 && r>215 && g>160 && g>b) bright=true;
                if(v.z<0 && r>g && g>b && r<220) wood=true;
            }
            assertEquals(.75F,(hi-lo)*.0075F,.0001F);
            assertTrue(bright); assertTrue(wood);
        }
    }
    @Test void particlesFollowTheNativeHeadNotAnAssumedMinecraftArrowAxis() {
        var south=PhantomTorchEmbers.headOffset(0,0,false,0);
        assertEquals(.3375,south.z,1e-5);
        var east=PhantomTorchEmbers.headOffset(90,0,false,0);
        assertEquals(.3375,east.x,1e-5);
        var up=PhantomTorchEmbers.headOffset(0,90,false,0);
        assertEquals(.3375,up.y,1e-5);
        var stuck=PhantomTorchEmbers.headOffset(0,0,true,90);
        assertEquals(-.4125,stuck.x,1e-5);
    }
}
