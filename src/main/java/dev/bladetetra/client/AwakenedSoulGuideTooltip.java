package dev.bladetetra.client;

import dev.bladetetra.BladeTetra;
import dev.bladetetra.item.AwakenedSoulFragmentItem;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import java.util.List;

/** Lore on hover and combat controls on Shift. */
@Mod.EventBusSubscriber(modid = BladeTetra.MOD_ID, value = Dist.CLIENT)
public final class AwakenedSoulGuideTooltip {
    static final String PREFIX = "tooltip.blade_tetra.soul_fragment.";
    static boolean expanded() { return Screen.hasShiftDown(); }

    @SubscribeEvent
    public static void tooltip(ItemTooltipEvent event) {
        if (!(event.getItemStack().getItem() instanceof AwakenedSoulFragmentItem item)) return;
        var lines = event.getToolTip();
        String soul = item.soul();
        if (!expanded()) {
            for (int i = 1; i <= 3; i++) lines.add(text(soul + ".lore." + i));
            lines.add(Component.empty());
            lines.add(text("read").withStyle(ChatFormatting.DARK_GRAY));
            return;
        }
        addQuickGuide(lines, soul);
    }

    private static void addQuickGuide(List<Component> lines, String soul) {
        var o = Minecraft.getInstance().options;
        var sneak = key(o.keyShift);
        var back = key(o.keyDown);
        var use = key(o.keyUse);
        lines.add(text(soul + ".style"));
        switch (soul) {
            case "akatsuki" -> {
                lines.add(text("akatsuki.skills.orbit", nativeKey("key.slashblade.summon_blade")));
                lines.add(text("akatsuki.skills.deposit", sneak, back, use));
                lines.add(text("akatsuki.skills.reclaim", sneak, back, use));
                lines.add(text("akatsuki.skills.threads", use));
                lines.add(text("akatsuki.skills.finisher"));
            }
            case "senbonzakura" -> {
                lines.add(text("senbonzakura.skills.whole"));
                lines.add(text("senbonzakura.skills.scattered"));
                lines.add(text("senbonzakura.skills.recall", sneak, back, use));
                lines.add(text("senbonzakura.skills.burst"));
                lines.add(text("senbonzakura.skills.dance", use));
            }
            case "raikiri" -> {
                lines.add(text("raikiri.skills.dash", sneak, key(o.keyUp), use));
                lines.add(text("raikiri.skills.rod", sneak, back, use));
                lines.add(text("raikiri.skills.burst"));
                lines.add(text("raikiri.skills.armor"));
                lines.add(text("raikiri.skills.rain"));
            }
            case "kyouka" -> {
                lines.add(text("kyouka.skills.decoy", nativeKey("key.slashblade.special_move")));
                lines.add(text("kyouka.skills.shatter"));
                lines.add(text("kyouka.skills.echo"));
                lines.add(text("kyouka.skills.mantle", nativeKey("key.slashblade.summon_blade")));
                lines.add(text("kyouka.skills.strike"));
            }
        }
        lines.add(text("controls.fusion", key(SoulSwitchInput.SWITCH)));
        if (ModList.get().isLoaded("patchouli")) lines.add(text("manual"));
    }
    private static MutableComponent text(String key, Object... args) {
        return SoulGuideText.decorate(key, Component.translatable(PREFIX + key, args));
    }
    private static Component key(KeyMapping mapping) { return mapping.getTranslatedKeyMessage(); }
    private static Component nativeKey(String name) {
        for (var mapping : Minecraft.getInstance().options.keyMappings)
            if (mapping.getName().equals(name)) return key(mapping);
        return Component.translatable(name);
    }
    private AwakenedSoulGuideTooltip() {}
}
