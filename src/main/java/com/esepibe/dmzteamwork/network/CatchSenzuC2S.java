package com.esepibe.dmzteamwork.network;

import com.esepibe.dmzteamwork.logic.SenzuTeamworkManager;
import com.esepibe.dmzteamwork.logic.TeamworkRateLimiter;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public final class CatchSenzuC2S {
    private final int senzuEntityId;

    public CatchSenzuC2S(int senzuEntityId) {
        this.senzuEntityId = senzuEntityId;
    }

    public static void encode(CatchSenzuC2S msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.senzuEntityId);
    }

    public static CatchSenzuC2S decode(FriendlyByteBuf buf) {
        return new CatchSenzuC2S(buf.readVarInt());
    }

    public static void handle(CatchSenzuC2S msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer sender = ctx.get().getSender();
            if (sender != null && TeamworkRateLimiter.allow(sender, "catch", 3)) {
                SenzuTeamworkManager.handleCatchSenzuRequest(sender, msg.senzuEntityId);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
