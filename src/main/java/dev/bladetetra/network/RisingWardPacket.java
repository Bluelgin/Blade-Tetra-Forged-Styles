package dev.bladetetra.network;

import dev.bladetetra.client.RisingWardVfx;
import dev.bladetetra.combat.RisingWardGeometry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** One-way descriptions of the server-owned, stationary corridor and contacts. */
public record RisingWardPacket(int phase, int id, Vec3 at, float yaw, int lifetime, int rgb, boolean blocked, long startedAt) {
    public static final int OPEN = 0;
    public static final int IMPACT = 1;
    public static final int CLOSE = 2;

    public static RisingWardPacket open(int id, Vec3 origin, float yaw, int lifetime, int rgb, long startedAt) {
        return new RisingWardPacket(OPEN, id, origin, yaw, lifetime, rgb & 0xFFFFFF, false, startedAt);
    }

    public static RisingWardPacket impact(int id, Vec3 at, boolean blocked) {
        return new RisingWardPacket(IMPACT, id, at, 0.0F, 0, 0, blocked, 0L);
    }

    public static RisingWardPacket close(int id) {
        return new RisingWardPacket(CLOSE, id, Vec3.ZERO, 0.0F, 0, 0, false, 0L);
    }

    public static void encode(RisingWardPacket packet, FriendlyByteBuf buffer) {
        buffer.writeByte(packet.phase);
        buffer.writeVarInt(packet.id);
        if (packet.phase == OPEN || packet.phase == IMPACT) {
            buffer.writeDouble(packet.at.x);
            buffer.writeDouble(packet.at.y);
            buffer.writeDouble(packet.at.z);
        }
        if (packet.phase == OPEN) {
            buffer.writeFloat(packet.yaw);
            buffer.writeVarInt(packet.lifetime);
            buffer.writeInt(packet.rgb);
            buffer.writeVarLong(packet.startedAt);
        } else if (packet.phase == IMPACT) {
            buffer.writeBoolean(packet.blocked);
        }
    }

    public static RisingWardPacket decode(FriendlyByteBuf buffer) {
        int phase = buffer.readUnsignedByte(), id = buffer.readVarInt();
        return switch (phase) {
            case OPEN -> open(id, readPoint(buffer), buffer.readFloat(), buffer.readVarInt(), buffer.readInt(), buffer.readVarLong());
            case IMPACT -> impact(id, readPoint(buffer), buffer.readBoolean());
            case CLOSE -> close(id);
            default -> new RisingWardPacket(phase, id, Vec3.ZERO, 0.0F, 0, 0, false, 0L);
        };
    }

    private static Vec3 readPoint(FriendlyByteBuf buffer) {
        return new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble());
    }

    boolean valid() {
        return phase >= OPEN && phase <= CLOSE && id > 0
                && Double.isFinite(at.x) && Double.isFinite(at.y) && Double.isFinite(at.z)
                && (phase != OPEN || lifetime >= 1 && lifetime <= RisingWardGeometry.TOTAL_TICKS && startedAt >= 0L && Float.isFinite(yaw));
    }

    public static void handle(RisingWardPacket packet, Supplier<NetworkEvent.Context> supplier) {
        var context = supplier.get();
        if (packet.valid()) {
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
                switch (packet.phase) {
                    case OPEN -> RisingWardVfx.open(packet.id, packet.at, packet.yaw, packet.lifetime, packet.rgb, packet.startedAt);
                    case IMPACT -> RisingWardVfx.impact(packet.id, packet.at, packet.blocked);
                    case CLOSE -> RisingWardVfx.close(packet.id);
                    default -> { }
                }
            }));
        }
        context.setPacketHandled(true);
    }
}
