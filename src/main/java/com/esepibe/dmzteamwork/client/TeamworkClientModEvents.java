package com.esepibe.dmzteamwork.client;

import com.esepibe.dmzteamwork.DmzTeamworkMod;
import com.esepibe.dmzteamwork.registry.TeamworkEntities;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = DmzTeamworkMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class TeamworkClientModEvents {

    private TeamworkClientModEvents() {}

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(TeamworkEntities.THROWN_SENZU.get(), ThrownSenzuRenderer::new);
    }
}
