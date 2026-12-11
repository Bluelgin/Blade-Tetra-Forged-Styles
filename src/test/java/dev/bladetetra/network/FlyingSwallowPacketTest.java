package dev.bladetetra.network;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FlyingSwallowPacketTest {
    @Test
    void roundTripsAllFivePresentationEvents() {
        for (int phase = FlyingSwallowPacket.TAKEOFF; phase <= FlyingSwallowPacket.QUIET_END; phase++) {
            var expected = new FlyingSwallowPacket(400, phase,
                    phase <= FlyingSwallowPacket.CRUISE ? 0.4912F : 0.0F);
            var buffer = new FriendlyByteBuf(Unpooled.buffer());
            try {
                FlyingSwallowPacket.encode(expected, buffer);
                assertEquals(expected, FlyingSwallowPacket.decode(buffer));
                assertEquals(0, buffer.readableBytes());
            } finally {
                buffer.release();
            }
        }
    }
}
