package dev.bladetetra.compat.revelation;

import com.google.common.collect.ImmutableMultimap;
import dev.bladetetra.item.ModularSlashBladeItem;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.ToolAction;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.common.TierSortingRegistry;
import se.mickelus.tetra.data.DataManager;
import se.mickelus.tetra.module.ItemModuleMajor;
import se.mickelus.tetra.module.data.EffectData;
import se.mickelus.tetra.module.data.ImprovementData;
import se.mickelus.tetra.module.data.ModuleData;
import se.mickelus.tetra.module.schematic.OutcomeDefinition;
import se.mickelus.tetra.module.schematic.SchematicDefinition;
import se.mickelus.tetra.module.schematic.SchematicType;
import se.mickelus.tetra.module.schematic.UniqueOutcomeDefinition;
import se.mickelus.tetra.module.schematic.requirement.LockedRequirement;
import se.mickelus.tetra.util.TierHelper;

import java.util.Arrays;
import java.util.Map;

/** Adapts the provider's normal Tetra sword progression to one Blade Tetra major slot. */
public final class RevelationForging {
    // Keep the original shared data ID for existing packs and saves.
    static final ResourceLocation STAGES = new ResourceLocation("blade_tetra", "revelation/katana");
    static final String STAGE_GROUP = "blade_tetra/revelation/blade_stage";
    private static final ResourceLocation MAX_HAMMER = tetra("maxed_forge_hammer");
    private static final ToolAction HAMMER_DIG = ToolAction.get("hammer_dig");

    /** A saved stage survives provider removal, but only a live, resolved stage can select its appearance. */
    public static boolean hasActiveAeglos(ItemStack stack) {
        return hasActiveStage(stack, "aeglos", RevelationBladeState.AEGLOS);
    }

    public static boolean hasActiveLonginus(ItemStack stack) {
        return hasActiveStage(stack, "longinus", RevelationBladeState.LONGINUS);
    }

    private static boolean hasActiveStage(ItemStack stack, String stage, String improvementId) {
        if (!stage.equals(RevelationBladeState.installedStage(stack)) || !providerLoaded()
                || !(stack.getItem() instanceof ModularSlashBladeItem item)) return false;
        if (!(item.getModuleFromSlot(stack, ModularSlashBladeItem.BLADE_SLOT) instanceof ItemModuleMajor module)
                || !ModularSlashBladeItem.BLADE_SLOT.equals(module.getSlot())) return false;
        var improvement = module.getImprovement(stack, improvementId);
        return improvement != null && improvement.level == 0 && STAGE_GROUP.equals(improvement.group);
    }

    static boolean isBladeModule(ResourceLocation key, ModuleData data) {
        return "tetra".equals(key.getNamespace()) && key.getPath().startsWith("slashblade/")
                && data.slots.length == 1 && ModularSlashBladeItem.BLADE_SLOT.equals(data.slots[0]);
    }

    public static ModuleData attach(ResourceLocation key, ModuleData blade) {
        if (!isBladeModule(key, blade) || !providerLoaded()) return blade;
        return attachStages(blade, DataManager.instance.improvementData.getData());
    }

    static ModuleData attachStages(ModuleData blade, Map<ResourceLocation, ImprovementData[]> improvements) {
        // RevelationFix adds sword/gr_blade/ to tetra:sword/basic_blade. The cataclysm
        // folder has stronger effects for a different base module and is not a fallback.
        var longinus = originalImprovement(improvements, Stage.LONGINUS);
        var aeglos = originalImprovement(improvements, Stage.AEGLOS);
        if (longinus == null || aeglos == null) return blade;
        improvements.put(STAGES, new ImprovementData[]{
                copyStats(longinus, Stage.LONGINUS), copyStats(aeglos, Stage.AEGLOS)
        });
        if (Arrays.asList(blade.improvements).contains(STAGES)) return blade;
        var adapted = blade.shallowCopy();
        adapted.improvements = Arrays.copyOf(blade.improvements, blade.improvements.length + 1);
        adapted.improvements[blade.improvements.length] = STAGES;
        return adapted;
    }

    public static void adapt(Map<ResourceLocation, SchematicDefinition> definitions) {
        if (!providerLoaded() || DataManager.instance.improvementData.getData(STAGES) == null) return;
        var tier = TierSortingRegistry.byName(MAX_HAMMER);
        // Tetra tool data decodes a vanilla/Forge tier as its ordered index plus one.
        int hammerLevel = tier == null ? 0 : TierHelper.getIndex(tier) + 1;
        var longinus = findOutcome(definitions.get(Stage.LONGINUS.scroll), Stage.LONGINUS, hammerLevel);
        var aeglos = findOutcome(definitions.get(Stage.AEGLOS.scroll), Stage.AEGLOS, hammerLevel);
        if (longinus == null || aeglos == null) return;
        // Rebuild from loaded data on both sides; never alter the provider's original recipes.
        for (var stage : Stage.values()) {
            var source = definitions.get(stage.scroll);
            definitions.putIfAbsent(stage.schematic, alias(source, stage, stage == Stage.LONGINUS ? longinus : aeglos));
        }
    }

    static SchematicDefinition alias(SchematicDefinition source, Stage stage, OutcomeDefinition sourceOutcome) {
        var alias = new SchematicDefinition();
        alias.key = stage.schematic.getPath();
        alias.localizationKey = source.localizationKey == null ? source.key : source.localizationKey;
        alias.displayType = SchematicType.improvement;
        alias.slots = new String[]{ModularSlashBladeItem.BLADE_SLOT};
        alias.keySuffixes = new String[]{""};
        alias.materialSlotCount = 1;
        alias.rarity = source.rarity;
        alias.glyph = source.glyph;
        alias.sources = source.sources;

        var locked = new LockedRequirement();
        locked.key = stage.scroll;
        alias.requirement = context -> context.targetStack.getItem() instanceof ModularSlashBladeItem
                && ModularSlashBladeItem.BLADE_SLOT.equals(context.slot)
                && context.targetMajorModule != null
                && ModularSlashBladeItem.BLADE_SLOT.equals(context.targetMajorModule.getSlot())
                && context.targetMajorModule.acceptsImprovementLevel(stage.improvement, 0)
                && locked.test(context)
                && stage.allows(RevelationBladeState.installedStage(context.targetStack));

        var outcome = new UniqueOutcomeDefinition();
        outcome.material = sourceOutcome.material;
        outcome.materialSlot = sourceOutcome.materialSlot;
        outcome.requiredTools = sourceOutcome.requiredTools;
        outcome.experienceCost = sourceOutcome.experienceCost;
        outcome.hidden = sourceOutcome.hidden;
        outcome.improvements = Map.of(stage.improvement, 0);
        // No moduleKey or moduleVariant: the original blade, material and SA do not change.
        alias.outcomes = new OutcomeDefinition[]{outcome};
        return alias;
    }

    private static OutcomeDefinition findOutcome(SchematicDefinition source, Stage stage, int hammerLevel) {
        if (source == null || source.displayType != SchematicType.improvement || source.outcomes == null
                || source.materialSlotCount != 1 || hammerLevel <= 0) return null;
        var ingredient = ForgeRegistries.ITEMS.getValue(stage.material);
        if (ingredient == null || !stage.material.equals(ForgeRegistries.ITEMS.getKey(ingredient))) return null;
        return Arrays.stream(source.outcomes).filter(outcome -> outcome instanceof UniqueOutcomeDefinition
                && outcome.moduleKey == null && outcome.materialSlot == 0 && outcome.material != null
                && outcome.material.count == 1 && outcome.requiredTools != null
                && outcome.requiredTools.getLevel(HAMMER_DIG) == hammerLevel
                && outcome.improvements != null && Integer.valueOf(0).equals(outcome.improvements.get(stage.originalKey)))
                .filter(outcome -> {
                    var items = outcome.material.getApplicableItemStacks();
                    return items.length == 1 && items[0].is(ingredient);
                })
                .findFirst().orElse(null);
    }

    private static ImprovementData originalImprovement(Map<ResourceLocation, ImprovementData[]> improvements, Stage stage) {
        var entries = improvements.get(stage.sourceData);
        if (entries == null) return null;
        return Arrays.stream(entries).filter(entry -> entry != null && stage.originalKey.equals(entry.key)
                && entry.level == 0 && entry.attributes != null && entry.effects != null).findFirst().orElse(null);
    }

    private static ImprovementData copyStats(ImprovementData source, Stage stage) {
        var copy = new ImprovementData();
        copy.key = stage.improvement;
        copy.level = 0;
        copy.group = STAGE_GROUP;
        copy.integrity = source.integrity;
        copy.integrityUsage = source.integrityUsage;
        copy.integrityMultiplier = source.integrityMultiplier;
        copy.durability = source.durability;
        copy.durabilityMultiplier = source.durabilityMultiplier;
        copy.magicCapacity = source.magicCapacity;
        copy.attributes = ImmutableMultimap.copyOf(source.attributes);
        copy.effects = EffectData.merge(new EffectData(), source.effects);
        // Never adopt provider models or prefixes. Client-only Aeglos art is selected from the live stage.
        return copy;
    }

    private static boolean providerLoaded() {
        var mods = ModList.get();
        // The official 2.3.6 outer jar reports 2.3.5; the effect handlers belong to the nested 4.9 mod.
        return mods != null && mods.isLoaded("goety_revelation")
                && mods.getModContainerById("revelationfix")
                        .map(container -> "4.9".equals(container.getModInfo().getVersion().toString()))
                        .orElse(false);
    }

    private static ResourceLocation tetra(String path) {
        return new ResourceLocation("tetra", path);
    }

    enum Stage {
        LONGINUS("longinus", RevelationBladeState.LONGINUS, "the_needle"),
        AEGLOS("aeglos", RevelationBladeState.AEGLOS, "the_tip_of_the_aeglos");

        final String originalKey;
        final String improvement;
        final ResourceLocation material;
        final ResourceLocation sourceData;
        final ResourceLocation schematic;
        final ResourceLocation scroll;

        Stage(String id, String improvement, String material) {
            this.improvement = improvement;
            this.originalKey = "blade/" + id;
            this.material = new ResourceLocation("goety_revelation", material);
            this.sourceData = tetra("sword/gr_blade/" + id);
            this.schematic = tetra("slashblade/revelation/" + id);
            this.scroll = tetra("sword/" + id);
        }

        boolean allows(String currentStage) {
            return this == LONGINUS ? currentStage.isEmpty() : "longinus".equals(currentStage);
        }
    }

    private RevelationForging() {}
}
