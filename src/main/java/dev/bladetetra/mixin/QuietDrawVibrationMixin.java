package dev.bladetetra.mixin;

import dev.bladetetra.combat.QuietDraw;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.gameevent.vibrations.VibrationSystem;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(VibrationSystem.Listener.class)
abstract class QuietDrawVibrationMixin {
    // Explicit production and userdev names also support the project's standalone reobfuscation smoke launcher.
    @Inject(method = {"handleGameEvent", "m_214068_"}, at = @At("HEAD"), cancellable = true, remap = false)
    private void bladeTetra$quietSteps(ServerLevel level, GameEvent event, GameEvent.Context source, Vec3 position,
                                      CallbackInfoReturnable<Boolean> callback) {
        if (QuietDraw.muffles(event, source)) callback.setReturnValue(false);
    }
}
