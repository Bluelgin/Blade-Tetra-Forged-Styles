package dev.btsealed.runtime;

import mods.flammpfeil.slashblade.item.ItemSlashBlade;
import mods.flammpfeil.slashblade.registry.SlashBladeItems;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.LogicalSide;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = PortableBladeRuntime.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class PortableClient {
    @SubscribeEvent
    public static void registerReloadListener(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(PortableProfiles.clientListener());
    }

    @Mod.EventBusSubscriber(modid = PortableBladeRuntime.ID, value = Dist.CLIENT)
    public static final class ForgeEvents {
        @SubscribeEvent
        public static void tooltip(ItemTooltipEvent event) {
            var stack = event.getItemStack();
            if (!stack.is(SlashBladeItems.SLASHBLADE.get())) return;
            stack.getCapability(ItemSlashBlade.BLADESTATE).ifPresent(state -> {
                String key = state.getTranslationKey();
                if (!key.startsWith("item.bt_export_") || !key.endsWith(".sealed_blade")) return;
                if (SealedFusionSources.DISPATCHER.equals(state.getSlashArtsKey())) {
                    var profile = PortableProfiles.forBlade(stack, LogicalSide.CLIENT);
                    if (profile != null && profile.fusion() != null) replaceFusionName(event, profile.fusion());
                }
                String lore = key + ".lore";
                if (I18n.exists(lore)) {
                    for (var line : Minecraft.getInstance().font.split(
                            Component.translatable(lore), 220)) {
                        StringBuilder displayed = new StringBuilder();
                        line.accept((index, style, codepoint) -> {
                            displayed.appendCodePoint(codepoint);
                            return true;
                        });
                        event.getToolTip().add(Component.literal(displayed.toString()).withStyle(ChatFormatting.GRAY));
                    }
                }
            });
        }

        private static void replaceFusionName(ItemTooltipEvent event, NativeFusionEngine.Pair fusion) {
            String lineKey = "slashblade.tooltip.slash_art";
            Component name = Component.translatable("name.bt_export_runtime.fusion.format",
                    artName(fusion.releaseAbility()), artName(fusion.responseAbility()));
            Component replacement = Component.translatable(lineKey, name).withStyle(ChatFormatting.GRAY);
            var tooltip = event.getToolTip();
            for (int i = 0; i < tooltip.size(); i++) {
                if (tooltip.get(i).getContents() instanceof TranslatableContents contents
                        && lineKey.equals(contents.getKey())) {
                    tooltip.set(i, replacement);
                    return;
                }
            }
            tooltip.add(replacement);
        }

        private static Component artName(ResourceLocation id) {
            String key = Util.makeDescriptionId("slash_art", id);
            String path = id.getPath();
            String label = path.substring(path.lastIndexOf('/') + 1).replace('_', ' ').replace('-', ' ').strip();
            if (label.isEmpty()) return Component.translatable("name.bt_export_runtime.fusion.unknown_art");
            String fallback = Character.toUpperCase(label.charAt(0)) + label.substring(1);
            return Component.translatableWithFallback(key, fallback);
        }

        @SubscribeEvent
        public static void attack(InputEvent.InteractionKeyMappingTriggered event) {
            var player = Minecraft.getInstance().player;
            if (event.isAttack() && player != null && PortableDangakuSpin.ownsCombo(player)) {
                event.setCanceled(true);
                event.setSwingHand(false);
            }
        }
    }

    private PortableClient() {}
}
