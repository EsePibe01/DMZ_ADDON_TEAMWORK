package com.esepibe.dmzteamwork.network;

import com.esepibe.dmzteamwork.client.ClientSenzuCatchHud;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public final class ThrowCooldownSyncS2C {
    private final int remainingTicks;

    public ThrowCooldownSyncS2C(int remainingTicks) {
        this.remainingTicks = Math.max(0, remainingTicks);
    }

    public static void encode(ThrowCooldownSyncS2C msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.remainingTicks);
    }

    public static ThrowCooldownSyncS2C decode(FriendlyByteBuf buf) {
        return new ThrowCooldownSyncS2C(Math.max(0, Math.min(2400, buf.readVarInt())));
    }

    public static void handle(ThrowCooldownSyncS2C msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientSenzuCatchHud.syncThrowCooldown(msg.remainingTicks)));
        ctx.get().setPacketHandled(true);
    }
}
