package dev.bladetetra.client;

import com.mojang.logging.LogUtils;
import dev.bladetetra.BladeTetra;
import dev.bladetetra.compat.revelation.RevelationForging;
import dev.bladetetra.visual.TetraMaterialVisualResolver;
import mods.flammpfeil.slashblade.client.renderer.model.BladeModelManager;
import mods.flammpfeil.slashblade.client.renderer.model.obj.WavefrontObject;
import mods.flammpfeil.slashblade.event.client.RenderOverrideEvent;
import mods.flammpfeil.slashblade.init.DefaultResources;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;

import java.io.IOException;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;

/** Client-only, optional replacement of the seven native body passes. Never sets a model tag on the stack. */
final class AeglosBladeRenderer {
    private static final Logger LOGGER = LogUtils.getLogger();
    enum Form {
        AEGLOS("aeglos"), LONGINUS("longinus");

        final String name;
        final ResourceLocation model;

        Form(String name) {
            this.name = name;
            this.model = asset(".obj");
        }

        ResourceLocation asset(String suffix) {
            return ResourceLocation.fromNamespaceAndPath(BladeTetra.MOD_ID, "model/revelation/" + name + "/" + name + suffix);
        }
    }

    static final ResourceLocation MODEL = Form.AEGLOS.model;
    private static final List<String> REQUIRED_GROUPS = List.of("blade", "sheath", "blade_damaged",
            "blade_fragment", "item_blade", "item_bladens", "item_damaged");
    private static final Map<Form, WavefrontObject> MODELS = new EnumMap<>(Form.class);
    private static final EnumSet<Form> UNAVAILABLE = EnumSet.noneOf(Form.class);
    private static BladeModelManager modelOwner;

    private static Form activeForm(ItemStack stack) {
        if (RevelationForging.hasActiveAeglos(stack)) return Form.AEGLOS;
        if (RevelationForging.hasActiveLonginus(stack)) return Form.LONGINUS;
        return null;
    }

    // The separate charge draw follows the body draw. Never load an optional
    // model for the effect alone, especially if the body fell back to modular art.
    static WavefrontObject activeBody(ItemStack stack) {
        if (MODELS.isEmpty()) return null;
        var form = activeForm(stack);
        return form == null || UNAVAILABLE.contains(form) ? null : MODELS.get(form);
    }

    static boolean apply(RenderOverrideEvent event, String target, boolean luminous) {
        if (!LegacyModelPartRenderer.supports(target)
                || DefaultResources.resourceDurabilityTexture.equals(event.getOriginalTexture())) return false;
        var stack = event.getStack();
        var form = activeForm(stack);
        if (form == null || UNAVAILABLE.contains(form)) return false;
        var mc = Minecraft.getInstance();
        try {
            WavefrontObject model = MODELS.get(form);
            if (model == null) {
                modelOwner = BladeModelManager.getInstance();
                var candidate = modelOwner.getModel(form.model);
                if (candidate == null || candidate == modelOwner.defaultModel
                        || REQUIRED_GROUPS.stream().anyMatch(name -> !LegacyModelPartRenderer.hasFaces(candidate, name))) {
                    throw new IOException("Missing or incomplete native groups in " + form.model);
                }
                model = candidate;
                MODELS.put(form, model);
            }
            if (luminous) {
                // There is no full-surface glow to draw and no texture is needed for this pass.
                event.setCanceled(true);
                return true;
            }
            var surfaces = AeglosMaterialAtlas.Surfaces.from(stack);
            String key = surfaces.cacheKey(form, TetraMaterialVisualResolver.revision());
            var texture = MaterialTextureCache.material(key);
            if (texture == null) {
                var atlas = AeglosMaterialAtlas.bake(form, surfaces, mc.getResourceManager());
                DynamicTexture generated;
                try {
                    generated = new DynamicTexture(atlas);
                } catch (RuntimeException failure) {
                    atlas.close();
                    throw failure;
                }
                texture = id("generated/" + form.name + "_" + MaterialTextureManager.stableTextureHash(key));
                try {
                    mc.getTextureManager().register(texture, generated);
                } catch (RuntimeException failure) {
                    generated.close();
                    throw failure;
                }
                MaterialTextureCache.putMaterial(key, texture, generated, mc);
            }
            event.setModel(model);
            event.setTexture(texture);
            return true;
        } catch (IOException | RuntimeException failure) {
            // Leave the event untouched so the ordinary modular renderer can take over until the next reload.
            UNAVAILABLE.add(form);
            LOGGER.warn("Cannot use {} art; retaining the modular appearance until the next resource reload", form.name, failure);
            return false;
        }
    }

    static void clear() {
        // SlashBlade caches missing/unparseable OBJ as its default mesh too.
        // Invalidate just our key, including a previous negative lookup, when resource packs change.
        if (modelOwner != null) {
            for (Form form : Form.values()) modelOwner.cache.invalidate(form.model);
        }
        modelOwner = null;
        MODELS.clear();
        UNAVAILABLE.clear();
        AeglosMaterialAtlas.clear();
    }

    static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(BladeTetra.MOD_ID, path);
    }

    private AeglosBladeRenderer() {}
}
