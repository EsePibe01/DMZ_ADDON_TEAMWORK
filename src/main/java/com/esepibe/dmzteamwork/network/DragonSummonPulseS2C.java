package com.esepibe.dmzteamwork.network;

import com.esepibe.dmzteamwork.client.ClientSenzuCatchHud;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public final class DragonSummonPulseS2C {
    private final int colorRgb;
    private final int durationTicks;

    public DragonSummonPulseS2C(int colorRgb, int durationTicks) {
        this.colorRgb = colorRgb;
        this.durationTicks = durationTicks;
    }

    public static void encode(DragonSummonPulseS2C msg, FriendlyByteBuf buf) {
        buf.writeInt(msg.colorRgb);
        buf.writeVarInt(msg.durationTicks);
    }

    public static DragonSummonPulseS2C decode(FriendlyByteBuf buf) {
        int col = buf.readInt();
        int dur = Math.max(10, Math.min(120, buf.readVarInt()));
        return new DragonSummonPulseS2C(col, dur);
    }

    public static void handle(DragonSummonPulseS2C msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                ClientSenzuCatchHud.triggerDragonSummonPulse(msg.colorRgb, msg.durationTicks)
        ));
        ctx.get().setPacketHandled(true);
    }
}
