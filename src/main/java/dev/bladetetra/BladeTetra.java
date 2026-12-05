package dev.bladetetra;

import dev.bladetetra.combat.ModComboStates;
import dev.bladetetra.customstyle.CustomStyleScrollRequirement;
import dev.bladetetra.customstyle.CustomStyleCraftingCondition;
import dev.bladetetra.customstyle.CustomStyleCraftingOutcome;
import dev.bladetetra.compat.LegacyFusionRequirement;
import dev.bladetetra.compat.LegacyImprintCraftingCondition;
import dev.bladetetra.compat.LegacyImprintCraftingOutcome;
import dev.bladetetra.compat.SoulFusionRequirement;
import dev.bladetetra.config.ClientVisualConfig;
import dev.bladetetra.config.GameplayConfig;
import dev.bladetetra.network.ModNetwork;
import dev.bladetetra.registry.ModEnchantments;
import dev.bladetetra.registry.ModEntities;
import dev.bladetetra.registry.ModItems;
import dev.bladetetra.registry.ModLootModifiers;
import dev.bladetetra.registry.ModRecipes;
import dev.bladetetra.registry.ModSlashBladeAbilities;
import dev.bladetetra.registry.ModSounds;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import se.mickelus.tetra.craftingeffect.CraftingEffectRegistry;

@Mod(BladeTetra.MOD_ID)
public final class BladeTetra {
    public static final String MOD_ID = "blade_tetra";

    public BladeTetra() {
        SoulFusionRequirement.register();
        CustomStyleScrollRequirement.register();
        dev.bladetetra.compat.LegacyPatternRequirement.register();
        LegacyFusionRequirement.register();

        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        modBus.addListener(BladeTetra::commonSetup);
        modBus.addListener(dev.bladetetra.combat.ProgrammaticFusionHandler::processInterop);
        ModLoadingContext.get().registerConfig(
                ModConfig.Type.SERVER,
                GameplayConfig.SPEC,
                "blade-tetra-server.toml");
        ModLoadingContext.get().registerConfig(
                ModConfig.Type.CLIENT,
                ClientVisualConfig.SPEC,
                "blade-tetra-client.toml");
        dev.bladetetra.export.BladeSealWorkbench.register(modBus);
        ModItems.ITEMS.register(modBus);
        dev.bladetetra.kyouka.WaterMirrorEffect.EFFECTS.register(modBus);
        dev.bladetetra.easteregg.RaikiriThunderArmorEffect.EFFECTS.register(modBus);
        ModEntities.ENTITIES.register(modBus);
        ModItems.CREATIVE_TABS.register(modBus);
        ModLootModifiers.CODECS.register(modBus);
        ModEnchantments.ENCHANTMENTS.register(modBus);
        ModRecipes.SERIALIZERS.register(modBus);
        ModSounds.SOUND_EVENTS.register(modBus);
        ModComboStates.registerHeldDangaku();
        dev.bladetetra.easteregg.SakuraSixthCombo.register();
        dev.bladetetra.easteregg.SakuraDanceCombos.register();
        dev.bladetetra.easteregg.AkatsukiThreadCombos.register();
        ModComboStates.COMBOS.register(modBus);
        ModSlashBladeAbilities.SLASH_ARTS.register(modBus);
        ModSlashBladeAbilities.SPECIAL_EFFECTS.register(modBus);
        ModNetwork.register();
    }

    private static void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            dev.bladetetra.compat.attachments.NativeSocketKashira.register();
            CraftingEffectRegistry.registerConditionType(
                    "blade_tetra:legacy_imprint_slot", LegacyImprintCraftingCondition.class);
            CraftingEffectRegistry.registerEffectType(
                    "blade_tetra:apply_legacy_imprint_identity", LegacyImprintCraftingOutcome.class);
            CraftingEffectRegistry.registerConditionType(
                    "blade_tetra:custom_style_craft", CustomStyleCraftingCondition.class);
            CraftingEffectRegistry.registerEffectType(
                    "blade_tetra:apply_custom_style_spec", CustomStyleCraftingOutcome.class);
        });
    }
}
