package com.esepibe.dmzteamwork.network;

import com.esepibe.dmzteamwork.logic.TeamworkCarryManager;
import com.esepibe.dmzteamwork.logic.TeamworkRateLimiter;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public final class CarryToggleC2S {

    public CarryToggleC2S() {}

    public static void encode(CarryToggleC2S msg, FriendlyByteBuf buf) {}

    public static CarryToggleC2S decode(FriendlyByteBuf buf) {
        return new CarryToggleC2S();
    }

    public static void handle(CarryToggleC2S msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer sender = ctx.get().getSender();
            if (sender != null && TeamworkRateLimiter.allow(sender, "carry_toggle", 6)) {
                TeamworkCarryManager.handleCarryToggleRequest(sender);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
