package com.esepibe.dmzteamwork.network;

import com.esepibe.dmzteamwork.client.ClientSenzuCatchHud;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public final class SenzuCatchPromptS2C {
    public static final byte KIND_SENZU = 0;
    public static final byte KIND_POTHARA = 1;
    public static final byte KIND_BEETLE = 2;

    private final int senzuEntityId;
    private final String throwerName;
    private final int durationTicks;
    private final byte itemKind;

    public SenzuCatchPromptS2C(int senzuEntityId, String throwerName, int durationTicks, byte itemKind) {
        this.senzuEntityId = senzuEntityId;
        this.throwerName = throwerName == null ? "" : throwerName;
        this.durationTicks = durationTicks;
        this.itemKind = itemKind;
    }

    public static void encode(SenzuCatchPromptS2C msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.senzuEntityId);
        buf.writeUtf(msg.throwerName, 32);
        buf.writeVarInt(msg.durationTicks);
        buf.writeByte(msg.itemKind);
    }

    public static SenzuCatchPromptS2C decode(FriendlyByteBuf buf) {
        int id = buf.readVarInt();
        String name = buf.readUtf(32);
        int ticks = Math.max(0, Math.min(80, buf.readVarInt()));
        byte kind = buf.readByte();
        if (kind < 0 || kind > 2) kind = KIND_SENZU;
        return new SenzuCatchPromptS2C(id, name, ticks, kind);
    }

    public static void handle(SenzuCatchPromptS2C msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientSenzuCatchHud.showPrompt(msg.senzuEntityId, msg.throwerName, msg.durationTicks, msg.itemKind)));
        ctx.get().setPacketHandled(true);
    }
}
