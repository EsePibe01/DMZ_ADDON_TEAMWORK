package com.esepibe.dmzteamwork.network;

import com.esepibe.dmzteamwork.logic.TeamworkCoopManager;
import com.esepibe.dmzteamwork.logic.TeamworkRateLimiter;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public final class CombatPingC2S {
    public static final byte PING_SENZU = 1;
    public static final byte PING_KO = 2;
    public static final byte PING_HURT = 3;

    private final byte pingType;

    public CombatPingC2S(byte pingType) {
        this.pingType = pingType;
    }

    public static void encode(CombatPingC2S msg, FriendlyByteBuf buf) {
        buf.writeByte(msg.pingType);
    }

    public static CombatPingC2S decode(FriendlyByteBuf buf) {
        return new CombatPingC2S(buf.readByte());
    }

    public static void handle(CombatPingC2S msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer sender = ctx.get().getSender();
            if (sender != null && TeamworkRateLimiter.allow(sender, "combat_ping", 20)) {
                TeamworkCoopManager.handleCombatPing(sender, msg.pingType);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
