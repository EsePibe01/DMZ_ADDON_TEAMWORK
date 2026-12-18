package com.esepibe.dmzteamwork.network;

import com.esepibe.dmzteamwork.client.ClientCarryState;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public final class CarrySyncS2C {
    private final int carrierEntityId;
    private final int carriedEntityId;
    private final boolean active;

    public CarrySyncS2C(int carrierEntityId, int carriedEntityId, boolean active) {
        this.carrierEntityId = carrierEntityId;
        this.carriedEntityId = carriedEntityId;
        this.active = active;
    }

    public static void encode(CarrySyncS2C msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.carrierEntityId);
        buf.writeVarInt(msg.carriedEntityId);
        buf.writeBoolean(msg.active);
    }

    public static CarrySyncS2C decode(FriendlyByteBuf buf) {
        return new CarrySyncS2C(buf.readVarInt(), buf.readVarInt(), buf.readBoolean());
    }

    public static void handle(CarrySyncS2C msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientCarryState.updateCarry(msg.carrierEntityId, msg.carriedEntityId, msg.active)));
        ctx.get().setPacketHandled(true);
    }
}
