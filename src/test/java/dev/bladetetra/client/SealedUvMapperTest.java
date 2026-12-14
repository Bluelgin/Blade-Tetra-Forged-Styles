package dev.bladetetra.client;

import com.mojang.blaze3d.platform.NativeImage;
import dev.bladetetra.forging.LegacyCalibrationProfile;
import mods.flammpfeil.slashblade.client.renderer.model.obj.Face;
import mods.flammpfeil.slashblade.client.renderer.model.obj.TextureCoordinate;
import mods.flammpfeil.slashblade.client.renderer.model.obj.Vertex;
import mods.flammpfeil.slashblade.client.renderer.model.obj.WavefrontObject;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SealedUvMapperTest {
    private static final SealedAtlas.Tile TILE = new SealedAtlas.Tile(128, 64, 259, 3);
    private static final String SOURCE = "tsuba slashblade/yamato / blade";

    @Test
    void signedRepeatsPreserveWindingAreaAndAffineSamplingAfterObjRoundTrip() throws Exception {
        var face = triangle(-1.25F, -.75F, 4.5F, .25F, 1, 3);
        var mapped = map(face, new Matrix4f());
        assertTrue(mapped.size() > 6);
        var read = RuntimeWavefrontViewFactory.create("blade", mapped).groupObjects.get(0).faces;
        assertEquals(mapped.size(), read.size());
        double area = 0;
        for (var f : read) {
            var a = f.vertices[0];
            var b = f.vertices[1];
            var c = f.vertices[2];
            double signed = (b.x-a.x)*(c.y-a.y) - (b.y-a.y)*(c.x-a.x);
            assertTrue(signed > 0, "winding");
            area += signed;
            double x = (a.x+b.x+c.x) / 3.0, y = (a.y+b.y+c.y) / 3.0;
            // A split triangle must sample the original at its centroid, not interpolate
            // between independently wrapped corners across the whole atlas.
            double u = 0, v = 0;
            for (var uv : f.textureCoordinates) {
                checkTile(uv);
                u += localU(uv) / 3;
                v += localV(uv) / 3;
            }
            assertInteger(-1.25 + 5.75*x + 2.25*y - u);
            assertInteger(-.75 + x + 3.75*y - v);
        }
        assertEquals(1, area, 1e-6);
    }

    @Test
    void aSeamSharesPositionsAndInverseTransposeSmoothNormalsButHasTwoUvs() throws Exception {
        var f = triangle(.5F, 0, 1.5F, 0, .5F, 1);
        f.vertexNormals = new Vertex[]{new Vertex(1,1,0),new Vertex(0,1,0),new Vertex(0,1,0)};
        var mapped = map(f, new Matrix4f().scale(2, 1, 1));
        assertEquals(3, mapped.size());
        var expected = new Vector3f(.5F, 1, 0).normalize().add(0, 1, 0).normalize();
        boolean left = false, right = false;
        for (var piece : mapped) for (int i = 0; i < 3; i++) {
            var p = piece.vertices[i];
            if (p.x != 1 || p.y != 0) continue;
            var n = piece.vertexNormals[i];
            assertEquals(expected.x, n.x, 1e-6);
            assertEquals(expected.y, n.y, 1e-6);
            var u = localU(piece.textureCoordinates[i]);
            left |= u == 1;
            right |= u == 0;
        }
        assertTrue(left && right);
    }

    @Test
    void pointLineAndIntegerBoundariesRemainTexturedAndQuadsUseTheNativeDiagonal() throws Exception {
        var point = map(triangle(-8, 3, -8, 3, -8, 3), new Matrix4f());
        assertEquals(1, point.size());
        for (var uv : point.get(0).textureCoordinates) checkTile(uv);
        assertEquals(2, map(triangle(-1, 0, 1, 0, 0, 0), new Matrix4f()).size());
        var quad = triangle(0, 0, 1, 0, 1, 1);
        quad.vertices = new Vertex[]{new Vertex(0,0,0), new Vertex(1,0,0), new Vertex(1,1,0), new Vertex(0,1,0)};
        quad.textureCoordinates = Arrays.copyOf(quad.textureCoordinates, 4);
        quad.textureCoordinates[3] = new TextureCoordinate(0,1);
        var halves = map(quad, new Matrix4f());
        assertEquals(2, halves.size());
        assertEquals(1, localU(halves.get(0).textureCoordinates[1]));
        assertEquals(1, localV(halves.get(1).textureCoordinates[2]));
    }

    @Test
    void malformedAndExcessiveUvsFailWithExactSourceAndStateNotATileOffsetLimit() throws Exception {
        for (var value : List.of(Float.NaN, Float.POSITIVE_INFINITY, Float.MAX_VALUE, -100_001F)) {
            var error = assertThrows(IOException.class,
                    () -> map(triangle(0, 0, value, 0, 0, 1), new Matrix4f()));
            assertTrue(error.getMessage().contains(SOURCE + ", face 1"));
        }
        assertEquals(1, map(triangle(1_000_000, 0, 1_000_001, 0, 1_000_000, 1), new Matrix4f()).size());
    }

    @Test
    void wrappedBordersIncludeOppositeCornersPreserveAlphaAndDoNotOverwriteStock() throws Exception {
        var id = ResourceLocation.fromNamespaceAndPath("test", "repeat.png");
        try (var image = new NativeImage(2, 3, true)) {
            for (int x=0; x<2; x++) for (int y=0; y<3; y++)
                image.setPixelRGBA(x, y, 0x40000000 + 4*x + y);
            var textures = Map.of(id, image);
            var packed = SealedAtlas.pack(4094, 2, textures);
            var tile = packed.tiles().get(id);
            assertTrue(tile.y() > 2, "wrap when the first row does not fit");
            try (var dst = new NativeImage(packed.width(), packed.height(), true)) {
                dst.setPixelRGBA(0, 0, -1);
                packed.copyNamed(dst, textures);
                assertEquals(-1, dst.getPixelRGBA(0, 0));
                for (int i=-3; i<5; i++) for (int j=-3; j<6; j++) {
                    assertEquals(image.getPixelRGBA(Math.floorMod(i, 2), Math.floorMod(j, 3)),
                            dst.getPixelRGBA(tile.x()+i, tile.y()+j));
                }
            }
        }
    }

    @Test
    void fishGuardKeepsTheLuminousLayerEvenWhenItIsTheOnlyLayer() throws Exception {
        var mesh = RuntimeWavefrontViewFactory.create("blade", List.of(triangle(0, 0, 1, 0, 0, 1)));
        var glow = RuntimeWavefrontViewFactory.create("blade_luminous",
                List.of(triangle(-.5F, 0, .5F, 0, -.5F, 1)));
        for (boolean dual : List.of(true, false)) {
            var base = new ArrayList<Face>();
            var light = new ArrayList<Face>();
            var views = new LegacyRenderSources.Views(dual ? mesh : null, glow, dual ? 2 : 1);
            SaltyFishExportArt.appendViews(base, light, new Matrix4f().translate(1, 2, 3),
                    views, TILE, new SealedUvMapper(512, 512), SOURCE);
            assertEquals(dual ? 1 : 0, base.size());
            assertEquals(3, light.size());
            for (var face : light) for (int i = 0; i < 3; i++) {
                assertEquals(3, face.vertices[i].z);
                checkTile(face.textureCoordinates[i]);
            }
        }
    }

    @Test
    void realYamatoMountedGuardCanBeEmbeddedInBothWorldAndInventoryViews() throws Exception {
        var yamato = model("/assets/slashblade/model/named/yamato.obj");
        var target = model("/assets/blade_tetra/model/modular/alpha9/katana_basic_simple_wrapped.obj");
        var source = new LegacyRenderSources.Source(new LegacySourceMesh(yamato, LegacyModelRules.AUTOMATIC,
                LegacyCalibrationProfile.DEFAULT), LegacyRenderSources.triangleCount(yamato), "", null);
        boolean repeated = false;
        for (String state : List.of("blade", "item_blade", "item_bladens", "item_damaged")) {
            var mounted = NamedBladeRenderPlan.mounted(source, LegacySourceMesh.Component.HILT, target, state);
            assertNotNull(mounted, state);
            var faces = mounted.views().base().groupObjects.get(0).faces;
            repeated |= faces.stream().flatMap(f -> Arrays.stream(f.textureCoordinates)).anyMatch(uv -> uv.u > 4);
            var matrix = mounted.mount().matrix();
            var result = new SealedUvMapper(512, 512).map(faces, matrix, TILE, SOURCE);
            assertFalse(result.isEmpty());
            double before = area(faces, matrix);
            assertEquals(before, area(result, new Matrix4f()), before * 1e-5, state);
            for (var f : result) for (var uv : f.textureCoordinates) checkTile(uv);
        }
        assertTrue(repeated, "the real exported guard must exercise repeated UVs");
    }

    private static WavefrontObject model(String path) throws IOException {
        try (var stream = SealedUvMapperTest.class.getResourceAsStream(path)) {
            assertNotNull(stream, path);
            return new WavefrontObject(path, stream);
        }
    }

    private static double area(List<Face> faces, Matrix4f matrix) {
        double area = 0;
        for (var f : faces) {
            var v = Arrays.stream(f.vertices).map(p -> matrix.transformPosition(new Vector3f(p.x, p.y, p.z)))
                    .toArray(Vector3f[]::new);
            area += v[1].sub(v[0]).cross(v[2].sub(v[0])).length();
        }
        return area;
    }

    private static List<Face> map(Face f, Matrix4f transform) throws IOException {
        return new SealedUvMapper(512, 512).map(List.of(f), transform, TILE, SOURCE);
    }

    private static Face triangle(float... uv) {
        var f = new Face();
        f.vertices = new Vertex[]{new Vertex(0,0,0), new Vertex(1,0,0), new Vertex(0,1,0)};
        f.textureCoordinates = new TextureCoordinate[3];
        for (int i = 0; i < 3; i++) f.textureCoordinates[i] = new TextureCoordinate(uv[2*i], uv[2*i+1]);
        return f;
    }

    private static double localU(TextureCoordinate uv) { return (uv.u*512 - TILE.x()) / TILE.width(); }
    private static double localV(TextureCoordinate uv) { return (uv.v*512 - TILE.y()) / TILE.height(); }
    private static void checkTile(TextureCoordinate uv) {
        assertTrue(localU(uv) >= 0 && localU(uv) <= 1);
        assertTrue(localV(uv) >= 0 && localV(uv) <= 1);
    }
    private static void assertInteger(double d) { assertEquals(Math.rint(d), d, 1e-6); }
}
