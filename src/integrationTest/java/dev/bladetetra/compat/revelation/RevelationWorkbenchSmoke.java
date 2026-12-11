package dev.bladetetra.compat.revelation;

import com.mojang.logging.LogUtils;
import dev.bladetetra.item.ModularSlashBladeItem;
import dev.bladetetra.registry.ModItems;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.Arrays;
import java.util.Map;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.ToolAction;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.registries.ForgeRegistries;
import se.mickelus.tetra.module.ItemModuleMajor;
import se.mickelus.tetra.module.SchematicRegistry;
import se.mickelus.tetra.module.schematic.CraftingContext;
import se.mickelus.tetra.module.schematic.UpgradeSchematic;

/** Exercises the same native Tetra schematics and requirements used by the workbench. */
public final class RevelationWorkbenchSmoke {
    private static final String SLOT = ModularSlashBladeItem.BLADE_SLOT;
    private static final String MODULE = ModularSlashBladeItem.BLADE_MODULE;
    private static final ResourceLocation LONGINUS_RECIPE = id("tetra", "slashblade/revelation/longinus");
    private static final ResourceLocation AEGLOS_RECIPE = id("tetra", "slashblade/revelation/aeglos");
    private static final ToolAction HAMMER = ToolAction.get("hammer_dig");

    public record Blades(ItemStack longinus, ItemStack aeglos) {}

    /** Builds a visual sample through the two real workbench outcomes with its chosen materials intact. */
    public static ItemStack craftArtSample(net.minecraft.server.MinecraftServer server, ItemStack blade) {
        var player = FakePlayerFactory.getMinecraft(server.overworld());
        var longinus = SchematicRegistry.getSchematic(LONGINUS_RECIPE);
        var aeglos = SchematicRegistry.getSchematic(AEGLOS_RECIPE);
        var firstKey = id("tetra", "sword/longinus");
        var secondKey = id("tetra", "sword/aeglos");
        var first = craft(longinus, SchematicRegistry.getSchematic(firstKey), player,
                blade, "the_needle", firstKey);
        return craft(aeglos, SchematicRegistry.getSchematic(secondKey), player,
                first, "the_tip_of_the_aeglos", firstKey, secondKey);
    }

    public static Blades verify(ServerStartedEvent event, boolean expectProvider) {
        var level = event.getServer().overworld();
        var player = FakePlayerFactory.getMinecraft(level);
        var item = ModItems.MODULAR_SLASHBLADE.get();
        ItemStack blade = item.createDefaultStack();
        blade.setHoverName(Component.literal("revelation workbench fixture"));
        var module = (ItemModuleMajor) item.getModuleFromSlot(blade, SLOT);
        check(module != null && MODULE.equals(module.getKey()), "test blade uses the ordinary katana module");

        var longinus = SchematicRegistry.getSchematic(LONGINUS_RECIPE);
        var aeglos = SchematicRegistry.getSchematic(AEGLOS_RECIPE);
        if (!expectProvider) {
            check(longinus == null && aeglos == null, "optional data not offered without Revelation");
            for (String stage : new String[]{"longinus", "aeglos"}) {
                var saved = blade.copy();
                String key = stage.equals("longinus") ? RevelationBladeState.LONGINUS : RevelationBladeState.AEGLOS;
                saved.getOrCreateTag().putInt(SLOT + ":" + key, 0);
                saved = roundTrip(saved);
                check(stage.equals(RevelationBladeState.installedStage(saved)), "uninstalled provider leaves recorded " + stage);
                check(module.getImprovement(saved, key) == null
                                && !RevelationForging.hasActiveLonginus(saved) && !RevelationForging.hasActiveAeglos(saved),
                        "uninstalled provider leaves no active stats or art for " + stage);
                module.removeModule(saved);
                check(!RevelationBladeState.hasRecordedImprovement(saved), "removing blade clears inactive " + stage);
            }
            check(!RevelationBladeState.hasRecordedImprovement(blade), "separate original stack unchanged");
            LogUtils.getLogger().info("REVELATION_WORKBENCH_ABSENT_PASS: absent schematics, inactive record, blade removal");
            return null;
        }

        check(longinus != null && aeglos != null, "both optional workbench schematics are registered");
        var nativeLonginus = SchematicRegistry.getSchematic(id("tetra", "sword/longinus"));
        var nativeAeglos = SchematicRegistry.getSchematic(id("tetra", "sword/aeglos"));
        check(nativeLonginus != null && nativeAeglos != null, "original Revelation schematics still registered");
        check(!nativeLonginus.isApplicableForSlot(SLOT, blade) && !nativeAeglos.isApplicableForSlot(SLOT, blade),
                "original recipes not broadened; compatibility recipes have their own IDs");
        var longinusKey = id("tetra", "sword/longinus");
        var aeglosKey = id("tetra", "sword/aeglos");
        check(longinus.isApplicableForSlot(SLOT, blade) && aeglos.isApplicableForSlot(SLOT, blade),
                "both upgrades use the blade slot");
        check(!longinus.matchesRequirements(context(player, blade)), "Longinus requires its original scroll");
        check(SchematicRegistry.getSchematic(LONGINUS_RECIPE.getPath()) == longinus,
                "workbench selection resolves the compatibility recipe path");
        check(Arrays.asList(SchematicRegistry.getSchematics(context(player, blade, longinusKey))).contains(longinus),
                "original scroll unlock key surfaces the compatibility recipe in the workbench list");
        check(!aeglos.matchesRequirements(context(player, blade, longinusKey, aeglosKey)), "no shortcut to Aeglos");

        var originalMaterial = blade.getOrCreateTag().getString(MODULE + "_material");
        var first = craft(longinus, nativeLonginus, player, blade, "the_needle", longinusKey);
        check("longinus".equals(RevelationBladeState.installedStage(first)), "Longinus installed as level zero");
        check(RevelationForging.hasActiveLonginus(first) && !RevelationForging.hasActiveAeglos(first),
                "only Longinus art is selected after the first refinement");
        check(!longinus.matchesRequirements(context(player, first, longinusKey)), "cannot apply first stage twice");
        check(!aeglos.matchesRequirements(context(player, first, longinusKey)), "Aeglos requires its own scroll");
        check(MODULE.equals(first.getOrCreateTag().getString(SLOT)), "Longinus kept the module");
        var second = craft(aeglos, nativeAeglos, player, first, "the_tip_of_the_aeglos", longinusKey, aeglosKey);
        check("aeglos".equals(RevelationBladeState.installedStage(second)), "Aeglos installed as level zero");
        check(RevelationForging.hasActiveAeglos(second) && !RevelationForging.hasActiveLonginus(second),
                "only Aeglos art is selected after the second refinement");
        check(!second.getOrCreateTag().contains(SLOT + ":" + RevelationBladeState.LONGINUS),
                "Aeglos upgrade removed the prior same-group stage");
        check(!longinus.matchesRequirements(context(player, second, longinusKey, aeglosKey)), "no downgrade path");
        check(!aeglos.matchesRequirements(context(player, second, longinusKey, aeglosKey)), "cannot apply Aeglos twice");
        check(MODULE.equals(second.getOrCreateTag().getString(SLOT))
                        && originalMaterial.equals(second.getOrCreateTag().getString(MODULE + "_material"))
                        && second.getHoverName().getString().equals(blade.getHoverName().getString()),
                "workbench kept module, material and custom name");
        var reopened = roundTrip(second);
        check("aeglos".equals(RevelationBladeState.installedStage(reopened))
                        && module.getImprovement(reopened, RevelationBladeState.AEGLOS) != null,
                "Aeglos survives ItemStack save and restore with its definition");
        module.removeModule(reopened);
        check(!RevelationBladeState.hasRecordedImprovement(reopened), "blade replacement cannot inherit the stage");
        LogUtils.getLogger().info("REVELATION_WORKBENCH_PRESENT_PASS: scroll gates, native costs, both stages, replacement and NBT");
        return new Blades(first, second);
    }

    private static ItemStack craft(UpgradeSchematic recipe, UpgradeSchematic original, ServerPlayer player,
            ItemStack blade, String ingredient, ResourceLocation... unlocks) {
        var material = ForgeRegistries.ITEMS.getValue(id("goety_revelation", ingredient));
        check(material != null && material != Items.AIR, "original material is registered: " + ingredient);
        var offered = new ItemStack[]{new ItemStack(material)};
        check(recipe.matchesRequirements(context(player, blade, unlocks)), "unlocked stage offered: " + ingredient);
        check(recipe.isMaterialsValid(blade, SLOT, offered), "original recipe material accepted");
        check(!recipe.isMaterialsValid(blade, SLOT, new ItemStack[]{new ItemStack(Items.IRON_INGOT)}),
                "unrelated ingredient rejected");
        int nativeTier = original.getRequiredToolLevel(blade, offered, HAMMER);
        check(nativeTier > 0 && nativeTier == recipe.getRequiredToolLevel(blade, offered, HAMMER),
                "requires the same hammer tier as the provider");
        check(!recipe.checkTools(blade, offered, Map.of(HAMMER, nativeTier - 1))
                        && recipe.checkTools(blade, offered, Map.of(HAMMER, nativeTier)),
                "workbench rejects a weaker hammer and accepts the provider tier");
        check(offered[0].getCount() == 1, "validating a failed hammer check did not consume material");
        ItemStack output = recipe.applyUpgrade(blade, offered, true, SLOT, player);
        check(offered[0].isEmpty(), "working recipe consumed exactly one provider item");
        return output;
    }

    private static CraftingContext context(ServerPlayer player, ItemStack blade, ResourceLocation... unlocks) {
        var pos = player.blockPosition();
        return new CraftingContext(player.level(), pos, player.level().getBlockState(pos), player, blade, SLOT, unlocks);
    }

    private static ItemStack roundTrip(ItemStack blade) {
        return ItemStack.of(blade.save(new CompoundTag()));
    }

    private static ResourceLocation id(String namespace, String path) {
        return ResourceLocation.fromNamespaceAndPath(namespace, path);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new IllegalStateException("Revelation workbench: " + message);
    }

    private RevelationWorkbenchSmoke() {}
}
