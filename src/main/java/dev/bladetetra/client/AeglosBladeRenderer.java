package dev.bladetetra.client;

import com.mojang.logging.LogUtils;
import dev.bladetetra.BladeTetra;
import dev.bladetetra.compat.revelation.RevelationForging;
import dev.bladetetra.visual.MaterialAppearance;
import dev.bladetetra.visual.TetraMaterialVisualResolver;
import mods.flammpfeil.slashblade.client.renderer.model.BladeModelManager;
import mods.flammpfeil.slashblade.client.renderer.model.obj.WavefrontObject;
import mods.flammpfeil.slashblade.event.client.RenderOverrideEvent;
import mods.flammpfeil.slashblade.init.DefaultResources;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;

import java.io.IOException;
import java.util.List;

/** Client-only, optional replacement of the seven native body passes. Never sets a model tag on the stack. */
final class AeglosBladeRenderer {
    private static final Logger LOGGER = LogUtils.getLogger();
    static final ResourceLocation MODEL = id("model/revelation/aeglos/aeglos.obj");
    private static final List<String> REQUIRED_GROUPS = List.of("blade", "sheath", "blade_damaged",
            "blade_fragment", "item_blade", "item_bladens", "item_damaged");
    private static WavefrontObject model;
    private static BladeModelManager modelOwner;
    private static boolean unavailable;

    static boolean apply(RenderOverrideEvent event, String target, boolean luminous) {
        if (unavailable || !LegacyModelPartRenderer.supports(target)
                || DefaultResources.resourceDurabilityTexture.equals(event.getOriginalTexture())
                || !RevelationForging.hasActiveAeglos(event.getStack())) return false;
        var mc = Minecraft.getInstance();
        try {
            if (model == null) {
                modelOwner = BladeModelManager.getInstance();
                var candidate = modelOwner.getModel(MODEL);
                if (candidate == null || candidate == modelOwner.defaultModel
                        || REQUIRED_GROUPS.stream().anyMatch(name -> !LegacyModelPartRenderer.hasFaces(candidate, name))) {
                    throw new IOException("Missing or incomplete native groups in " + MODEL);
                }
                model = candidate;
            }
            var surfaces = AeglosMaterialAtlas.Surfaces.from(MaterialAppearance.fromStack(event.getStack()));
            String key = surfaces.cacheKey(TetraMaterialVisualResolver.revision());
            var texture = MaterialTextureCache.material(key);
            if (texture == null) {
                var atlas = AeglosMaterialAtlas.bake(surfaces, mc.getResourceManager());
                DynamicTexture generated;
                try {
                    generated = new DynamicTexture(atlas);
                } catch (RuntimeException failure) {
                    atlas.close();
                    throw failure;
                }
                texture = id("generated/aeglos_" + MaterialTextureManager.stableTextureHash(key));
                try {
                    mc.getTextureManager().register(texture, generated);
                } catch (RuntimeException failure) {
                    generated.close();
                    throw failure;
                }
                MaterialTextureCache.putMaterial(key, texture, generated, mc);
            }
            if (luminous) {
                // No full-surface glow (including third-party/stock luminous groups showing through silver).
                event.setCanceled(true);
            } else {
                event.setModel(model);
                event.setTexture(texture);
            }
            return true;
        } catch (IOException | RuntimeException failure) {
            // Leave the event untouched so the ordinary modular renderer can take over until the next reload.
            unavailable = true;
            LOGGER.warn("Cannot use Aeglos art; retaining the modular appearance until the next resource reload", failure);
            return false;
        }
    }

    static void clear() {
        // SlashBlade caches missing/unparseable OBJ as its default mesh too.
        // Invalidate just our key, including a previous negative lookup, when resource packs change.
        if (modelOwner != null) modelOwner.cache.invalidate(MODEL);
        modelOwner = null;
        model = null;
        unavailable = false;
        AeglosMaterialAtlas.clear();
    }

    static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(BladeTetra.MOD_ID, path);
    }

    private AeglosBladeRenderer() {}
}
