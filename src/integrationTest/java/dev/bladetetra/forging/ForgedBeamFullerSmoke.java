package dev.bladetetra.forging;

import com.mojang.logging.LogUtils;
import dev.bladetetra.BladeTetra;
import dev.bladetetra.item.ModularSlashBladeItem;
import dev.bladetetra.registry.ModItems;
import java.util.Arrays;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.ToolAction;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import se.mickelus.tetra.items.modular.IModularItem;
import se.mickelus.tetra.module.ModuleRegistry;
import se.mickelus.tetra.module.SchematicRegistry;

/** Runs in the existing forging suite, or alone with -Dblade_tetra.forgedBeamFullerSmoke=true. */
@Mod.EventBusSubscriber(modid = BladeTetra.MOD_ID)
public final class ForgedBeamFullerSmoke {
    private static final String SLOT = ModularSlashBladeItem.FULLER_SLOT;
    private static final String REINFORCED = ModularSlashBladeItem.FULLER_MODULE;
    private static final String LIGHT = ModularSlashBladeItem.LIGHTWEIGHT_FULLER_MODULE;

    @SubscribeEvent
    public static void started(ServerStartedEvent event) {
        if (!Boolean.getBoolean("blade_tetra.forgedBeamFullerSmoke")) return;
        try {
            verify(FakePlayerFactory.getMinecraft(event.getServer().overworld()));
        } catch (Throwable failure) {
            LogUtils.getLogger().error("FORGED_BEAM_FULLER_FAIL", failure);
            throw new IllegalStateException("Forged beam fuller integration failed", failure);
        } finally {
            event.getServer().halt(false);
        }
    }

    static void verify(ServerPlayer player) {
        var item = ModItems.MODULAR_SLASHBLADE.get();
        var blade = item.createDefaultStack();
        var reinforced = SchematicRegistry.getSchematic(id(REINFORCED));
        var light = SchematicRegistry.getSchematic(id(LIGHT));
        check(reinforced != null && light != null, "both fuller schematics are registered");
        check(reinforced.isApplicableForSlot(SLOT, blade) && light.isApplicableForSlot(SLOT, blade),
                "both schematics target the ordinary fuller slot");

        var beam = ForgeRegistries.ITEMS.getValue(id("forged_beam"));
        check(beam != null && beam != Items.AIR, "Tetra registers the beam item");
        var offered = new ItemStack[]{new ItemStack(beam)};
        check(reinforced.isMaterialsValid(blade, SLOT, offered), "reinforced workbench accepts the actual beam");
        check(!light.isMaterialsValid(blade, SLOT, offered), "no new lightweight workbench route");
        for (var wrong : new Item[]{Items.STICK, Items.BLAZE_ROD, Items.BONE, Items.OAK_LOG}) {
            check(!reinforced.isMaterialsValid(blade, SLOT, new ItemStack[]{new ItemStack(wrong, 64)}),
                    "reinforced does not open other rod/wood/bone recipes: " + wrong);
        }
        var hammer = ToolAction.get("hammer_dig");
        int tier = reinforced.getRequiredToolLevel(blade, offered, hammer);
        check(tier > 0 && !reinforced.checkTools(blade, offered, Map.of(hammer, tier - 1))
                        && reinforced.checkTools(blade, offered, Map.of(hammer, tier)),
                "provider's hammer gate still applies");
        var output = reinforced.applyUpgrade(blade, offered, true, SLOT, player);
        check(offered[0].isEmpty(), "consumed a single forged beam");
        var roundTrip = ItemStack.of(output.save(new CompoundTag()));
        check(REINFORCED.equals(item.getModuleFromSlot(roundTrip, SLOT).getKey())
                        && "reinforced_fuller/forged_beam".equals(
                                item.getModuleFromSlot(roundTrip, SLOT).getVariantData(roundTrip).key),
                "saved workbench-produced ItemStack resolves to the exact beam variant");

        for (var key : new String[]{REINFORCED, LIGHT}) {
            var module = ModuleRegistry.instance.getModule(id(key));
            check(module != null, "fuller module is loaded: " + key);
            String shortKey = key.substring(key.indexOf('/') + 1);
            for (var material : new String[]{"iron", "oak", "bone", "forged_beam"}) {
                String variant = shortKey + "/" + material;
                check(Arrays.stream(module.getVariantData()).anyMatch(v -> variant.equals(v.key)),
                        "variant exists without template fallback: " + variant);
                var saved = item.createDefaultStack();
                IModularItem.putModuleInSlot(saved, SLOT, key, key + "_material", variant);
                var loaded = ItemStack.of(saved.save(new CompoundTag()));
                check(variant.equals(item.getModuleFromSlot(loaded, SLOT).getVariantData(loaded).key),
                        "explicit stored variant round-trips: " + variant);
            }
            var recipe = SchematicRegistry.getSchematic(id(key));
            check(recipe.isMaterialsValid(item.createDefaultStack(), SLOT,
                    new ItemStack[]{new ItemStack(Items.IRON_INGOT, 64)}), "old metal route still open: " + key);
        }
        LogUtils.getLogger().info("FORGED_BEAM_FULLER_PASS: one real Tetra beam, hammer tier {}, "
                + "one reinforced outcome, lightweight non-recipe and 8 saved variants verified", tier);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("tetra", path);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }

    private ForgedBeamFullerSmoke() {}
}
