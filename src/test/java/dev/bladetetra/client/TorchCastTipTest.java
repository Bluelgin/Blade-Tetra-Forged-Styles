package dev.bladetetra.client;

import mods.flammpfeil.slashblade.client.renderer.model.obj.WavefrontObject;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TorchCastTipTest {
    private static final Path MODELS = Path.of("src/main/resources/assets/blade_tetra/model/modular/alpha9");
    private static ResourceLocation id(String namespace, String file) {
        return ResourceLocation.fromNamespaceAndPath(namespace, "model/modular/alpha9/"+file);
    }

    @Test void drawsOnlyIntactStockPassesAndUsesTheExactModelNamespace() throws Exception {
        for (var pass : List.of("blade","item_blade","item_bladens")) {
            assertTrue(TorchCastTip.pass(pass,true,true,true));
            assertFalse(TorchCastTip.pass(pass,false,true,true)); // foreign model / unmarked resource pack
            assertFalse(TorchCastTip.pass(pass,true,false,true)); // named, fish, Revelation
            assertFalse(TorchCastTip.pass(pass,true,true,false)); // awakened or fox
        }
        for (var pass : List.of("sheath","blade_luminous","item_blade_luminous","blade_damaged",
                "blade_fragment","item_damaged","base","effect"))
            assertFalse(TorchCastTip.pass(pass,true,true,true),pass);
        try (var paths = Files.list(MODELS)) {
            var bodies = paths.filter(p -> p.toString().endsWith(".obj")).toList();
            assertEquals(108,bodies.size());
            for (var body : bodies) assertTrue(TorchCastTip.compatible(id("blade_tetra",body.getFileName().toString())));
        }
        assertFalse(TorchCastTip.compatible(id("other","katana_basic_simple_wrapped.obj")));
        assertFalse(TorchCastTip.compatible(id("blade_tetra","katana_custom_simple_wrapped.obj")));
        assertFalse(TorchCastTip.compatible(ResourceLocation.fromNamespaceAndPath("blade_tetra","model/revelation/aeglos.obj")));
    }

    @Test void realBladeAndGuiMeshesHaveAClosedSquareTorchAndTwoFullTwineLoops() throws Exception {
        for (var form : List.of("katana","orthodox","nodachi","wakizashi")) {
            Path path = MODELS.resolve(form+"_basic_simple_wrapped.obj");
            WavefrontObject raw;
            try (var in = Files.newInputStream(path)) { raw = new WavefrontObject(form,in); }
            for (var group : List.of("blade","item_blade","item_bladens")) {
                var quads=TorchCastTip.build(raw,group);
                assertEquals(26,quads.size(),form+'/'+group);
                assertEquals(16,quads.stream().filter(TorchCastTip.Quad::cord).count());
                assertEquals(2,quads.stream().filter(TorchCastTip.Quad::cord).map(TorchCastTip.Quad::rgb).distinct().count());
                assertEquals(5,quads.stream().filter(TorchCastTip.Quad::ember).count()); // cap + four head sides
                assertTrue(quads.stream().allMatch(q->Math.abs(q.normal().dot(q.normal())-1)<.0001));
                var back=quads.get(8); var top=quads.get(9); var towardsFlame=top.a().sub(back.d());
                assertTrue(top.normal().dot(towardsFlame)>35,form+'/'+group);
                assertTrue(back.normal().dot(towardsFlame)<-35);
                // Both colours of string reach around the steel, from the reverse face beyond the front of the wood.
                for (var color : List.of(0x88643D,0xB89764)) {
                    var corners=quads.stream().filter(q->q.rgb()==color).flatMap(q->List.of(q.a(),q.b(),q.c(),q.d()).stream()).toList();
                    assertTrue(corners.stream().mapToDouble(TorchCastTip.P::z).min().orElseThrow()<back.a().z());
                    assertTrue(corners.stream().mapToDouble(TorchCastTip.P::z).max().orElseThrow()>back.b().z());
                }
            }
            assertTrue(TorchCastTip.build(raw,"blade_fragment").isEmpty());
            assertEquals(TorchCastTip.build(raw,"item_blade"),TorchCastTip.build(raw,"item_bladens"));
        }
    }
}
