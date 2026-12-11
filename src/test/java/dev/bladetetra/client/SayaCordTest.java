package dev.bladetetra.client;

import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class SayaCordTest {
    @Test void everyOrdinaryShapeLoadsWithFixedAndLooseVertices() throws Exception {
        for (String form : new String[] {"katana", "orthodox", "nodachi", "wakizashi"}) {
            for (String variant : new String[] {"basic", "quickdraw", "spirit"}) {
                String name = form + "_" + variant;
                String path = "/assets/blade_tetra/saya_cords/" + name + ".cord";
                var stream = getClass().getResourceAsStream(path);
                assertNotNull(stream, path);
                try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                    var mesh = SayaCordMesh.read(reader);
                    assertTrue(mesh.points().stream().anyMatch(v -> v.lane() == 0 && v.weight() == 0), name);
                    assertTrue(mesh.points().stream().anyMatch(v -> v.lane() == 2 && v.weight() > .7), name);
                    assertTrue(mesh.faces().size() < 1800, name);
                }
            }
        }
    }

    @Test void rejectsMalformedGeometryWithoutDrawingTheWholeSwordAgain() {
        assertThrows(java.io.IOException.class,
                () -> SayaCordMesh.read(new StringReader("SAYACORD1\np 0 0 0\nv 0 0 NaN 1 3\n")));
        assertThrows(java.io.IOException.class,
                () -> SayaCordMesh.read(new StringReader("SAYACORD1\np 0 0 0\nv 0 0 0 .75 0\n")));
    }

    @Test void yawWrapStopsAndChangingStacksResets() {
        var motion = new SayaCordMotion();
        Object owner = new Object(), sword = new Object();
        long now = 1_000_000_000L;
        motion.sample(owner, sword, 1, 179, now);
        motion.sample(owner, sword, 1, -179, now += 17_000_000);
        assertTrue(motion.angle(2) < 0);
        assertEquals(0, motion.angle(0));
        for (int i = 0; i < 120; i++) motion.sample(owner, sword, 1, -179, now += 17_000_000);
        assertEquals(0, motion.angle(2));
        motion.sample(owner, sword, 1, -158, now += 17_000_000);
        assertTrue(motion.angle(2) < 0);
        motion.sample(owner, new Object(), 1, -157, now += 17_000_000);
        assertEquals(0, motion.angle(2));
    }

    @Test void exactMeshKeyAndReadableThreadContrast() {
        assertEquals("nodachi_spirit", SayaCordRender.key("model/modular/alpha9/nodachi_spirit_light_wrapped.obj"));
        assertNull(SayaCordRender.key("model/revelation/aeglos/aeglos.obj"));
        assertNull(SayaCordRender.key("model/modular/alpha9/custom_spirit_light_wrapped.obj"));
        assertTrue((SayaCordRender.colors(0x905c39)[1] >> 16) > 0x90);
        assertTrue((SayaCordRender.colors(0xe9dfbf)[1] >> 16) < 0xe9);
    }
}
