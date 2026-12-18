package com.esepibe.dmzteamwork.network;

import com.esepibe.dmzteamwork.client.ClientSenzuCatchHud;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public final class CombatPingS2C {
    private final int senderEntityId;
    private final byte pingType;
    private final int durationTicks;

    public CombatPingS2C(int senderEntityId, byte pingType, int durationTicks) {
        this.senderEntityId = senderEntityId;
        this.pingType = pingType;
        this.durationTicks = durationTicks;
    }

    public static void encode(CombatPingS2C msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.senderEntityId);
        buf.writeByte(msg.pingType);
        buf.writeVarInt(msg.durationTicks);
    }

    public static CombatPingS2C decode(FriendlyByteBuf buf) {
        int id = buf.readVarInt();
        byte type = buf.readByte();
        int dur = Math.max(10, Math.min(200, buf.readVarInt()));
        return new CombatPingS2C(id, type, dur);
    }

    public static void handle(CombatPingS2C msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                ClientSenzuCatchHud.registerCombatPing(msg.senderEntityId, msg.pingType, msg.durationTicks)
        ));
        ctx.get().setPacketHandled(true);
    }
}
