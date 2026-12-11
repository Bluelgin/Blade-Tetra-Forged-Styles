package dev.bladetetra.client;

import dev.bladetetra.BladeTetra;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

public final class QuietDrawSound {
    private static final SoundEvent INWARD = SoundEvent.createVariableRangeEvent(
            new ResourceLocation(BladeTetra.MOD_ID, "quiet_draw.inward"));
    private static final SoundEvent FOLD = SoundEvent.createVariableRangeEvent(
            new ResourceLocation(BladeTetra.MOD_ID, "quiet_draw.fold"));

    private QuietDrawSound() {}

    public static void play(int phase, int entityId) {
        var minecraft = Minecraft.getInstance();
        if (phase > 1 || minecraft.level == null) return;
        var player = minecraft.level.getEntity(entityId);
        if (player == null) return;
        minecraft.level.playLocalSound(player.getX(), player.getY() + .95, player.getZ(),
                phase == 0 ? INWARD : FOLD, SoundSource.PLAYERS, phase == 0 ? .82F : .43F, 1.0F, false);
    }
}
