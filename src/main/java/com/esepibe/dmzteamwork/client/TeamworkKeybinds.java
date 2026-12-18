package com.esepibe.dmzteamwork.client;

import com.esepibe.dmzteamwork.DmzTeamworkMod;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid = DmzTeamworkMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class TeamworkKeybinds {

    public static final String CATEGORY = "key.categories.dmz_teamwork";

    public static final KeyMapping THROW_SENZU = new KeyMapping(
            "key.dmz_teamwork.throw_senzu",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_I,
            CATEGORY
    );

    public static final KeyMapping CATCH_SENZU = new KeyMapping(
            "key.dmz_teamwork.catch_senzu",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_B,
            CATEGORY
    );

    public static final KeyMapping GIVE_SENZU = new KeyMapping(
            "key.dmz_teamwork.give_senzu",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_K,
            CATEGORY
    );

    public static final KeyMapping KI_HEAL = new KeyMapping(
            "key.dmz_teamwork.ki_heal",
            KeyConflictContext.IN_GAME,
            InputConstants.UNKNOWN,
            CATEGORY
    );

    public static final KeyMapping RESCUE_DASH = new KeyMapping(
            "key.dmz_teamwork.rescue_dash",
            KeyConflictContext.IN_GAME,
            InputConstants.UNKNOWN,
            CATEGORY
    );

    public static final KeyMapping PING_SENZU = new KeyMapping(
            "key.dmz_teamwork.ping_senzu",
            KeyConflictContext.IN_GAME,
            InputConstants.UNKNOWN,
            CATEGORY
    );

    public static final KeyMapping PING_KO = new KeyMapping(
            "key.dmz_teamwork.ping_ko",
            KeyConflictContext.IN_GAME,
            InputConstants.UNKNOWN,
            CATEGORY
    );

    public static final KeyMapping PING_HURT = new KeyMapping(
            "key.dmz_teamwork.ping_hurt",
            KeyConflictContext.IN_GAME,
            InputConstants.UNKNOWN,
            CATEGORY
    );

    public static final KeyMapping CARRY_ALLY = new KeyMapping(
            "key.dmz_teamwork.carry_ally",
            KeyConflictContext.IN_GAME,
            InputConstants.UNKNOWN,
            CATEGORY
    );

    private TeamworkKeybinds() {}

    @SubscribeEvent
    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(THROW_SENZU);
        event.register(CATCH_SENZU);
        event.register(GIVE_SENZU);
        event.register(KI_HEAL);
        event.register(RESCUE_DASH);
        event.register(PING_SENZU);
        event.register(PING_KO);
        event.register(PING_HURT);
        event.register(CARRY_ALLY);
    }
}
