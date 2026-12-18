package com.esepibe.dmzteamwork.network;

import com.esepibe.dmzteamwork.client.ClientTeamworkAnimState;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public final class TeamworkActionAnimS2C {
    public static final byte ACTION_THROW_SENZU = 1;
    public static final byte ACTION_GIVE_SENZU = 2;
    public static final byte ACTION_KI_HEAL = 3;
    public static final byte ACTION_THROW_WINDUP = 4;
    public static final byte ACTION_CATCH_ITEM = 5;
    public static final byte ACTION_CANCEL_WINDUP = 6;
    public static final byte ACTION_CARRY_CAST = 7;
    public static final byte ACTION_GIVE_WINDUP = 8;
    public static final byte ACTION_CANCEL_GIVE_WINDUP = 9;

    private final int playerEntityId;
    private final byte actionType;
    private final int durationTicks;

    public TeamworkActionAnimS2C(int playerEntityId, byte actionType, int durationTicks) {
        this.playerEntityId = playerEntityId;
        this.actionType = actionType;
        this.durationTicks = durationTicks;
    }

    public static void encode(TeamworkActionAnimS2C msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.playerEntityId);
        buf.writeByte(msg.actionType);
        buf.writeVarInt(msg.durationTicks);
    }

    public static TeamworkActionAnimS2C decode(FriendlyByteBuf buf) {
        int id = buf.readVarInt();
        byte type = buf.readByte();
        int dur = Math.max(1, Math.min(120, buf.readVarInt()));
        return new TeamworkActionAnimS2C(id, type, dur);
    }

    public static void handle(TeamworkActionAnimS2C msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
            if (msg.actionType == ACTION_CANCEL_WINDUP) {
                ClientTeamworkAnimState.cancelAction(msg.playerEntityId, ACTION_THROW_WINDUP);
            } else if (msg.actionType == ACTION_CANCEL_GIVE_WINDUP) {
                ClientTeamworkAnimState.cancelAction(msg.playerEntityId, ACTION_GIVE_WINDUP);
            } else {
                ClientTeamworkAnimState.triggerAction(msg.playerEntityId, msg.actionType, msg.durationTicks);
            }
        }));
        ctx.get().setPacketHandled(true);
    }
}
