package com.esepibe.dmzteamwork.network;

import com.esepibe.dmzteamwork.logic.SenzuTeamworkManager;
import com.esepibe.dmzteamwork.logic.TeamworkRateLimiter;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public final class ThrowSenzuC2S {
    private final int targetEntityId;

    public ThrowSenzuC2S(int targetEntityId) {
        this.targetEntityId = targetEntityId;
    }

    public static void encode(ThrowSenzuC2S msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.targetEntityId);
    }

    public static ThrowSenzuC2S decode(FriendlyByteBuf buf) {
        return new ThrowSenzuC2S(buf.readVarInt());
    }

    public static void handle(ThrowSenzuC2S msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer sender = ctx.get().getSender();
            if (sender != null && TeamworkRateLimiter.allow(sender, "throw", 4)) {
                SenzuTeamworkManager.handleThrowSenzuRequest(sender, msg.targetEntityId);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
