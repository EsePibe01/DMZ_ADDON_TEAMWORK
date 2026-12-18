package com.esepibe.dmzteamwork.registry;

import com.esepibe.dmzteamwork.DmzTeamworkMod;
import com.esepibe.dmzteamwork.entity.ThrownSenzuEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class TeamworkEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, DmzTeamworkMod.MOD_ID);

    public static final RegistryObject<EntityType<ThrownSenzuEntity>> THROWN_SENZU =
            ENTITIES.register("thrown_senzu", () -> EntityType.Builder.<ThrownSenzuEntity>of(ThrownSenzuEntity::new, MobCategory.MISC)
                    .sized(0.32f, 0.32f)
                    .clientTrackingRange(64)
                    .updateInterval(2)
                    .build("thrown_senzu"));

    private TeamworkEntities() {}
}
