package dev.bladetetra.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import dev.bladetetra.visual.SayaPresetSkin;
import java.io.IOException;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.ResourceManager;

/** Two compositions for the long, visible V2 saya cheeks. Every other preset retains its ordinary loader. */
final class OrdinarySayaArtwork {
    private OrdinarySayaArtwork() {}

    static boolean hasComposition(boolean polishedOrdinary, SayaPresetSkin preset) {
        return polishedOrdinary && (preset == SayaPresetSkin.SEIGAIHA || preset == SayaPresetSkin.SAKURA);
    }

    /** The topmost source across both paths wins. An unrecognised precedence never masks the old path. */
    static boolean prefersAlternate(String original, String alternate, List<String> lowToHigh) {
        if (original.equals(alternate)) return true;
        int old = lowToHigh.lastIndexOf(original);
        return old >= 0 && lowToHigh.lastIndexOf(alternate) > old;
    }

    static NativeImage load(ResourceManager resources, SayaPresetSkin preset, boolean polishedOrdinary) {
        if (hasComposition(polishedOrdinary, preset)) {
            var original = resources.getResource(preset.textureLocation());
            var id = ResourceLocation.fromNamespaceAndPath(preset.textureLocation().getNamespace(),
                    "textures/saya_skins/ordinary_v2/" + preset.serializedName() + ".png");
            var alt = resources.getResource(id);
            if (original.isPresent() && alt.isPresent()) {
                String from = original.get().sourcePackId(), to = alt.get().sourcePackId();
                if (from.equals(to) || prefersAlternate(from, to, resources.listPacks().map(PackResources::packId).toList())) {
                    try (var stream = alt.get().open()) {
                        return NativeImage.read(stream);
                    } catch (IOException | RuntimeException badOptionalSkin) {
                        LogUtils.getLogger().warn("Invalid optional ordinary saya composition {}; using {}", id, preset.textureLocation(), badOptionalSkin);
                    }
                }
            }
        }
        return MaterialTextureManager.loadPresetSaya(resources, preset);
    }
}
