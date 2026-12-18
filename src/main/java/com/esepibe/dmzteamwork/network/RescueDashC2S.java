package com.esepibe.dmzteamwork.network;

import com.esepibe.dmzteamwork.logic.TeamworkCoopManager;
import com.esepibe.dmzteamwork.logic.TeamworkRateLimiter;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public final class RescueDashC2S {

    public RescueDashC2S() {}

    public static void encode(RescueDashC2S msg, FriendlyByteBuf buf) {}

    public static RescueDashC2S decode(FriendlyByteBuf buf) {
        return new RescueDashC2S();
    }

    public static void handle(RescueDashC2S msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer sender = ctx.get().getSender();
            if (sender != null && TeamworkRateLimiter.allow(sender, "rescue_dash", 10)) {
                TeamworkCoopManager.handleRescueDash(sender);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
