package com.esepibe.dmzteamwork.network;

import com.esepibe.dmzteamwork.DmzTeamworkMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;

public final class TeamworkNetwork {
    private static final String PROTOCOL = "9";

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(DmzTeamworkMod.MOD_ID, "main"),
            () -> PROTOCOL,
            PROTOCOL::equals,
            PROTOCOL::equals
    );

    private TeamworkNetwork() {}

    public static void register() {
        int id = 0;
        CHANNEL.registerMessage(id++, ThrowSenzuC2S.class, ThrowSenzuC2S::encode, ThrowSenzuC2S::decode, ThrowSenzuC2S::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, CatchSenzuC2S.class, CatchSenzuC2S::encode, CatchSenzuC2S::decode, CatchSenzuC2S::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, GiveSenzuC2S.class, GiveSenzuC2S::encode, GiveSenzuC2S::decode, GiveSenzuC2S::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, KiHealC2S.class, KiHealC2S::encode, KiHealC2S::decode, KiHealC2S::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, ThrowWindupC2S.class, ThrowWindupC2S::encode, ThrowWindupC2S::decode, ThrowWindupC2S::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, GiveWindupC2S.class, GiveWindupC2S::encode, GiveWindupC2S::decode, GiveWindupC2S::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, SenzuCatchPromptS2C.class, SenzuCatchPromptS2C::encode, SenzuCatchPromptS2C::decode, SenzuCatchPromptS2C::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(id++, CarrySyncS2C.class, CarrySyncS2C::encode, CarrySyncS2C::decode, CarrySyncS2C::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(id++, TeamworkActionAnimS2C.class, TeamworkActionAnimS2C::encode, TeamworkActionAnimS2C::decode, TeamworkActionAnimS2C::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(id++, ThrowCooldownSyncS2C.class, ThrowCooldownSyncS2C::encode, ThrowCooldownSyncS2C::decode, ThrowCooldownSyncS2C::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(id++, CombatPingC2S.class, CombatPingC2S::encode, CombatPingC2S::decode, CombatPingC2S::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, CombatPingS2C.class, CombatPingS2C::encode, CombatPingS2C::decode, CombatPingS2C::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(id++, RescueDashC2S.class, RescueDashC2S::encode, RescueDashC2S::decode, RescueDashC2S::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, CarryToggleC2S.class, CarryToggleC2S::encode, CarryToggleC2S::decode, CarryToggleC2S::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, DragonSummonPulseS2C.class, DragonSummonPulseS2C::encode, DragonSummonPulseS2C::decode, DragonSummonPulseS2C::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    public static void sendToServer(Object pkt) {
        CHANNEL.sendToServer(pkt);
    }

    public static void sendToPlayer(ServerPlayer player, Object pkt) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), pkt);
    }

    public static void sendToTrackingAndSelf(ServerPlayer player, Object pkt) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player), pkt);
    }

    public static void sendToAll(Object pkt) {
        CHANNEL.send(PacketDistributor.ALL.noArg(), pkt);
    }
}
