package dev.bladetetra.combat;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TorchCastTest {
    @Test void extendedCastStillTravelsWithAConsistentBoundedFlight() {
        assertEquals(20.0D, TorchCast.RANGE);
        assertEquals(4, TorchCast.flightTicks(1.0D));
        assertEquals(7, TorchCast.flightTicks(12.0D));
        assertEquals(11, TorchCast.flightTicks(18.0D));
        assertEquals(12, TorchCast.flightTicks(TorchCast.RANGE));
    }

    @Test void flightMustReachTheSameBlockAndTheSameFaceItWasAimedAt() {
        BlockPos target = new BlockPos(3, 5, 7);
        var aim = new BlockHitResult(new Vec3(3.2, 5.4, 7), Direction.NORTH, target, false);
        assertTrue(TorchCast.sameFace(aim, new BlockHitResult(new Vec3(3.5, 5.1, 7), Direction.NORTH, target, false)));
        assertFalse(TorchCast.sameFace(aim, new BlockHitResult(Vec3.ZERO, Direction.WEST, target, false)));
        assertFalse(TorchCast.sameFace(aim, new BlockHitResult(Vec3.ZERO, Direction.NORTH, target.north(), false)));
        assertFalse(TorchCast.sameFace(aim, BlockHitResult.miss(Vec3.ZERO, Direction.NORTH, target)));
        assertFalse(TorchCast.sameFace(aim, null));
    }
}
