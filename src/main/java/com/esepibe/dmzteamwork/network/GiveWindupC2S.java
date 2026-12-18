package com.esepibe.dmzteamwork.network;

import com.esepibe.dmzteamwork.logic.SenzuTeamworkManager;
import com.esepibe.dmzteamwork.logic.TeamworkRateLimiter;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public final class GiveWindupC2S {
    private final boolean charging;

    public GiveWindupC2S(boolean charging) {
        this.charging = charging;
    }

    public static void encode(GiveWindupC2S msg, FriendlyByteBuf buf) {
        buf.writeBoolean(msg.charging);
    }

    public static GiveWindupC2S decode(FriendlyByteBuf buf) {
        return new GiveWindupC2S(buf.readBoolean());
    }

    public static void handle(GiveWindupC2S msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer sender = ctx.get().getSender();
            if (sender != null && TeamworkRateLimiter.allow(sender, "give_windup", 2)) {
                SenzuTeamworkManager.handleGiveWindupSync(sender, msg.charging);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
