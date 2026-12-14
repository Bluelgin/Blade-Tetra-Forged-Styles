package dev.bladetetra.client;

import dev.bladetetra.forging.LegacyCalibrationProfile;
import mods.flammpfeil.slashblade.client.renderer.model.obj.WavefrontObject;
import mods.flammpfeil.slashblade.event.client.RenderOverrideEvent;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static dev.bladetetra.client.LegacyModelPartRenderer.faces;
import static org.junit.jupiter.api.Assertions.*;

class NamedChargeEffectTest {
    @AfterEach
    void clear() {
        NamedChargeEffect.clear();
        NamedBladeRenderPlan.clear();
        LegacyRenderSources.clear();
    }

    @Test
    void nativeEventKeepsItsAnimatedPassAndHonorsAnEarlierOverride() throws Exception {
        var raw = stock();
        var authored = model("/assets/blade_tetra/model/revelation/aeglos/aeglos.obj");
        var texture = ResourceLocation.fromNamespaceAndPath("minecraft", "textures/entity/creeper/creeper_armor.png");
        var event = new RenderOverrideEvent(null, raw, "effect", texture, null, null, 73, ignored -> null, false);
        var animated = event.getGetRenderType();
        NamedChargeEffect.apply(event, authored);
        assertSame(authored, event.getModel());
        assertTrue(faces(event.getModel(), "effect").isEmpty());
        assertSame(texture, event.getTexture());
        assertSame(animated, event.getGetRenderType());
        assertEquals("effect", event.getTarget());
        assertEquals(73, event.getPackedLightIn());
        assertFalse(event.isEnableEffect());
        assertFalse(event.isCanceled());

        NamedChargeEffect.apply(event, raw);
        assertSame(authored, event.getModel());
        event.setModel(raw);
        event.setTarget("blade");
        NamedChargeEffect.apply(event, authored);
        assertSame(raw, event.getModel());
        var other = new RenderOverrideEvent(null, raw, "effect",
                ResourceLocation.fromNamespaceAndPath("addon", "other.png"), null, null, 73, animated, false);
        NamedChargeEffect.apply(other, authored);
        assertSame(raw, other.getModel());
    }

    @Test
    void mixedNamedAndVerifiedStockUseTheFinalSurfaceBeforeAtlasPacking() throws Exception {
        var raw = stock();
        var blade = source("yamato");
        for (String name : new String[]{"agito", "dios/dios"}) {
            var plan = NamedSheathRender.resolve(blade, source(name), raw);
            assertEquals(name.equals("agito") ? NamedSheathRender.Selection.NAMED
                    : NamedSheathRender.Selection.VERIFIED_FALLBACK, plan.selection());
            var mounted = faces(plan.replacement().base(), "sheath");
            var charge = NamedChargeEffect.faces(raw, plan, null);
            assertFalse(charge.isEmpty());
            assertEquals(mounted, charge);
            assertNotEquals(faces(raw, "effect"), charge);
            var view = RuntimeWavefrontViewFactory.create("effect", charge);
            var result = faces(view, "effect");
            assertEquals(mounted.size(), result.size());
            for (int i = 0; i < result.size(); i++) for (int j = 0; j < 3; j++) {
                var expected = mounted.get(i);
                var actual = result.get(i);
                assertEquals(expected.vertices[j].x, actual.vertices[j].x);
                assertEquals(expected.vertices[j].y, actual.vertices[j].y);
                assertEquals(expected.vertices[j].z, actual.vertices[j].z);
                assertEquals(expected.textureCoordinates[j].u, actual.textureCoordinates[j].u, 1e-6F);
                assertEquals(expected.textureCoordinates[j].v, actual.textureCoordinates[j].v, 1e-6F);
            }
        }
    }

    @Test
    void nativeEffectsRemainNativeAndMissingGroupsAreNotInvented() throws Exception {
        var raw = stock();
        var missing = new LegacyRenderSources.Source(null, 0, "missing", LegacyRenderSources.Support.MISSING_RESOURCE);
        var unavailable = NamedSheathRender.resolve(missing, missing, raw);
        assertEquals(faces(raw, "effect"), NamedChargeEffect.faces(raw, unavailable, null));
        var fish = model("/assets/blade_tetra/model/modular/salty_fish/fish_saya_short.obj");
        assertEquals(faces(fish, "sheath"), NamedChargeEffect.fishFaces(raw, fish, null));
        assertEquals(faces(raw, "effect"), NamedChargeEffect.fishFaces(raw, null, null));
        assertTrue(NamedChargeEffect.fishFaces(fish, fish, null).isEmpty());
        var plan = NamedSheathRender.resolve(source("yamato"), source("agito"), raw);
        assertTrue(NamedChargeEffect.faces(fish, plan, null).isEmpty());
    }

    @Test
    void glowOnlyFallsBackToTheVisibleLayerAndDoesNotDoubleAnOrdinaryShell() throws Exception {
        var raw = stock();
        var base = faces(raw, "sheath");
        var glow = RuntimeWavefrontViewFactory.create("sheath_luminous", base.subList(0, 1));
        for (var view : new WavefrontObject[]{null, raw}) {
            var layers = new LegacyRenderSources.Views(view, glow, 0);
            var plan = new NamedSheathRender.Plan(NamedSheathRender.Selection.NAMED, layers);
            assertEquals(view == null ? faces(glow, "sheath_luminous") : base,
                    NamedChargeEffect.faces(raw, plan, null));
        }
    }

    private static LegacyRenderSources.Source source(String name) throws Exception {
        var obj = model("/assets/slashblade/model/named/" + name + ".obj");
        return new LegacyRenderSources.Source(new LegacySourceMesh(obj, LegacyModelRules.AUTOMATIC,
                LegacyCalibrationProfile.DEFAULT), LegacyRenderSources.triangleCount(obj), "", null);
    }

    private static WavefrontObject stock() throws Exception {
        return model("/assets/blade_tetra/model/modular/alpha9/orthodox_basic_simple_wrapped.obj");
    }

    private static WavefrontObject model(String path) throws Exception {
        try (var stream = NamedChargeEffectTest.class.getResourceAsStream(path)) {
            assertNotNull(stream, path);
            return new WavefrontObject(path, stream);
        }
    }
}
