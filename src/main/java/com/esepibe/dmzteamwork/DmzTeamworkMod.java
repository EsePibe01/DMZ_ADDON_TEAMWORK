package com.esepibe.dmzteamwork;

import com.esepibe.dmzteamwork.config.TeamworkConfig;
import com.esepibe.dmzteamwork.network.TeamworkNetwork;
import com.esepibe.dmzteamwork.registry.TeamworkEntities;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(DmzTeamworkMod.MOD_ID)
public final class DmzTeamworkMod {
    public static final String MOD_ID = "dmz_teamwork";

    public DmzTeamworkMod() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        TeamworkEntities.ENTITIES.register(modBus);
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, TeamworkConfig.COMMON_SPEC);
        TeamworkNetwork.register();
    }
}
