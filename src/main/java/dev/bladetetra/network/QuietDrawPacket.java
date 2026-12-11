package dev.bladetetra.network;

import dev.bladetetra.client.QuietDrawVfx;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import java.util.function.Supplier;

public record QuietDrawPacket(int phase, int entityId, Vec3 position, float yaw) {
    public static void encode(QuietDrawPacket p, FriendlyByteBuf b) {
        b.writeByte(p.phase); b.writeVarInt(p.entityId);
        b.writeDouble(p.position.x).writeDouble(p.position.y).writeDouble(p.position.z).writeFloat(p.yaw);
    }
    public static QuietDrawPacket decode(FriendlyByteBuf b) {
        return new QuietDrawPacket(b.readUnsignedByte(), b.readVarInt(),
                new Vec3(b.readDouble(), b.readDouble(), b.readDouble()), b.readFloat());
    }
    public static void handle(QuietDrawPacket p, Supplier<NetworkEvent.Context> supplier) {
        var ctx = supplier.get();
        if (p.phase <= 3 && p.entityId > 0 && Float.isFinite(p.yaw)
                && Double.isFinite(p.position.x) && Double.isFinite(p.position.y) && Double.isFinite(p.position.z)) {
            ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
                QuietDrawVfx.show(p.phase, p.entityId, p.position, p.yaw);
                dev.bladetetra.client.QuietDrawSound.play(p.phase, p.entityId);
            }));
        }
        ctx.setPacketHandled(true);
    }
}
