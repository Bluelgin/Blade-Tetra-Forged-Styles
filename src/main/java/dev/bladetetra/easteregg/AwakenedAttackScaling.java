package dev.bladetetra.easteregg;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** Reads the attack attribute used by awakened skills independently of the triggering hit. */
public final class AwakenedAttackScaling {
    public static final double REFERENCE_ATTACK = 12.0;

    private AwakenedAttackScaling() {}

    public static float attack(LivingEntity wielder) {
        double attack = wielder.getAttributeValue(Attributes.ATTACK_DAMAGE);
        return Double.isFinite(attack) && attack > 0 ? (float) attack : 0;
    }

    /** Two steps keep high attack values from compressing animations or resource timers indefinitely. */
    public static int tempoStep(float attack) {
        if (attack >= REFERENCE_ATTACK * 4) return 2;
        return attack >= REFERENCE_ATTACK * 2 ? 1 : 0;
    }
}
