package com.esepibe.dmzteamwork.network;

import com.esepibe.dmzteamwork.logic.KiHealManager;
import com.esepibe.dmzteamwork.logic.TeamworkRateLimiter;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public final class KiHealC2S {
    private final int targetEntityId;

    public KiHealC2S(int targetEntityId) {
        this.targetEntityId = targetEntityId;
    }

    public static void encode(KiHealC2S msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.targetEntityId);
    }

    public static KiHealC2S decode(FriendlyByteBuf buf) {
        return new KiHealC2S(buf.readVarInt());
    }

    public static void handle(KiHealC2S msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer sender = ctx.get().getSender();
            if (sender != null && TeamworkRateLimiter.allow(sender, "ki_heal", 6)) {
                KiHealManager.tryKiHeal(sender, msg.targetEntityId);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
