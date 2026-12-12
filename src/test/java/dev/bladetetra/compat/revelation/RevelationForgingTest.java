package dev.bladetetra.compat.revelation;

import com.google.common.collect.ImmutableMultimap;
import dev.bladetetra.item.ModularSlashBladeItem;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.ToolAction;
import org.junit.jupiter.api.Test;
import se.mickelus.tetra.module.data.EffectData;
import se.mickelus.tetra.module.data.ImprovementData;
import se.mickelus.tetra.module.data.ModuleData;
import se.mickelus.tetra.module.schematic.SchematicDefinition;
import se.mickelus.tetra.module.schematic.SchematicType;
import se.mickelus.tetra.module.schematic.UniqueOutcomeDefinition;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RevelationForgingTest {
    private static final RevelationForging.Stage LONGINUS = RevelationForging.Stage.LONGINUS;
    private static final RevelationForging.Stage AEGLOS = RevelationForging.Stage.AEGLOS;

    @Test
    void registrationFollowsTheBladeSlotAndLeavesOtherModulesAlone() {
        var data = blade();
        var key = new ResourceLocation("tetra", "slashblade/another_style");
        assertTrue(RevelationForging.isBladeModule(key, data));
        assertFalse(RevelationForging.isBladeModule(new ResourceLocation("tetra", "sword/basic_blade"), data));
        data.slots = new String[]{ModularSlashBladeItem.SAYA_SLOT};
        assertFalse(RevelationForging.isBladeModule(key, data));
        data.slots = new String[]{ModularSlashBladeItem.BLADE_SLOT, "sword/blade"};
        assertFalse(RevelationForging.isBladeModule(key, data));
    }

    @Test
    void bothStagesComeFromTheNormalSwordAndUseOnePrivateGroup() {
        var blade = blade();
        var originalPath = blade.improvements[0];
        var ironLonginus = original(LONGINUS, -1);
        var ironAeglos = original(AEGLOS, 0);
        var store = new HashMap<ResourceLocation, ImprovementData[]>();
        store.put(LONGINUS.sourceData, new ImprovementData[]{ironLonginus});
        store.put(AEGLOS.sourceData, new ImprovementData[]{ironAeglos});
        store.put(new ResourceLocation("tetra", "sword/cataclysm_blade/longinus"),
                new ImprovementData[]{original(LONGINUS, -99)});

        var adapted = RevelationForging.attachStages(blade, store);

        assertNotSame(blade, adapted);
        assertArrayEquals(new ResourceLocation[]{originalPath}, blade.improvements);
        assertArrayEquals(new ResourceLocation[]{originalPath, RevelationForging.STAGES}, adapted.improvements);
        var stages = store.get(RevelationForging.STAGES);
        assertEquals(2, stages.length);
        assertEquals(LONGINUS.improvement, stages[0].key);
        assertEquals(AEGLOS.improvement, stages[1].key);
        assertEquals(RevelationForging.STAGE_GROUP, stages[0].group);
        assertEquals(stages[0].group, stages[1].group);
        assertEquals(0, stages[0].level);
        assertEquals(0, stages[1].level);
        assertEquals(-1, stages[0].integrity);
        assertEquals(0, stages[1].integrity);
        assertNotSame(ironLonginus.effects, stages[0].effects);
        assertNull(ironLonginus.group);
        assertNull(ironAeglos.group);
        assertSame(adapted, RevelationForging.attachStages(adapted, store), "do not add the adapter twice");
    }

    @Test
    void missingStageWillNotRegisterPartialOrCataclysmFallbackData() {
        var blade = blade();
        var store = new HashMap<ResourceLocation, ImprovementData[]>();
        store.put(LONGINUS.sourceData, new ImprovementData[]{original(LONGINUS, -1)});
        store.put(new ResourceLocation("tetra", "sword/cataclysm_blade/aeglos"),
                new ImprovementData[]{original(AEGLOS, -99)});
        assertSame(blade, RevelationForging.attachStages(blade, store));
        assertFalse(store.containsKey(RevelationForging.STAGES));
    }

    @Test
    void aliasKeepsOriginalMaterialAndToolsButCannotReplaceTheBladeModule() {
        var source = new SchematicDefinition();
        var outcome = new UniqueOutcomeDefinition();
        outcome.improvements = Map.of("blade/aeglos", 0);
        outcome.requiredTools.levelMap.put(ToolAction.get("hammer_dig"), 7.0f);
        source.slots = new String[]{"sword/blade"};
        source.outcomes = new UniqueOutcomeDefinition[]{outcome};
        source.key = "sword/aeglos";

        var adapted = RevelationForging.alias(source, AEGLOS, outcome);

        assertEquals("sword/aeglos", source.key);
        assertEquals(new ResourceLocation("tetra", "sword/aeglos"), AEGLOS.scroll);
        assertEquals(new ResourceLocation("tetra", "slashblade/revelation/aeglos"), AEGLOS.schematic);
        assertEquals(SchematicType.improvement, adapted.displayType);
        assertArrayEquals(new String[]{ModularSlashBladeItem.BLADE_SLOT}, adapted.slots);
        assertEquals(1, adapted.outcomes.length);
        assertSame(outcome.material, adapted.outcomes[0].material);
        assertSame(outcome.requiredTools, adapted.outcomes[0].requiredTools);
        assertNull(adapted.outcomes[0].moduleKey);
        assertNull(adapted.outcomes[0].moduleVariant);
        assertEquals(Map.of(AEGLOS.improvement, 0), adapted.outcomes[0].improvements);
        assertEquals(Map.of("blade/aeglos", 0), source.outcomes[0].improvements);
    }

    @Test
    void onlyFreshThenLonginusIsAValidStageSequence() {
        assertTrue(LONGINUS.allows(""));
        assertFalse(LONGINUS.allows("longinus"));
        assertFalse(LONGINUS.allows("aeglos"));
        assertFalse(AEGLOS.allows(""));
        assertTrue(AEGLOS.allows("longinus"));
        assertFalse(AEGLOS.allows("aeglos"));
    }

    private static ModuleData blade() {
        var blade = new ModuleData();
        blade.slots = new String[]{ModularSlashBladeItem.BLADE_SLOT};
        blade.improvements = new ResourceLocation[]{new ResourceLocation("tetra", "shared/")};
        return blade;
    }

    private static ImprovementData original(RevelationForging.Stage stage, int integrity) {
        var data = new ImprovementData();
        data.key = stage.originalKey;
        data.level = 0;
        data.integrity = integrity;
        data.attributes = ImmutableMultimap.of();
        data.effects = new EffectData();
        return data;
    }
}
