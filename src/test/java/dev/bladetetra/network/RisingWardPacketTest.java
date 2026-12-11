package dev.bladetetra.network;

import dev.bladetetra.combat.RisingWardGeometry;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RisingWardPacketTest {
    @Test
    void roundTripsOpenContactAndCloseWithoutTrailingData() {
        Vec3 anchor = new Vec3(3.11, 73.0, -191.33);
        for (RisingWardPacket packet : new RisingWardPacket[] {
                RisingWardPacket.open(311, anchor, -112.0F, RisingWardGeometry.TOTAL_TICKS, 0xFF8054, 120_000L),
                RisingWardPacket.impact(311, anchor.add(0.2, 1.4, 5), true),
                RisingWardPacket.impact(311, anchor.add(0.1, 0.8, -0.5), false),
                RisingWardPacket.close(311) }) {
            var buffer = new FriendlyByteBuf(Unpooled.buffer());
            try {
                RisingWardPacket.encode(packet, buffer);
                RisingWardPacket decoded = RisingWardPacket.decode(buffer);
                assertEquals(packet, decoded);
                assertTrue(decoded.valid());
                assertEquals(0, buffer.readableBytes());
            } finally {
                buffer.release();
            }
        }
    }

    @Test
    void rejectsCorruptVisualState() {
        assertFalse(RisingWardPacket.open(23, Vec3.ZERO, 2.0F, RisingWardGeometry.TOTAL_TICKS + 1, 0, 100L).valid());
        assertFalse(RisingWardPacket.open(23, Vec3.ZERO, Float.NaN, 60, 0, 100L).valid());
        assertFalse(RisingWardPacket.open(23, Vec3.ZERO, 0.0F, 12, 0, -1L).valid());
        assertTrue(RisingWardPacket.open(23, Vec3.ZERO, 0.0F, 12, 0, 100L).valid());
        assertFalse(RisingWardPacket.impact(23, new Vec3(Double.NaN, 0, 0), true).valid());
        assertFalse(RisingWardPacket.close(0).valid());
    }
}
