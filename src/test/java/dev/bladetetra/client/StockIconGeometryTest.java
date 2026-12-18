package dev.bladetetra.client;

import com.google.gson.JsonParser;
import dev.bladetetra.client.LegacyModelPartRenderer.Part;
import dev.bladetetra.client.LegacySourceMesh.Component;
import dev.bladetetra.forging.LegacyCalibrationProfile;
import dev.bladetetra.forging.LegacyModelAdapter;
import dev.bladetetra.visual.MaterialAppearance.TsubaProfile;
import mods.flammpfeil.slashblade.client.renderer.model.obj.Face;
import mods.flammpfeil.slashblade.client.renderer.model.obj.TextureCoordinate;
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
        for (String state : List.of("item_blade", "item_bladens", "item_damaged")) {
            var joint = StockIconGeometry.collar(model, state);
            assertEquals(16, joint.size(), name + "/" + state);
            assertTrue(joint.stream().noneMatch(caps::contains), name);
        }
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

    @Test
    void stockSteelMeetsAnAutomaticYamatoHiltWithoutDuplicatingTheGuard() throws Exception {
        var raw = model(STOCK + "katana_basic_simple_wrapped.obj");
        var icon = OrdinaryBladeModelView.forAssembly(raw, "item_blade", TsubaProfile.MARU,
                AwakenedWeaponArt.Theme.NONE, true);
        var donor = model("/assets/slashblade/model/named/yamato.obj");
        var hilt = source(donor, LegacyModelRules.AUTOMATIC);
        var custom = source(donor, new LegacyModelRules(JsonParser.parseString(
                "{\"hilt_transform\":{\"offset_x\":0.1}}").getAsJsonObject(), LegacyModelAdapter.STANDARD));
        assertTrue(StockIconGeometry.collar(raw, "blade").isEmpty());
        for (String state : List.of("item_blade", "item_bladens", "item_damaged")) {
            assertTrue(NamedBladeRenderPlan.mounted(hilt, Component.HILT, icon, state).fitsStockCollar());
            assertFalse(NamedBladeRenderPlan.mounted(custom, Component.HILT, icon, state).fitsStockCollar());
            var steel = modularFaces(icon, state, Part.BLADE);
            var unchanged = NamedBladeRenderPlan.modularFaces(icon, Component.BLADE, state, false);
            assertEquals(steel, unchanged);
            var joined = NamedBladeRenderPlan.modularFaces(icon, Component.BLADE, state, true);
            assertEquals(steel, joined.subList(0, steel.size()));
            assertEquals(StockIconGeometry.collar(icon, state), joined.subList(steel.size(), joined.size()));
            var socket = NamedBladeRenderPlan.mounted(hilt, Component.HILT, icon, state).mount().target();
            if (!state.equals("item_damaged")) {
                assertTrue(rootAtCenter(steel, socket) < -1, "the original oblique steel misses the cut");
                assertTrue(rootAtCenter(joined, socket) > 0, "the collar must bridge the actual centerline");
            }
        }
    }

    private static float rootAtCenter(List<Face> faces, LegacyMeshFrame socket) {
        var width = socket.width();
        float center = width.dot(socket.origin());
        float end = Float.NEGATIVE_INFINITY;
        for (var face : faces) {
            var a = face.vertices[face.vertices.length - 1];
            for (var b : face.vertices) {
                float ay = width.dot(a.x, a.y, a.z) - center;
                float by = width.dot(b.x, b.y, b.z) - center;
                if (ay != by && ay * by <= 0) {
                    float x = socket.along(a) + ay / (ay - by) * (socket.along(b) - socket.along(a));
                    end = Math.max(x, end);
                }
                a = b;
            }
        }
        return end;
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
            assertTrue(StockIconGeometry.collar(pack, "item_blade").isEmpty());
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

    @Test
    void verifiedSheathOwnsItsFacesEvenOnSharedSteelCordAndGuardUvs() throws Exception {
        var raw = model(STOCK + "katana_basic_simple_wrapped.obj");
        var icon = faces(raw, "item_blade");
        // Include one UV outside remap's steel inset and one inside: the latter
        // used to change the projected blade enough to defeat suffix verification.
        float[][] islands = {{.5F, 2}, {3, 9}, {8, 64}, {9, 90}, {56, 61}, {86, 61}};
        for (int i = 0; i < islands.length; i++) {
            float x = islands[i][0], y = islands[i][1];
            icon.get(i).textureCoordinates = new TextureCoordinate[]{
                    new TextureCoordinate(x / 128, y / 128),
                    new TextureCoordinate((x + 1) / 128, y / 128),
                    new TextureCoordinate((x + 1) / 128, (y + 1) / 128)};
        }
        var projected = OrdinaryBladeModelView.forAssembly(raw, "item_blade", TsubaProfile.MARU,
                AwakenedWeaponArt.Theme.NONE, true);
        assertNotSame(raw, projected);
        for (var target : List.of(raw, projected)) {
            var sheath = modularFaces(target, "item_blade", Part.SAYA);
            assertEquals(faces(target, "sheath").size(), sheath.size());
            assertEquals(faces(target, "item_blade").subList(0, sheath.size()), sheath);
            for (var part : List.of(Part.BLADE, Part.TSUBA, Part.TSUKA, Part.HILT)) {
                var selected = modularFaces(target, "item_blade", part);
                assertTrue(Collections.disjoint(sheath, selected), part.toString());
                assertEquals(modularFaces(target, "item_bladens", part).size(), selected.size(), part.toString());
            }
        }
    }

    @Test
    void collarFollowsTheActualSocketRatherThanPresenceOfUnrelatedSettings() throws Exception {
        var raw = model(STOCK + "katana_basic_simple_wrapped.obj");
        var icon = OrdinaryBladeModelView.forAssembly(raw, "item_blade", TsubaProfile.MARU,
                AwakenedWeaponArt.Theme.NONE, true);
        for (String name : List.of("yamato", "agito", "muramasa/muramasa", "sange/sange")) {
            var donor = model("/assets/slashblade/model/named/" + name + ".obj");
            for (var json : List.of("{}", "{\"unit_scale\":1}", "{\"saya_transform\":{\"width\":1.12}}",
                    "{\"blade_luminous_groups\":[\"blade_luminous\"]}")) {
                var rules = new LegacyModelRules(JsonParser.parseString(json).getAsJsonObject(),
                        LegacyModelAdapter.STANDARD);
                var source = source(donor, rules);
                for (String state : List.of("item_blade", "item_bladens", "item_damaged")) {
                    var seat = NamedBladeRenderPlan.mounted(source, Component.HILT, icon, state);
                    assertNotNull(seat, name + "/" + json);
                    assertTrue(seat.fitsStockCollar(), name + "/" + json + "/" + state);
                    var joined = NamedBladeRenderPlan.modularFaces(icon, Component.BLADE, state, true);
                    assertTrue(rootAtCenter(joined, seat.mount().target()) > 0, name + "/" + state);
                }
            }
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
