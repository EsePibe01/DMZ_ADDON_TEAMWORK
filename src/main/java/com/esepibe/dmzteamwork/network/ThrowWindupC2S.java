package com.esepibe.dmzteamwork.network;

import com.esepibe.dmzteamwork.logic.SenzuTeamworkManager;
import com.esepibe.dmzteamwork.logic.TeamworkRateLimiter;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public final class ThrowWindupC2S {
    private final boolean charging;

    public ThrowWindupC2S(boolean charging) {
        this.charging = charging;
    }

    public static void encode(ThrowWindupC2S msg, FriendlyByteBuf buf) {
        buf.writeBoolean(msg.charging);
    }

    public static ThrowWindupC2S decode(FriendlyByteBuf buf) {
        return new ThrowWindupC2S(buf.readBoolean());
    }

    public static void handle(ThrowWindupC2S msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer sender = ctx.get().getSender();
            if (sender != null && TeamworkRateLimiter.allow(sender, "windup", 2)) {
                SenzuTeamworkManager.handleThrowWindupSync(sender, msg.charging);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
