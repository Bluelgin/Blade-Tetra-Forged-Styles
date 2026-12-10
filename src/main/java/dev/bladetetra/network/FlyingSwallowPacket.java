package dev.bladetetra.network;

import dev.bladetetra.client.FlyingSwallowVfx;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Presentation only; no input, location, or ability changes are accepted from clients. */
public record FlyingSwallowPacket(int entityId, int phase, float fuel) {
    public static final int TAKEOFF = 0;
    public static final int CRUISE = 1;
    public static final int MANUAL_SHATTER = 2;
    public static final int EMPTY_SHATTER = 3;
    public static final int QUIET_END = 4;

    public static void encode(FlyingSwallowPacket packet, FriendlyByteBuf buffer) {
        buffer.writeVarInt(packet.entityId);
        buffer.writeByte(packet.phase);
        buffer.writeFloat(packet.fuel);
    }

    public static FlyingSwallowPacket decode(FriendlyByteBuf buffer) {
        return new FlyingSwallowPacket(buffer.readVarInt(), buffer.readUnsignedByte(), buffer.readFloat());
    }

    public static void handle(FlyingSwallowPacket packet, Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        if (packet.entityId >= 0 && packet.phase >= TAKEOFF && packet.phase <= QUIET_END
                && Float.isFinite(packet.fuel) && packet.fuel >= 0.0F && packet.fuel <= 1.0F) {
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> FlyingSwallowVfx.accept(packet.entityId, packet.phase, packet.fuel)));
        }
        context.setPacketHandled(true);
    }
}
