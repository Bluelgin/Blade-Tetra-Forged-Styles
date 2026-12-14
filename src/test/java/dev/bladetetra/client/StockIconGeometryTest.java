package dev.bladetetra.client;

import com.google.gson.JsonParser;
import dev.bladetetra.client.LegacyModelPartRenderer.Part;
import dev.bladetetra.client.LegacySourceMesh.Component;
import dev.bladetetra.forging.LegacyCalibrationProfile;
import dev.bladetetra.forging.LegacyModelAdapter;
import dev.bladetetra.visual.MaterialAppearance.TsubaProfile;
import mods.flammpfeil.slashblade.client.renderer.model.obj.Face;
import mods.flammpfeil.slashblade.client.renderer.model.obj.WavefrontObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

import static dev.bladetetra.client.LegacyModelPartRenderer.faces;
import static dev.bladetetra.client.LegacyModelPartRenderer.modularFaces;
import static org.junit.jupiter.api.Assertions.*;

class StockIconGeometryTest {
    private static final String STOCK = "/assets/blade_tetra/model/modular/alpha9/";
    private static final String KATANA = STOCK + "katana_basic_simple_stable.obj";

    @AfterEach
    void clear() {
        NamedBladeRenderPlan.clear();
        LegacyRenderSources.clear();
        InventoryBladeModel.clear();
    }

    @Test
    void everyAuthoredHostKeepsItsCapsShardsAndBrokenSocket() throws Exception {
        var source = source(model("/assets/slashblade/model/named/yamato.obj"), LegacyModelRules.AUTOMATIC);
        for (String shape : List.of("katana", "nodachi", "orthodox", "wakizashi"))
            for (String shell : List.of("basic", "quickdraw", "spirit"))
                for (String guard : List.of("guard", "light", "simple"))
                    for (String grip : List.of("stable", "swift", "wrapped")) {
                        var name = String.join("_", shape, shell, guard, grip);
                        var raw = model(STOCK + name + ".obj");
                        var profile = switch (guard) {
                            case "guard" -> TsubaProfile.KAKU;
                            case "light" -> TsubaProfile.MOKKO;
                            default -> TsubaProfile.MARU;
                        };
                        var icon = OrdinaryBladeModelView.forAssembly(raw, "item_blade", profile,
                                AwakenedWeaponArt.Theme.NONE, true);
                        assertNotSame(raw, icon, name);
                        checkParts(raw, name);
                        checkParts(icon, name);
                        checkSocket(source, icon, name);
                        // Do not retain 108 full Wavefront assemblies in the test JVM.
                        NamedBladeRenderPlan.clear();
                        InventoryBladeModel.clear();
                    }
    }

    private static void checkParts(WavefrontObject model, String name) {
        var full = faces(model, "item_blade");
        int boundary = full.size() - faces(model, "item_bladens").size();
        assertEquals(faces(model, "sheath").size(), boundary, name);
        var sheath = modularFaces(model, "item_blade", Part.SAYA);
        assertEquals(full.subList(0, boundary), sheath, name);
        assertTrue(sheath.stream().anyMatch(StockIconGeometryTest::metal), name);
        var caps = new HashSet<>(sheath);
        for (Part part : List.of(Part.HILT, Part.TSUBA)) {
            var selected = modularFaces(model, "item_blade", part);
            assertEquals(modularFaces(model, "item_bladens", part).size(), selected.size(), name);
            assertTrue(selected.stream().noneMatch(caps::contains), name);
            assertTrue(selected.stream().anyMatch(StockIconGeometryTest::metal), name);
        }
        var steel = modularFaces(model, "item_damaged", Part.BLADE);
        var root = StockIconGeometry.damagedRoot(model, steel);
        assertEquals(modularFaces(model, "blade_damaged", Part.BLADE).size(), root.size(), name);
        assertTrue(root.size() < steel.size(), name);
        assertEquals(faces(model, "item_damaged").stream()
                .filter(f -> InventoryGuardGeometry.inside(f, 0, 0, 64, 32)).toList(), steel, name);
    }

    private static void checkSocket(LegacyRenderSources.Source source, WavefrontObject icon, String name) {
        var hilt = NamedBladeRenderPlan.mounted(source, Component.HILT, icon, "item_damaged");
        var blade = NamedBladeRenderPlan.mounted(source, Component.BLADE, icon, "item_damaged");
        assertNotNull(hilt, name);
        assertNotNull(blade, name);
        assertEquals(NamedBladeRenderPlan.mounted(source, Component.HILT, icon, "item_bladens")
                .views().triangles(), hilt.views().triangles(), name);
        var mount = blade.mount();
        var socket = mount.target().origin();
        assertEquals(0, socket.distance(hilt.mount().target().origin()), .001F, name);
        // A shared pivot in mid-air would still leave the ordinary grip behind.
        assertTrue(modularFaces(icon, "item_damaged", Part.TSUBA).stream()
                .flatMap(f -> java.util.Arrays.stream(f.vertices))
                .anyMatch(v -> socket.distance(v.x, v.y, v.z) < 3), name);
        var root = StockIconGeometry.damagedRoot(icon, modularFaces(icon, "item_damaged", Part.BLADE));
        var damage = LegacyRenderSources.geometry(source, Component.BLADE, "item_damaged").reference();
        assertEquals(mount.target().span(root).length(),
                mount.source().span(damage).length() * mount.scale(), .001F, name);
    }

    @Test
    void unmarkedAndInconsistentGroupsKeepTheOriginalFallback() throws Exception {
        try (var in = getClass().getResourceAsStream(KATANA)) {
            assertNotNull(in);
            var obj = new String(in.readAllBytes(), StandardCharsets.UTF_8)
                    .replace("g " + OrdinaryBladeModelView.AUTHORED_MARKER, "")
                    .replace("g " + RaisedCordAtlas.MARKER, "");
            var pack = new WavefrontObject("unmarked", new ByteArrayInputStream(obj.getBytes(StandardCharsets.UTF_8)));
            assertEquals(faces(pack, "item_blade").stream()
                    .filter(f -> InventoryGuardGeometry.inside(f, 0, 32, 64, 56)).toList(),
                    modularFaces(pack, "item_blade", Part.SAYA));
            var blade = modularFaces(pack, "item_damaged", Part.BLADE);
            assertSame(blade, StockIconGeometry.damagedRoot(pack, blade));
        }
        var host = model(KATANA);
        var icon = new ArrayList<>(faces(host, "item_blade"));
        Collections.swap(icon, icon.size() - 1, icon.size() - 2);
        assertEquals(0, StockIconGeometry.sheathBoundary(host, icon), "different sword, same count");
        var blade = new ArrayList<>(modularFaces(host, "item_damaged", Part.BLADE));
        blade.set(blade.size() - 1, blade.get(0));
        assertSame(blade, StockIconGeometry.damagedRoot(host, blade), "root connected to another fragment");
    }

    @Test
    void fullLengthDamagedGroupCanFitAtTheMinimumButOversizedProvidersStillFail() throws Exception {
        var target = model(KATANA);
        var provider = new WavefrontObject("long_damage", new ByteArrayInputStream("""
                o edge
                v -255 0 0
                v 0 0 0
                v 0 8 0
                f 1 2 3
                """.getBytes(StandardCharsets.UTF_8)));
        for (int units : List.of(1, 2)) {
            var rules = new LegacyModelRules(JsonParser.parseString("""
                    {"blade_groups":["edge"],"blade_damaged_blade_groups":["edge"],"unit_scale":%d}
                    """.formatted(units)).getAsJsonObject(), LegacyModelAdapter.STANDARD);
            var mounted = NamedBladeRenderPlan.mounted(source(provider, rules), Component.BLADE, target, "item_damaged");
            if (units == 1) {
                assertNotNull(mounted);
                assertEquals(.25F, mounted.mount().scale(), .0001F);
            } else assertNull(mounted);
        }
    }

    private static boolean metal(Face face) {
        return InventoryGuardGeometry.inside(face, 80, 58, 96, 82);
    }

    private static LegacyRenderSources.Source source(WavefrontObject obj, LegacyModelRules rules) {
        return new LegacyRenderSources.Source(new LegacySourceMesh(obj, rules, LegacyCalibrationProfile.DEFAULT),
                LegacyRenderSources.triangleCount(obj), "", null);
    }

    private static WavefrontObject model(String path) throws Exception {
        try (var in = StockIconGeometryTest.class.getResourceAsStream(path)) {
            assertNotNull(in, path);
            return new WavefrontObject(path, in);
        }
    }
}
