package dev.bladetetra.client;

import dev.bladetetra.visual.MaterialAppearance.TsubaProfile;
import mods.flammpfeil.slashblade.client.renderer.model.obj.Face;
import mods.flammpfeil.slashblade.client.renderer.model.obj.TextureCoordinate;
import mods.flammpfeil.slashblade.client.renderer.model.obj.Vertex;
import mods.flammpfeil.slashblade.client.renderer.model.obj.WavefrontObject;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class OrdinaryInventoryProjectionTest {
    private static final Path MODELS = Path.of("src/main/resources/assets/blade_tetra/model/modular/alpha9");
    private static final String V2 = "g " + RaisedCordAtlas.MARKER;
    private static WavefrontObject parse(String obj) {
        return new WavefrontObject("inventory_test", new ByteArrayInputStream(obj.getBytes(StandardCharsets.UTF_8)));
    }

    private static WavefrontObject draw(WavefrontObject raw, String state) {
        return OrdinaryBladeModelView.forTarget(raw, state, TsubaProfile.MARU, AwakenedWeaponArt.Theme.NONE, true);
    }
    private static WavefrontObject assemble(WavefrontObject raw, String state) {
        return OrdinaryBladeModelView.forAssembly(raw, state, TsubaProfile.MARU, AwakenedWeaponArt.Theme.NONE, true);
    }

    @Test void twoPagesOfDistinctRealModelsStayHotUnderTheOriginalTriangleBudget() throws Exception {
        InventoryBladeModel.clear();
        List<WavefrontObject> inputs = new ArrayList<>(), first = new ArrayList<>();
        int charged = 0, original = 0;
        try (var files = Files.list(MODELS)) {
            for (Path file : files.filter(p -> p.toString().endsWith(".obj")).sorted().limit(54).toList()) {
                var raw = parse(Files.readString(file));
                var view = draw(raw, "item_blade");
                assertEquals(List.of("item_blade"), view.groupObjects.stream().map(g -> g.name).toList());
                inputs.add(raw); first.add(view);
                charged += LegacyRenderSources.triangleCount(view);
                original += LegacyRenderSources.triangleCount(raw);
            }
        }
        assertEquals(54, inputs.size());
        assertTrue(charged < 160_000 && original > 160_000);
        for (int frame = 0; frame < 3; frame++)
            for (int i = 0; i < inputs.size(); i++) assertSame(first.get(i), draw(inputs.get(i), "item_blade"));
        System.out.printf("real item OBJ: 54/54 reused for three frames; %d charged, %d whole-model triangles%n",
                charged, original);
        InventoryBladeModel.clear();
    }

    @Test void nativeIconPoseAndAllAssemblyCompanionsSurvive() throws Exception {
        var raw = parse(Files.readString(MODELS.resolve("katana_basic_light_stable.obj")));
        var assembly = assemble(raw, "item_blade");
        assertEquals(8, assembly.groupObjects.size()); // incl. world sockets, effect, fragment and every item state
        for (String state : List.of("item_blade", "item_bladens", "item_damaged")) {
            var single = draw(raw, state);
            assertEquals(List.of(state), single.groupObjects.stream().map(g -> g.name).toList());
            assertEquals(RuntimeWavefrontViewFactory.serialize(state, LegacyModelPartRenderer.faces(single,state)),
                    RuntimeWavefrontViewFactory.serialize(state, LegacyModelPartRenderer.faces(assembly,state)));
            assertSame(single, draw(raw, state));
            assertSame(assembly, assemble(raw, state));
        }
        assertTrue(LegacyModelPartRenderer.modularFaces(assembly, "blade", LegacyModelPartRenderer.Part.HILT).size() > 0);
        assertFalse(LegacyModelPartRenderer.modularFaces(assembly, "sheath", LegacyModelPartRenderer.Part.SAYA).isEmpty());
        assertFalse(LegacyModelPartRenderer.hasFaces(draw(raw, "item_blade"), "sheath"));
        assertSame(raw, draw(raw, "blade"));
    }

    @Test void v2UsesTheActualWorldGuardAtThreeQuartersNotAnAxiallySquashedIcon() throws Exception {
        for (String guard : List.of("simple","light","guard")) {
            String source = Files.readString(MODELS.resolve("katana_basic_" + guard + "_stable.obj"))
                    .replace(V2,"");
            var old = parse(source);
            var current = parse(source + "\n" + V2 + "\n");
            for (String state : List.of("item_blade","item_bladens","item_damaged")) {
                var oldGuard = guardFaces(draw(old, state), state);
                var newGuard = guardFaces(draw(current, state), state);
                var world = guardFaces(current, state.equals("item_damaged") ? "blade_damaged" : "blade");
                assertEquals(world.size(), newGuard.size());
                assertTrue(frontArea(newGuard) > frontArea(oldGuard) * 1.6, guard + " / " + state);
                // Rigid placement preserves genuine negative space and bevels instead of distorting them.
                double k = edge(newGuard.get(0),0) / edge(world.get(0),0);
                for (int j = 0; j < world.size(); j++)
                    for (int i=0; i<3; i++) assertEquals(edge(world.get(j),i) * k,
                            edge(newGuard.get(j),i), .001, guard + " / " + state);
            }
        }
    }

    @Test void onlyV2RecognisesTheCordIslandInStockHiltAndPortableIconViews() {
        Face grip = triangle(.12F,.52F), cord = triangle(.12F, .52F + 28F/128);
        for (var v : cord.vertices) v.z += 1; // same mapping but independent raised geometry
        Map<String,List<Face>> groups = new LinkedHashMap<>();
        for (String group : List.of("blade","item_blade","item_damaged","item_bladens"))
            groups.put(group, List.of(grip,cord));
        String base = RuntimeWavefrontViewFactory.serialize(groups) + "\ng bt_ordinary_assembly_v1\n";
        var legacy = parse(base); var marked = parse(base + V2 + "\n");
        assertEquals(1, LegacyModelPartRenderer.modularFaces(legacy,"blade",LegacyModelPartRenderer.Part.HILT).size());
        for (var projected : List.of(marked,draw(marked,"item_blade"),assemble(marked,"item_blade"))) {
            String state = projected == marked ? "blade" : "item_blade";
            var hilt = LegacyModelPartRenderer.modularFaces(projected,state,LegacyModelPartRenderer.Part.HILT);
            assertEquals(2, hilt.size());
            assertEquals(2, LegacyModelPartRenderer.modularFaces(projected,state,LegacyModelPartRenderer.Part.TSUKA).size());
            assertEquals(1, hilt.stream().filter(InventoryGuardGeometry::isCord).count());
            for (int i=0; i<3; i++) assertEquals(hilt.get(0).textureCoordinates[i].v + 28F/128,
                    hilt.get(1).textureCoordinates[i].v, 1e-5);
        }
    }

    @Test void failedDynamicAtlasFallsBackToNativeRopeUvsOnlyOnV2AndKeepsTheNormalViewIntact() {
        Face leather = triangle(.12F,.52F), rope = triangle(.12F,.52F + 28F/128);
        var text = RuntimeWavefrontViewFactory.serialize(Map.of("blade", List.of(leather,rope),
                "item_blade", List.of(leather,rope))) + "\ng bt_ordinary_assembly_v1\n";
        var legacy = parse(text);
        assertSame(legacy, InventoryBladeModel.withNativeTexture(legacy, "blade"));
        var raw = parse(text + V2 + "\n");
        for (String state : List.of("blade", "item_blade")) {
            var normal = draw(raw, state);
            var fallback = InventoryBladeModel.withNativeTexture(normal, state);
            assertNotSame(normal, fallback);
            assertSame(fallback, InventoryBladeModel.withNativeTexture(normal, state));
            var orig = LegacyModelPartRenderer.faces(normal, state);
            var next = LegacyModelPartRenderer.faces(fallback, state);
            assertEquals(orig.size(), next.size());
            assertTrue(InventoryGuardGeometry.isCord(orig.get(1)));
            for (int f=0;f<orig.size();f++) for(int v=0;v<3;v++) {
                var before = orig.get(f).textureCoordinates[v]; var after = next.get(f).textureCoordinates[v];
                assertEquals(before.u, after.u, 1e-6);
                assertEquals(before.v - (f==1 ? 28F/128 : 0), after.v, 1e-6);
                assertEquals(orig.get(f).vertices[v].x, next.get(f).vertices[v].x, 0);
            }
            assertSame(normal, draw(raw, state));
        }
    }

    private static Face triangle(float u,float v) {
        var f = new Face();
        f.vertices = new Vertex[]{new Vertex(0,1,0),new Vertex(2,0,0),new Vertex(2,2,0)};
        f.textureCoordinates = new TextureCoordinate[]{new TextureCoordinate(u,v),
                new TextureCoordinate(u+.05F,v),new TextureCoordinate(u+.05F,v+.05F)};
        return f;
    }

    private static List<Face> guardFaces(WavefrontObject model,String state) {
        return LegacyModelPartRenderer.faces(model,state).stream().filter(InventoryGuardGeometry::isGuard).toList();
    }
    private static double edge(Face f, int i) {
        var a=f.vertices[i]; var b=f.vertices[(i+1)%3];
        return Math.sqrt((a.x-b.x)*(a.x-b.x)+(a.y-b.y)*(a.y-b.y)+(a.z-b.z)*(a.z-b.z));
    }
    private static double frontArea(List<Face> faces) {
        double a=0;
        for(var f:faces) {
            var p=f.vertices[0]; var q=f.vertices[1]; var r=f.vertices[2];
            a+= Math.abs((q.x-p.x)*(r.y-p.y)-(q.y-p.y)*(r.x-p.x));
        }
        return a/2;
    }
}
