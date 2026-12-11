package dev.bladetetra.client;

import dev.bladetetra.BladeTetra;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import se.mickelus.tetra.blocks.scroll.ScrollItem;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Visual-only routing for native Tetra scroll stacks, including already-saved copies. */
@Mod.EventBusSubscriber(modid = BladeTetra.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class TechniqueScrollArt {
    private static final ModelResourceLocation NATIVE_SCROLL = new ModelResourceLocation("tetra", "scroll_rolled", "inventory");
    private static final Map<String, String> SLUGS = Map.of(
            "blade_tetra.flying_swallow", "flying_swallow",
            "blade_tetra.rising_ward", "rising_ward",
            "blade_tetra.torch_cast", "torch_cast",
            "blade_tetra.quiet_draw", "quiet_draw",
            "blade_tetra.salty_fish", "salty_fish");
    private static final Set<String> SALTY_FISH_SCHEMATICS = Set.of(
            "tetra:slashblade/fish_blade_standard", "tetra:slashblade/fish_blade_iaido",
            "tetra:slashblade/fish_blade_short", "tetra:slashblade/fish_blade_long",
            "tetra:slashblade/fish_saya");

    @SubscribeEvent
    public static void register(ModelEvent.RegisterAdditional event) {
        SLUGS.values().forEach(slug -> event.register(model(slug)));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void bake(ModelEvent.ModifyBakingResult event) {
        var models = event.getModels();
        var original = models.get(NATIVE_SCROLL);
        if (original == null) return;
        var missing = models.get(ModelBakery.MISSING_MODEL_LOCATION);
        Map<String, BakedModel> covers = new HashMap<>();
        for (String slug : SLUGS.values()) {
            var baked = models.get(model(slug));
            if (baked != null && baked != missing) covers.put(slug, baked);
        }
        if (!covers.isEmpty()) models.put(NATIVE_SCROLL, new ScrollModel(original, Map.copyOf(covers)));
    }

    /** Select only a single matching scroll definition, never a composite or arbitrary Tetra scroll. */
    static String select(CompoundTag root) {
        if (root == null) return null;
        var data = root.getCompound("BlockEntityTag").getList("data", Tag.TAG_COMPOUND);
        if (data.size() != 1) return null;
        var entry = data.getCompound(0);
        String slug = SLUGS.get(entry.getString("key"));
        if (slug == null) return null;
        var unlocks = entry.getList("schematics", Tag.TAG_STRING);
        // This single scroll unlocks several forging parts, unlike a single-technique scroll.
        if ("salty_fish".equals(slug)) {
            if (unlocks.size() != SALTY_FISH_SCHEMATICS.size()) return null;
            var found = new HashSet<String>();
            for (int i = 0; i < unlocks.size(); i++) found.add(unlocks.getString(i));
            return SALTY_FISH_SCHEMATICS.equals(found) ? slug : null;
        }
        return unlocks.size() == 1 && ("tetra:slashblade/technique/" + slug).equals(unlocks.getString(0))
                ? slug : null;
    }

    private static ResourceLocation model(String slug) {
        return new ResourceLocation(BladeTetra.MOD_ID, "item/technique_scroll/" + slug);
    }

    private static final class ScrollModel extends BakedModelWrapper<BakedModel> {
        private final ItemOverrides overrides;

        ScrollModel(BakedModel original, Map<String, BakedModel> covers) {
            super(original);
            overrides = new ItemOverrides() {
                @Override
                public BakedModel resolve(BakedModel ignored, ItemStack stack, ClientLevel level, LivingEntity entity, int seed) {
                    String slug = stack.is(ScrollItem.instance) ? select(stack.getTag()) : null;
                    BakedModel cover = slug == null ? null : covers.get(slug);
                    return cover != null
                            ? cover.getOverrides().resolve(cover, stack, level, entity, seed)
                            : original.getOverrides().resolve(original, stack, level, entity, seed);
                }
            };
        }

        @Override
        public ItemOverrides getOverrides() {
            return overrides;
        }
    }

    private TechniqueScrollArt() {}
}
