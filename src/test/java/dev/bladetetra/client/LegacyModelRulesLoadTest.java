package dev.bladetetra.client;

import dev.bladetetra.forging.LegacyImprintKind;
import dev.bladetetra.forging.LegacyModelAdapter;
import dev.bladetetra.forging.LegacyModelAdapter.Axis;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LegacyModelRulesLoadTest {
    private static final String BASE = "bladetetra/legacy_models/model/katana.obj";
    private static final String VARIANT = BASE + "/test_blades/named/moon.json";

    // Deliberately different namespaces: settings belong to the OBJ's namespace,
    // while the variant path carries the named blade's namespace.
    private static final LegacyImprintKind BLADE = new LegacyImprintKind(
            "moon", new ResourceLocation("test_blades", "named/moon"),
            new ResourceLocation("test_models", "model/katana.obj"),
            new ResourceLocation("test_models", "model/katana.png"),
            "minecraft:iron_ingot", null, 4, 100, null, List.of());

    @TempDir Path temp;

    @Test
    void resourcePackPriorityAndNamedOverrideKeepUnspecifiedBaseFields() throws Exception {
        var lower = temp.resolve("lower");
        var upper = temp.resolve("upper");
        setting(lower, BASE + ".json", """
                {"axis":"z","unit_scale":1.5,"reversed":true,"blade_groups":["base_edge"]}
                """);
        setting(lower, VARIANT, """
                {"axis":"x","blade_groups":["shadowed"]}
                """);
        setting(upper, VARIANT, """
                {"axis":"y","blade_groups":[]}
                """);

        var rules = load(lower, upper);
        assertEquals(Axis.Y, rules.explicitAxis());
        assertTrue(rules.reversed());
        assertEquals(1.5F, rules.unitScale());
        assertEquals(List.of(), rules.groups("blade_groups", List.of("automatic_edge")),
                "an explicitly empty channel is not a request for the automatic default");
    }

    @Test
    void malformedAndOversizedVariantsCannotDiscardAValidBase() throws Exception {
        var pack = temp.resolve("pack");
        setting(pack, BASE + ".json", """
                {"axis":"z","unit_scale":1.5,"blade_groups":["base_edge"]}
                """);

        for (String rejected : List.of(
                "{",
                "{\"axis\":\"y\",\"blade_anchor\":[1,2]}",
                " ".repeat(32_768) + "{\"axis\":\"y\"}")) {
            setting(pack, VARIANT, rejected);
            var rules = load(pack);
            assertEquals(Axis.Z, rules.explicitAxis());
            assertEquals(1.5F, rules.unitScale());
            assertEquals(List.of("base_edge"), rules.groups("blade_groups", List.of()));
        }
    }

    private void setting(Path pack, String name, String contents) throws IOException {
        var file = pack.resolve("assets/test_models").resolve(name);
        Files.createDirectories(file.getParent());
        Files.writeString(file, contents);
    }

    private LegacyModelRules load(Path... packs) throws Exception {
        // This test exercises the real client resource manager, but not Forge
        // mod discovery. Scope the otherwise process-global legacy cache.
        var cache = LegacyModelAdapter.class.getDeclaredField("adapters");
        cache.setAccessible(true);
        synchronized (LegacyModelAdapter.class) {
            Object previous = cache.get(null);
            cache.set(null, Map.of());
            try (var resources = new MultiPackResourceManager(PackType.CLIENT_RESOURCES,
                    java.util.Arrays.stream(packs)
                            .<net.minecraft.server.packs.PackResources>map(
                                    path -> new PathPackResources(path.getFileName().toString(), path, false))
                            .toList())) {
                return LegacyModelRules.load(resources, BLADE);
            } finally {
                cache.set(null, previous);
            }
        }
    }
}
