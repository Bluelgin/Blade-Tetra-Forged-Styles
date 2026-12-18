package dev.bladetetra.client;

import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.bladetetra.client.LegacySourceMesh.Component;
import dev.bladetetra.forging.LegacyCalibrationProfile;
import dev.bladetetra.forging.LegacyImprintKind;
import dev.bladetetra.forging.LegacyModelAdapter;
import dev.bladetetra.forging.LegacyModelAdapter.Axis;
import mods.flammpfeil.slashblade.client.renderer.model.obj.Face;
import mods.flammpfeil.slashblade.client.renderer.model.obj.TextureCoordinate;
import mods.flammpfeil.slashblade.client.renderer.model.obj.Vertex;
import mods.flammpfeil.slashblade.client.renderer.model.obj.WavefrontObject;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class NamedLegacyGeometryTest {
    @AfterEach
    void resetGeometryCaches() {
        LegacyRenderSources.clear();
        LegacyModelPartRenderer.clear();
        NamedBladeRenderPlan.clear();
    }

    @Test
    void clippingUsesAllSixCardinalDirectionsAndInterpolatesUv() {
        for (Axis axis : Axis.values()) for (boolean flip : List.of(false, true)) {
            var frame = LegacyMeshFrame.cardinal(axis, flip, axis == Axis.X ? Axis.Y : Axis.X);
            var along = frame.direction();
            var width = frame.width();
            Face face = triangle(vertex(new Vector3f(along).mul(-4)), vertex(new Vector3f(along).mul(4)),
                    vertex(new Vector3f(along).mul(4).add(width)));
            var clipped = LegacyFaceClipper.clip(List.of(face), frame::along, -10, 0);
            assertEquals(1, clipped.size(), axis + "/" + flip);
            var result = clipped.get(0);
            for (int i = 0; i < result.vertices.length; i++) {
                float distance = frame.along(result.vertices[i]);
                assertTrue(distance <= .0001F);
                if (Math.abs(distance) < .0001F) assertEquals(.5F, result.textureCoordinates[i].u, .0001F);
            }
        }
    }

    @Test
    void sourceIdentityAndSeparateChannelsArePreservedForMixedGroups() throws Exception {
        var model = parse("""
                o cutting_edge
                v -250 27 2
                v -30 27 2
                v -30 34 2
                f 1 2 3
                o trim
                v -245 24 2
                v -30 24 2
                v -30 25 2
                f 4 5 6
                o accents
                v -220 27 1
                v -30 27 1
                v -30 34 1
                f 7 8 9
                o fitting
                v -30 25 2
                v 50 27 2
                v 50 35 2
                f 10 11 12
                """);
        var rules = rules("""
                {"blade_groups":["cutting_edge","trim"],"blade_luminous_groups":["accents"],
                "hilt_groups":["fitting"],"blade_anchor":[-30,29,2]}
                """);
        var source = source(model, rules);
        assertEquals(LegacyRenderSources.Support.PARTIAL, source.support(Component.BLADE));
        assertEquals(LegacyRenderSources.Support.FULL, source.support(Component.HILT));
        assertEquals(LegacyRenderSources.Support.UNSUPPORTED, source.support(Component.SAYA));
        var views = LegacyRenderSources.views(source, Component.BLADE, "blade");
        assertEquals(2, LegacyRenderSources.triangleCount(views.base()));
        assertEquals(1, LegacyRenderSources.triangleCount(views.luminous()));
        assertSame(views, LegacyRenderSources.views(source, Component.BLADE, "blade"));
        LegacyRenderSources.clear();
        assertNotSame(views, LegacyRenderSources.views(source, Component.BLADE, "blade"));
    }

    @Test
    void fullHiltPreservesLengthAndTheSameMountWorksInThePoseStack() throws Exception {
        var source = source(model("/assets/slashblade/model/blade.obj"), LegacyModelRules.AUTOMATIC);
        float previousWorld = 0;
        for (String style : List.of("wakizashi", "orthodox", "katana", "nodachi")) {
            var target = target(style);
            var blade = assertMount(source, target, Component.BLADE, "blade");
            var hilt = assertMount(source, target, Component.HILT, "blade");
            assertEquals(1, hilt.scale(), .0001F);
            assertTrue(blade.target().origin().distance(hilt.target().origin()) < .0001F);
            assertTrue(blade.scale() > previousWorld);
            previousWorld = blade.scale();
            assertMount(source, target, Component.BLADE, "item_blade");
            assertMount(source, target, Component.BLADE, "item_bladens");
            assertMount(source, target, Component.BLADE, "item_damaged");
            assertMount(source, target, Component.SAYA, "sheath");
            assertMount(source, target, Component.SAYA, "item_blade");
        }
    }

    @Test
    void explicitAnchorAndCalibrationComposeInTargetCoordinates() {
        var from = LegacyMeshFrame.cardinal(Axis.Z, true, Axis.Y).at(new Vector3f(17, 5, 11));
        var to = LegacyMeshFrame.cardinal(Axis.X, false, Axis.Y).at(new Vector3f(7, 3, 2));
        var tweak = new LegacyCalibrationProfile.PartTransform(1.2F, .1F, .2F, 15);
        var mount = new LegacyMeshFrame.Mount(from, to, tweak, 1, 40);
        var point = mount.matrix().transformPosition(new Vector3f(from.origin()));
        assertEquals(11, point.x, .0001F);
        assertEquals(11, point.y, .0001F);
        assertEquals(2, point.z, .0001F);
        var poses = new PoseStack();
        mount.apply(poses);
        assertTrue(point.distance(poses.last().pose().transformPosition(new Vector3f(from.origin()))) < .0001F);
    }

    @Test
    void weightBudgetAndNegativeCacheHoldUntilReload() {
        var cache = new LegacyMeshCache<String, Integer>(4, 10, value -> value);
        assertEquals(8, cache.get("large", key -> 8));
        assertNull(cache.get("missing", key -> null));
        assertNull(cache.get("missing", key -> 3));
        assertEquals(4, cache.get("small", key -> 4));
        assertEquals(2, cache.get("large", key -> 2));
        cache.clear();
        assertEquals(3, cache.get("missing", key -> 3));
    }

    @Test
    void malformedFacesAndExcessiveTriangleCountsAreRejected() {
        WavefrontObject large = parse("""
                o blade
                v -250 0 0
                v -30 2 0
                v -30 3 0
                f 1 2 3
                """);
        var group = large.groupObjects.get(0);
        Face invalid = triangle(new Vertex(Float.NaN, 0, 0), new Vertex(1, 0, 0), new Vertex(0, 1, 0));
        group.faces.add(invalid);
        var accepted = source(large, rules("{\"blade_groups\":[\"blade\"]}"));
        assertEquals(1, LegacyRenderSources.geometry(accepted, Component.BLADE, "blade").base().size());
        group.faces.addAll(java.util.Collections.nCopies(LegacySourceMesh.MAX_TRIANGLES, group.faces.get(0)));
        assertThrows(IllegalArgumentException.class, () -> source(large, LegacyModelRules.AUTOMATIC));
    }

    @Test
    void crossSourceWorldSheathCoversTheMountedBladeWithoutMovingIt() throws Exception {
        var blade = source(model("/assets/slashblade/model/named/yamato.obj"), LegacyModelRules.AUTOMATIC);
        var sheath = source(model("/assets/slashblade/model/named/agito.obj"), LegacyModelRules.AUTOMATIC);
        var target = model("/assets/blade_tetra/model/modular/alpha9/orthodox_basic_simple_wrapped.obj");
        var mountedBlade = NamedBladeRenderPlan.mounted(blade, Component.BLADE, target, "blade");
        var mountedSheath = NamedBladeRenderPlan.mounted(sheath, Component.SAYA, target, "sheath");
        assertNotNull(mountedBlade);
        assertNotNull(mountedSheath);
        var edge = NamedBladeSheathAlignment.profile(
                LegacyRenderSources.geometry(blade, Component.BLADE, "blade").reference(),
                mountedBlade.mount().matrix(), false);
        var original = NamedBladeSheathAlignment.profile(
                LegacyRenderSources.geometry(sheath, Component.SAYA, "sheath").reference(),
                mountedSheath.mount().matrix(), true);
        assertFalse(NamedBladeSheathAlignment.covers(edge, original, edge.length() * .005F));
        long start = System.nanoTime();
        var combined = NamedSheathRender.resolve(blade, sheath, target);
        long miss = System.nanoTime() - start;
        assertNotNull(combined);
        assertEquals(NamedSheathRender.Selection.NAMED, combined.selection(),
                "the real mixed fixture should keep the named sheath");
        var fitted = NamedBladeSheathAlignment.profile(combined.replacement().base().groupObjects.get(0).faces,
                new org.joml.Matrix4f(), true);
        assertTrue(NamedBladeSheathAlignment.covers(edge, fitted, edge.length() * .005F));
        start = System.nanoTime();
        for (int attempt = 0; attempt < 10_000; attempt++) {
            assertSame(combined, NamedSheathRender.resolve(blade, sheath, target));
        }
        System.out.printf(java.util.Locale.ROOT, "Mixed sheath cache miss %.3f ms, 10,000 hits %.3f ms%n",
                miss / 1_000_000.0, (System.nanoTime() - start) / 1_000_000.0);
        assertSame(mountedBlade, NamedBladeRenderPlan.mounted(blade, Component.BLADE, target, "blade"));
        NamedBladeRenderPlan.clear();
        assertNotSame(combined, NamedSheathRender.resolve(blade, sheath, target));
    }

    @Test
    void incompatibleSheathUsesVerifiedModularGeometry() throws Exception {
        var incompatible = source(model("/assets/slashblade/model/named/agito.obj"),
                rules("{\"saya_transform\":{\"rotation\":75}}"));
        var target = target("orthodox");
        var selected = NamedBladeRenderPlan.mounted(incompatible, Component.SAYA, target, "sheath");
        assertNotNull(selected);
        var result = NamedSheathRender.resolve(null, incompatible, target);
        assertNotNull(result);
        assertEquals(NamedSheathRender.Selection.VERIFIED_FALLBACK, result.selection());
        assertNotNull(result.replacement().base());
    }

    @Test
    void missingMeshesFallBackWithoutReplacingTheStockPass() throws Exception {
        var missing = new LegacyRenderSources.Source(null, 0, "missing",
                LegacyRenderSources.Support.MISSING_RESOURCE);
        var target = target("orthodox");
        var plan = NamedSheathRender.resolve(missing, missing, target);
        assertEquals(NamedSheathRender.Selection.UNAVAILABLE, plan.selection());
        assertNull(plan.replacement());
        assertNull(plan.selected(LegacyImprintKind.BLACK_FOX));
        assertThrows(IOException.class, () -> NamedBladeExportAssembler.selectedSaya(plan, LegacyImprintKind.BLACK_FOX));
        assertNull(NamedSheathRender.resolve(missing, null, target).replacement());
    }

    @Test
    void itemAndExportHonorTheMountedPairEvenWhenTheRejectedSayaHasAValidIcon() throws Exception {
        var blade = source(model("/assets/slashblade/model/named/yamato.obj"), LegacyModelRules.AUTOMATIC);
        var dios = model("/assets/slashblade/model/named/dios/dios.obj");
        var original = source(dios, LegacyModelRules.AUTOMATIC);
        var adjusted = source(dios, rules("{\"saya_transform\":{\"width\":1.12}}"));
        var koseki = diosVariant("koseki");
        var alternate = diosVariant("dios");
        for (String style : List.of("wakizashi", "orthodox", "katana", "nodachi")) {
            var target = target(style);
            // Without the pair decision both icon mounts succeed, even though
            // only one of these two profiles fits the held Yamato blade.
            assertMount(original, target, Component.SAYA, "item_blade");
            assertMount(adjusted, target, Component.SAYA, "item_blade");
            var fallback = NamedSheathRender.resolve(blade, original, target);
            assertEquals(NamedSheathRender.Selection.VERIFIED_FALLBACK, fallback.selection(), style);
            assertNotNull(fallback.replacement().base());
            assertNull(fallback.selected(koseki));
            assertNull(NamedBladeExportAssembler.selectedSaya(fallback, koseki));
            var accepted = NamedSheathRender.resolve(blade, adjusted, target);
            assertEquals(NamedSheathRender.Selection.NAMED, accepted.selection(), style);
            // A cached decision must never capture a previous draw's texture.
            for (var kind : List.of(koseki, alternate, koseki)) {
                assertSame(kind, accepted.selected(kind));
                assertSame(kind, NamedBladeExportAssembler.selectedSaya(accepted, kind));
            }
            assertSame(fallback, NamedSheathRender.resolve(blade, original, target));
            NamedBladeRenderPlan.clear();
            assertNotSame(fallback, NamedSheathRender.resolve(blade, original, target));
        }
    }

    private static LegacyImprintKind diosVariant(String variant) {
        return new LegacyImprintKind("slashblade/" + variant, new ResourceLocation("slashblade", variant),
                new ResourceLocation("slashblade", "model/named/dios/dios.obj"),
                new ResourceLocation("slashblade", "model/named/dios/" + variant + ".png"),
                "slashblade:proudsoul_crystal", LegacyCalibrationProfile.DEFAULT, 5, 70, null, List.of());
    }

    @Test
    void stockKosekiCalibrationNeverOverridesUserArtAdaptersOrSnapshots() throws Exception {
        var koseki = diosVariant("koseki");
        var defaults = LegacyModelRules.AUTOMATIC;
        var obj = resourceBytes("/assets/slashblade/model/named/dios/dios.obj");
        var png = resourceBytes("/assets/slashblade/model/named/dios/koseki.png");
        assertSame(KnownModelDefaults.KOSEKI, KnownModelDefaults.identify(koseki.model(), obj));
        obj[0] ^= 1;
        assertNull(KnownModelDefaults.identify(koseki.model(), obj));
        var rules = KnownModelDefaults.KOSEKI.apply(koseki, defaults, () -> new ByteArrayInputStream(png));
        assertEquals(1.12F, rules.adjustment("saya", null).width(), .00001F);
        assertEquals(0, defaults.json().size());
        assertEquals(LegacyCalibrationProfile.DEFAULT, koseki.defaultProfile());
        var custom = rules("{\"saya_transform\":{\"rotation\":3}}");
        assertSame(custom, KnownModelDefaults.KOSEKI.apply(koseki, custom, () -> new ByteArrayInputStream(png)));
        var saved = new LegacyImprintKind(koseki.id(), koseki.name(), koseki.model(), koseki.texture(),
                koseki.material(), koseki.defaultProfile().withRevision(1), 5, 70, null, List.of());
        assertSame(defaults, KnownModelDefaults.KOSEKI.apply(saved, defaults, () -> new ByteArrayInputStream(png)));
        var reskin = new LegacyImprintKind(koseki.id(), koseki.name(), koseki.model(), diosVariant("dios").texture(),
                koseki.material(), koseki.defaultProfile(), 5, 70, null, List.of());
        assertSame(defaults, KnownModelDefaults.KOSEKI.apply(reskin, defaults, () -> new ByteArrayInputStream(png)));
        png[0] ^= 1;
        assertSame(defaults, KnownModelDefaults.KOSEKI.apply(koseki, defaults, () -> new ByteArrayInputStream(png)));
        assertSame(defaults, KnownModelDefaults.KOSEKI.apply(koseki, defaults, () -> { throw new IOException(); }));
    }

    @Test
    void stockKosekiKeepsItsOwnSayaAndCoversEachMountedEdge() throws Exception {
        var rules = KnownModelDefaults.KOSEKI.apply(diosVariant("koseki"), LegacyModelRules.AUTOMATIC,
                () -> getClass().getResourceAsStream("/assets/slashblade/model/named/dios/koseki.png"));
        var saya = source(model("/assets/slashblade/model/named/dios/dios.obj"), rules);
        var blades = new ArrayList<LegacyRenderSources.Source>();
        blades.add(null); // Modular blade
        blades.add(saya); // Koseki cut from the same stock OBJ
        for (String name : List.of("blade", "named/agito", "named/yamato", "named/muramasa/muramasa",
                "named/sange/sange", "named/yasha/yasha", "named/yasha/yasha_true")) {
            blades.add(source(model("/assets/slashblade/model/" + name + ".obj"), LegacyModelRules.AUTOMATIC));
        }
        for (String style : List.of("wakizashi", "orthodox", "katana", "nodachi")) {
            for (String variant : List.of("basic", "quickdraw", "spirit")) {
                var target = model("/assets/blade_tetra/model/modular/alpha9/" + style + "_"
                        + variant + "_simple_stable.obj");
                assertMount(saya, target, Component.SAYA, "item_blade");
                for (var blade : blades) {
                    var choice = NamedSheathRender.resolve(blade, saya, target);
                    assertEquals(NamedSheathRender.Selection.NAMED, choice.selection(), style + "/" + variant);
                    var edge = blade == null ? NamedBladeSheathAlignment.profile(
                            LegacyModelPartRenderer.modularFaces(target, "blade", LegacyModelPartRenderer.Part.BLADE),
                            new org.joml.Matrix4f(), false) : NamedBladeSheathAlignment.profile(
                            LegacyRenderSources.geometry(blade, Component.BLADE, "blade").reference(),
                            assertMount(blade, target, Component.BLADE, "blade").matrix(), false);
                    var fitted = choice.replacement() == null ? NamedBladeSheathAlignment.profile(
                            LegacyRenderSources.geometry(saya, Component.SAYA, "sheath").reference(),
                            assertMount(saya, target, Component.SAYA, "sheath").matrix(), true)
                            : NamedBladeSheathAlignment.profile(choice.replacement().base().groupObjects.get(0).faces,
                            new org.joml.Matrix4f(), true);
                    assertTrue(NamedBladeSheathAlignment.covers(edge, fitted, edge.length() * .005F),
                            style + "/" + variant);
                }
            }
        }
    }

    @Test
    void changingAnEmissiveChannelDoesNotPromoteTheWholeSwordToAnIsolatedBlade() throws Exception {
        var donor = model("/assets/slashblade/model/named/yamato.obj");
        var original = source(donor, LegacyModelRules.AUTOMATIC);
        for (String list : List.of("[]", "[\"blade_luminous\"]")) {
            var override = source(donor, rules("{\"blade_luminous_groups\":" + list + "}"));
            assertEquals(original.mesh().cut, override.mesh().cut);
            for (Component part : List.of(Component.BLADE, Component.HILT)) {
                var before = LegacyRenderSources.geometry(original, part, "blade").base();
                var after = LegacyRenderSources.geometry(override, part, "blade").base();
                assertFalse(before.isEmpty());
                assertEquals(RuntimeWavefrontViewFactory.serialize("blade", before),
                        RuntimeWavefrontViewFactory.serialize("blade", after));
            }
        }
    }

    @Test
    void explicitHandleKeepsOnlyItsShareOfFusedGlowAndHonorsDedicatedChannels() {
        var donor = parse("""
                o blade
                v -200 0 0
                v 40 0 0
                v 40 4 0
                f 1 2 3
                o handle
                v -40 -4 0
                v 40 0 0
                v -40 4 0
                f 4 5 6
                o blade_luminous
                v -60 0 0
                v -20 0 0
                v -20 4 0
                v -40 0 0
                v -40 0 1
                f 7 8 9
                f 4 6 11
                """);
        var actual = source(donor, LegacyModelRules.AUTOMATIC);
        assertTrue(actual.mesh().separateHilt);
        var edge = LegacyRenderSources.geometry(actual, Component.BLADE, "blade").luminous();
        var grip = LegacyRenderSources.geometry(actual, Component.HILT, "blade").luminous();
        assertEquals(2, edge.size(), "the coplanar face only belongs to the edge");
        assertEquals(2, grip.size(), "the rear clipped quad becomes two triangles");
        for (var face : grip) for (var v : face.vertices) assertTrue(v.x >= -40);
        for (var face : edge) for (var v : face.vertices) assertTrue(v.x <= -40);
        var hidden = source(donor, rules("{\"hilt_luminous_groups\":[]}"));
        assertTrue(LegacyRenderSources.geometry(hidden, Component.HILT, "blade").luminous().isEmpty());
        var dedicated = source(donor, rules("{\"hilt_luminous_groups\":[\"blade_luminous\"]}"));
        assertSame(LegacyModelPartRenderer.faces(donor, "blade_luminous").get(0),
                LegacyRenderSources.geometry(dedicated, Component.HILT, "blade").luminous().get(0));
        var explicit = source(donor, rules("{\"hilt_groups\":[\"handle\",\"blade_luminous\"]}"));
        assertTrue(LegacyRenderSources.geometry(explicit, Component.HILT, "blade").luminous().isEmpty());
        var fish = LegacyModelPartRenderer.fishGuardViews(actual, "blade");
        assertNotNull(fish);
        assertNotNull(fish.base());
        assertNotNull(fish.luminous());
        assertEquals("blade_luminous", fish.luminous().groupObjects.get(0).name);
        assertNull(LegacyModelPartRenderer.fishGuardViews(actual, "blade_fragment"));
        assertSame(fish, LegacyModelPartRenderer.fishGuardViews(actual, "blade"));
        // The accent spans only 20 of the guard's 22.4 original units.
        var glow = fish.luminous().groupObjects.get(0).faces;
        assertEquals(4F * 20 / 22.4F, actual.mesh().frame.span(glow).length(), .001F);
    }

    @Test
    void missingFragmentsUseTheStockFragmentAndAreReportedAsPartial() throws Exception {
        var donor = model("/assets/slashblade/model/named/yamato.obj");
        donor.groupObjects.removeIf(group -> group.name.startsWith("blade_fragment"));
        var source = source(donor, LegacyModelRules.AUTOMATIC);
        var host = target("katana");
        assertMount(source, host, Component.BLADE, "blade_damaged");
        assertNull(NamedBladeRenderPlan.mounted(source, Component.BLADE, host, "blade_fragment"));
        assertEquals(LegacyRenderSources.Support.PARTIAL, source.support(Component.BLADE));
        assertFalse(NamedBladeRenderPlan.modularFaces(host, Component.BLADE, "blade_fragment", false).isEmpty());
    }

    @Test
    void exactStockKosekiCanSupplyTheFullBladeAndHiltAcrossPoses() throws Exception {
        var kind = diosVariant("koseki");
        var rules = KnownModelDefaults.KOSEKI.apply(kind, LegacyModelRules.AUTOMATIC,
                () -> getClass().getResourceAsStream("/assets/slashblade/model/named/dios/koseki.png"));
        var donor = model("/assets/slashblade/model/named/dios/dios.obj");
        assertEquals(LegacyRenderSources.Support.NEEDS_ADAPTER,
                source(donor, LegacyModelRules.AUTOMATIC).support(Component.BLADE));
        var calibrated = source(donor, rules);
        assertProviderPoses(calibrated, kind);
    }

    @Test
    void onlyAnExactNewPresetMayFallBackToAVisuallySafeModularEdge() throws Exception {
        var kind = diosVariant("koseki");
        var defaults = KnownModelDefaults.KOSEKI.apply(kind, LegacyModelRules.AUTOMATIC,
                () -> getClass().getResourceAsStream("/assets/slashblade/model/named/dios/koseki.png"));
        var obj = model("/assets/slashblade/model/named/dios/dios.obj");
        var calibrated = source(obj, defaults);
        var pack = source(obj, rules(defaults.json().toString()));
        assertTrue(calibrated.requiresVerifiedFit());
        assertFalse(pack.requiresVerifiedFit(), "the same JSON authored by a pack is not an automatic preset");

        var host = target("nodachi");
        assertFalse(NamedSheathRender.resolve(pack, null, host).modularBlade());
        var originalSaya = source(model("/assets/slashblade/model/named/yamato.obj"), LegacyModelRules.AUTOMATIC);
        var mixed = NamedSheathRender.resolve(calibrated, originalSaya, host);
        assertTrue(mixed.modularBlade());
        assertNull(mixed.selectedBlade(kind));
        assertEquals(NamedSheathRender.Selection.NAMED, mixed.selection());
        assertMount(calibrated, host, Component.HILT, "item_blade");
        assertFalse(NamedSheathRender.resolve(calibrated, calibrated, host).modularBlade());
    }

    private static void assertStockShellChoice(LegacyRenderSources.Source provider, WavefrontObject host,
            String style, LegacyImprintKind requested) {
        var plan = NamedSheathRender.resolve(provider, null, host);
        boolean expectedStock = switch (provider.mesh().rules.preset()) {
            case KOSEKI -> style.equals("nodachi");
            case TBOEN -> true;
            case SWEAPON -> false;
        };
        assertEquals(expectedStock, plan.modularBlade(), style);
        assertSame(expectedStock ? null : requested, plan.selectedBlade(requested));
        assertEquals(NamedSheathRender.Selection.MODULAR, plan.selection());
        var chosen = expectedStock ? NamedBladeSheathAlignment.profile(LegacyModelPartRenderer.modularFaces(
                host, "blade", LegacyModelPartRenderer.Part.BLADE), new org.joml.Matrix4f(), false)
                : NamedBladeSheathAlignment.profile(
                LegacyRenderSources.geometry(provider, Component.BLADE, "blade").reference(),
                assertMount(provider, host, Component.BLADE, "blade").matrix(), false);
        var shell = plan.replacement() == null ? LegacyModelPartRenderer.modularFaces(
                host, "sheath", LegacyModelPartRenderer.Part.SAYA)
                : plan.replacement().base().groupObjects.get(0).faces;
        assertNotNull(chosen);
        assertTrue(NamedBladeSheathAlignment.covers(chosen, NamedBladeSheathAlignment.profile(
                shell, new org.joml.Matrix4f(), true), chosen.length() * .005F), style);
    }

    private static void assertProviderPoses(LegacyRenderSources.Source provider, LegacyImprintKind requested)
            throws Exception {
        assertTrue(provider.requiresVerifiedFit());
        for (Component part : Component.values()) {
            assertEquals(LegacyRenderSources.Support.FULL, provider.support(part));
        }
        for (String style : List.of("katana", "wakizashi", "orthodox", "nodachi")) {
            var host = target(style);
            assertMount(provider, host, Component.BLADE, "blade_fragment");
            for (String state : List.of("blade", "blade_damaged", "item_blade", "item_bladens", "item_damaged")) {
                var blade = assertMount(provider, host, Component.BLADE, state);
                var hilt = assertMount(provider, host, Component.HILT, state);
                assertEquals(0, blade.target().origin().distance(hilt.target().origin()), .001F, style + "/" + state);
            }
            assertStockShellChoice(provider, host, style, requested);
            var plan = NamedSheathRender.resolve(provider, provider, host);
            assertFalse(plan.modularBlade(), style);
            assertSame(requested, plan.selectedBlade(requested));
            assertEquals(NamedSheathRender.Selection.NAMED, plan.selection(), style);
            var shell = plan.replacement() == null ? NamedBladeSheathAlignment.profile(
                    LegacyRenderSources.geometry(provider, Component.SAYA, "sheath").reference(),
                    assertMount(provider, host, Component.SAYA, "sheath").matrix(), true)
                    : NamedBladeSheathAlignment.profile(plan.replacement().base().groupObjects.get(0).faces,
                    new org.joml.Matrix4f(), true);
            var edge = NamedBladeSheathAlignment.profile(
                    LegacyRenderSources.geometry(provider, Component.BLADE, "blade").reference(),
                    assertMount(provider, host, Component.BLADE, "blade").matrix(), false);
            assertTrue(NamedBladeSheathAlignment.covers(edge, shell, edge.length() * .005F), style);
        }
    }

    @Test
    void optionalSjapShortGripRequiresBothOriginalAssets() throws Exception {
        verifyAddon("blade_tetra.sjapFixtures", "slashblade_addon", "tboen", KnownModelDefaults.TBOEN);
    }

    @Test
    void optionalLastSmithObliqueGuardUsesOnlyTheMatchingVariant() throws Exception {
        verifyAddon("blade_tetra.lastSmithFixtures", "last_smith", "sweapon", KnownModelDefaults.SWEAPON);
    }

    private static void verifyAddon(String property, String namespace, String id, KnownModelDefaults expected)
            throws Exception {
        String fixture = System.getProperty(property);
        org.junit.jupiter.api.Assumptions.assumeTrue(fixture != null);
        var directory = Path.of(fixture).resolve(id);
        org.junit.jupiter.api.Assumptions.assumeTrue(Files.isRegularFile(directory.resolve("texture.png")));
        var kind = new LegacyImprintKind(namespace + "/" + id, new ResourceLocation(namespace, id),
                new ResourceLocation(namespace, "model/" + id + "/model.obj"),
                new ResourceLocation(namespace, "model/" + id + "/texture.png"),
                "minecraft:iron_ingot", LegacyCalibrationProfile.DEFAULT, 6, 70, null, List.of());
        var obj = Files.readAllBytes(directory.resolve("model.obj"));
        var png = Files.readAllBytes(directory.resolve("texture.png"));
        var preset = KnownModelDefaults.identify(kind.model(), obj);
        assertSame(expected, preset);
        var settings = preset.apply(kind, LegacyModelRules.AUTOMATIC, () -> new ByteArrayInputStream(png));
        assertProviderPoses(source(new WavefrontObject(id, new ByteArrayInputStream(obj)), settings), kind);
        assertNull(KnownModelDefaults.identify(new ResourceLocation(namespace,
                "model/named/" + id + "/model.obj"), obj));
        png[0] ^= 1;
        assertSame(LegacyModelRules.AUTOMATIC, preset.apply(kind, LegacyModelRules.AUTOMATIC,
                () -> new ByteArrayInputStream(png)));
    }

    private static byte[] resourceBytes(String path) throws IOException {
        try (var stream = NamedLegacyGeometryTest.class.getResourceAsStream(path)) {
            assertNotNull(stream, path);
            return stream.readAllBytes();
        }
    }

    @Test
    void missingDeclaredItemMeshCannotSilentlyChangeTheSourceBetweenViews() throws Exception {
        var source = source(model("/assets/slashblade/model/named/agito.obj"),
                rules("{\"item_blade_saya_groups\":[\"missing\"]}"));
        var target = target("katana");
        assertMount(source, target, Component.SAYA, "sheath");
        assertNull(NamedBladeRenderPlan.mounted(source, Component.SAYA, target, "item_blade"));
        var plan = NamedSheathRender.resolve(null, source, target);
        assertEquals(NamedSheathRender.Selection.UNAVAILABLE, plan.selection());
        assertNull(plan.selected(LegacyImprintKind.WHITE_FOX));
        assertThrows(IOException.class, () -> NamedBladeExportAssembler.selectedSaya(plan, LegacyImprintKind.WHITE_FOX));
    }

    @Test
    void optionalSjapModelsUseActualProviderGeometry() throws Exception {
        String fixturePath = System.getProperty("blade_tetra.sjapFixtures");
        org.junit.jupiter.api.Assumptions.assumeTrue(fixturePath != null);
        var target = target("katana");
        for (String file : List.of("toyako/toyako.obj", "murakumo/model.obj", "kirisaya/kirisaya.obj",
                "fluorescentbar/fluorescent_bar.obj", "murasama/murasama.obj", "darkraven/dark_raven.obj",
                "frostwolf/frosty_cherry.obj", "yukari/model.obj", "terra/terra.obj")) {
            Path override = Path.of("src/main/resources/assets/slashblade_addon/bladetetra/legacy_models/model/" + file + ".json");
            var rules = Files.exists(override) ? rules(Files.readString(override)) : LegacyModelRules.AUTOMATIC;
            Path path = Path.of(fixturePath).resolve(file);
            try (var stream = Files.newInputStream(path)) {
                var source = source(new WavefrontObject(file, stream), rules);
                assertMount(source, target, Component.BLADE, "blade");
                if (file.startsWith("terra")) {
                    assertFalse(NamedBladeRenderPlan.mounted(source, Component.HILT, target, "item_blade")
                            .fitsStockCollar(), "an intentionally recessed handle is not a socket seam");
                }
                if (file.startsWith("frostwolf") || file.startsWith("yukari")) {
                    if (file.startsWith("frostwolf")) {
                        assertEquals(168, LegacyRenderSources.geometry(source, Component.HILT, "blade").luminous().size());
                    }
                    assertNotNull(LegacyModelPartRenderer.fishGuardViews(source, "blade").luminous());
                }
                if (file.startsWith("toyako")) {
                    assertEquals(LegacyRenderSources.Support.PARTIAL, source.support(Component.BLADE));
                    assertNull(NamedBladeRenderPlan.mounted(source, Component.BLADE, target, "blade_fragment"));
                    assertEquals(LegacyRenderSources.Support.UNSUPPORTED, source.support(Component.SAYA));
                } else {
                    assertMount(source, target, Component.SAYA, "sheath");
                }
                if (file.startsWith("murakumo")) {
                    assertTrue(source.mesh().separateHilt);
                    assertMount(source, target, Component.HILT, "blade");
                    var icon = assertMount(source, target, Component.HILT, "item_blade");
                    var faces = LegacyRenderSources.geometry(source, Component.HILT, "item_blade").reference();
                    var matrix = icon.matrix();
                    for (Face face : faces) for (Vertex v : face.vertices) {
                        var point = matrix.transformPosition(new Vector3f(v.x, v.y, v.z));
                        assertTrue(Math.abs(point.x) <= 100 && Math.abs(point.y) <= 100,
                                "Murakumo's grip must fit inside the normal Tetra icon envelope");
                    }
                }
                if (file.startsWith("kirisaya")) {
                    var views = LegacyRenderSources.views(source, Component.BLADE, "blade");
                    assertNull(views.base());
                    assertNotNull(views.luminous());
                }
                if (file.startsWith("fluorescentbar")) {
                    var views = LegacyRenderSources.views(source, Component.BLADE, "blade");
                    assertNotNull(views.base());
                    assertNotNull(views.luminous());
                }
            }
        }
    }

    private static LegacyMeshFrame.Mount assertMount(LegacyRenderSources.Source source, WavefrontObject target,
            Component part, String group) {
        var result = NamedBladeRenderPlan.mounted(source, part, target, group);
        assertNotNull(result, () -> target + "/" + part + "/" + group + " " + source.support(part));
        var mount = result.mount();
        var mapped = mount.matrix().transformPosition(new Vector3f(mount.source().origin()));
        assertTrue(mapped.distance(mount.target().origin()) < .001F);
        return mount;
    }

    private static LegacyRenderSources.Source source(WavefrontObject model, LegacyModelRules rules) {
        return new LegacyRenderSources.Source(new LegacySourceMesh(model, rules, LegacyCalibrationProfile.DEFAULT),
                LegacyRenderSources.triangleCount(model), "", null);
    }

    private static LegacyModelRules rules(String json) {
        return new LegacyModelRules(JsonParser.parseString(json).getAsJsonObject(), LegacyModelAdapter.STANDARD);
    }

    private static WavefrontObject target(String style) throws Exception {
        return model("/assets/blade_tetra/model/modular/alpha9/" + style + "_basic_simple_stable.obj");
    }

    private static WavefrontObject model(String resource) throws Exception {
        try (var stream = NamedLegacyGeometryTest.class.getResourceAsStream(resource)) {
            assertNotNull(stream, resource);
            return new WavefrontObject(resource, stream);
        }
    }

    private static WavefrontObject parse(String obj) {
        return new WavefrontObject("fixture", new ByteArrayInputStream(obj.getBytes(StandardCharsets.UTF_8)));
    }

    private static Face triangle(Vertex a, Vertex b, Vertex c) {
        Face face = new Face();
        face.vertices = new Vertex[]{a, b, c};
        face.textureCoordinates = new TextureCoordinate[]{new TextureCoordinate(0, 0),
                new TextureCoordinate(1, 0), new TextureCoordinate(1, 1)};
        return face;
    }

    private static Vertex vertex(Vector3f vector) {
        return new Vertex(vector.x, vector.y, vector.z);
    }
}
