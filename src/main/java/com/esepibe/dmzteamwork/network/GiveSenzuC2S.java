package com.esepibe.dmzteamwork.network;

import com.esepibe.dmzteamwork.logic.SenzuTeamworkManager;
import com.esepibe.dmzteamwork.logic.TeamworkRateLimiter;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public final class GiveSenzuC2S {
    private final int targetEntityId;

    public GiveSenzuC2S(int targetEntityId) {
        this.targetEntityId = targetEntityId;
    }

    public static void encode(GiveSenzuC2S msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.targetEntityId);
    }

    public static GiveSenzuC2S decode(FriendlyByteBuf buf) {
        return new GiveSenzuC2S(buf.readVarInt());
    }

    public static void handle(GiveSenzuC2S msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer sender = ctx.get().getSender();
            if (sender != null && TeamworkRateLimiter.allow(sender, "give", 5)) {
                SenzuTeamworkManager.handleGiveSenzuRequest(sender, msg.targetEntityId);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
