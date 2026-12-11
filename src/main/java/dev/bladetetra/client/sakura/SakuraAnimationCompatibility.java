package dev.bladetetra.client.sakura;

import dev.bladetetra.BladeTetra;
import dev.bladetetra.easteregg.SakuraDanceCombos;
import dev.bladetetra.easteregg.SakuraSixthCombo;
import mods.flammpfeil.slashblade.compat.playerAnim.PlayerAnimationOverrider;
import mods.flammpfeil.slashblade.registry.ComboStateRegistry;
import mods.flammpfeil.slashblade.registry.combo.ComboState;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

import java.util.Map;

/** Optional public upstream animation-map alias; native MMD works without Player Animator. */
@Mod.EventBusSubscriber(modid=BladeTetra.MOD_ID,value=Dist.CLIENT,bus=Mod.EventBusSubscriber.Bus.MOD)
public final class SakuraAnimationCompatibility {
    @SubscribeEvent public static void setup(FMLClientSetupEvent e) {
        e.enqueueWork(()-> {if(ModList.get().isLoaded("playeranimator")) Native.install();});
    }
    private static final class Native {
        static void install() {
            installAliases(PlayerAnimationOverrider.getInstance().getAnimation());
        }

        // Older SlashBlade stores animations directly; 1.9.67 stores factories.
        private static <T> void installAliases(Map<ResourceLocation, T> animations) {
            copyAlias(animations, ComboStateRegistry.COMBO_B6.getId(), SakuraSixthCombo.SIXTH.getId());
            for (int stage = 1; stage <= 6; stage++) {
                ResourceLocation nativeId = ComboState.getRegistryKey(SakuraDanceCombos.nativeNode(stage));
                copyAlias(animations, nativeId, SakuraDanceCombos.id(stage));
            }
        }

        private static <T> void copyAlias(Map<ResourceLocation, T> animations, ResourceLocation source,
                                          ResourceLocation alias) {
            T animation = animations.get(source);
            if (animation != null) {
                animations.put(alias, animation);
            }
        }
    }
    private SakuraAnimationCompatibility() {}
}
