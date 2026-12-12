package dev.bladetetra.network;

import dev.bladetetra.combat.FlyingSwallowFlight;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** An attack-button edge, not a client-authoritative flight or movement request. */
public record FlyingSwallowAttackPacket(int slot, boolean useTap) {
    public static void encode(FlyingSwallowAttackPacket packet, FriendlyByteBuf buf) {
        buf.writeByte(packet.slot());
        buf.writeBoolean(packet.useTap());
    }

    public static FlyingSwallowAttackPacket decode(FriendlyByteBuf buf) {
        return new FlyingSwallowAttackPacket(buf.readUnsignedByte(), buf.readBoolean());
    }

    public static void handle(FlyingSwallowAttackPacket packet, Supplier<NetworkEvent.Context> context) {
        var ctx = context.get();
        if (packet.slot() < 9) ctx.enqueueWork(() -> {
            var player = ctx.getSender();
            if (player != null) FlyingSwallowFlight.requestAttack(player, packet.slot(), packet.useTap());
        });
        ctx.setPacketHandled(true);
    }
}
