package com.esepibe.dmzteamwork.config;

import net.minecraftforge.common.ForgeConfigSpec;

public final class TeamworkConfig {
    public static final ForgeConfigSpec COMMON_SPEC;

    public static final ForgeConfigSpec.BooleanValue ENABLE_SENZU_THROW_MINIGAME;
    public static final ForgeConfigSpec.IntValue SENZU_THROW_COOLDOWN_TICKS;
    public static final ForgeConfigSpec.IntValue SENZU_THROW_CHARGE_TICKS;
    public static final ForgeConfigSpec.DoubleValue SENZU_THROW_RANGE;
    public static final ForgeConfigSpec.BooleanValue AUTO_EAT_CAUGHT_SENZU;
    public static final ForgeConfigSpec.DoubleValue SENZU_CATCH_WINDOW_RADIUS;
    public static final ForgeConfigSpec.BooleanValue ENABLE_SENZU_KO_REVIVE;
    public static final ForgeConfigSpec.DoubleValue SENZU_KO_REVIVE_MIN_PERCENT;
    public static final ForgeConfigSpec.BooleanValue SENZU_KO_CONSUME_WORLDBOSS_LIFE;
    public static final ForgeConfigSpec.BooleanValue ENABLE_FUSION_ITEM_THROW;
    public static final ForgeConfigSpec.BooleanValue AUTO_EQUIP_CAUGHT_POTHARA;
    public static final ForgeConfigSpec.BooleanValue AUTO_EAT_CAUGHT_BEETLE;
    public static final ForgeConfigSpec.BooleanValue ONLY_PARTY_CAN_CATCH_FUSION_ITEMS;
    public static final ForgeConfigSpec.IntValue SENZU_GIVE_COOLDOWN_TICKS;
    public static final ForgeConfigSpec.IntValue SENZU_GIVE_CHARGE_TICKS;
    public static final ForgeConfigSpec.BooleanValue PROTECT_FUSION_ITEMS_FROM_HAZARDS;

    public static final ForgeConfigSpec.BooleanValue ENABLE_KO_CARRY;
    public static final ForgeConfigSpec.BooleanValue NOTIFY_PARTY_MEMBER_KO;
    public static final ForgeConfigSpec.BooleanValue ALLOW_CARRY_NON_PARTY;
    public static final ForgeConfigSpec.BooleanValue CANCEL_CARRY_ON_HIT;

    public static final ForgeConfigSpec.BooleanValue ENABLE_KI_HEALING;
    public static final ForgeConfigSpec.DoubleValue KI_HEAL_RANGE;
    public static final ForgeConfigSpec.IntValue KI_HEAL_COOLDOWN_TICKS;
    public static final ForgeConfigSpec.DoubleValue KI_HEAL_BASE_HP_PERCENT;
    public static final ForgeConfigSpec.DoubleValue KI_HEAL_MAX_HP_PERCENT_CAP;
    public static final ForgeConfigSpec.DoubleValue KI_HEAL_KI_COST_PERCENT;
    public static final ForgeConfigSpec.DoubleValue KI_HEAL_STAMINA_COST_PERCENT;
    public static final ForgeConfigSpec.DoubleValue KI_HEAL_IN_COMBAT_MULTIPLIER;
    public static final ForgeConfigSpec.BooleanValue ENABLE_NAMEKIAN_HEAL_BONUS;
    public static final ForgeConfigSpec.BooleanValue ONLY_HEAL_PARTY_PLAYERS;

    public static final ForgeConfigSpec.ConfigValue<String> GIVE_SENZU_ANIMATION;
    public static final ForgeConfigSpec.BooleanValue ENABLE_KI_LEVITATION_SPHERE;
    public static final ForgeConfigSpec.BooleanValue ENABLE_KI_SENSE_COMBAT_MARKERS;
    public static final ForgeConfigSpec.BooleanValue ENABLE_HIGH_FORM_FUSION_DRAIN;
    public static final ForgeConfigSpec.DoubleValue HIGH_FORM_FUSION_EXTRA_DRAIN_PERCENT;
    public static final ForgeConfigSpec.BooleanValue ENABLE_RESCUE_KI_DASH;
    public static final ForgeConfigSpec.IntValue RESCUE_DASH_COOLDOWN_TICKS;
    public static final ForgeConfigSpec.BooleanValue ENABLE_COMBAT_PINGS;
    public static final ForgeConfigSpec.IntValue COMBAT_PING_COOLDOWN_TICKS;
    public static final ForgeConfigSpec.BooleanValue ENABLE_DRAGON_BALL_PARTY_ALERTS;
    public static final ForgeConfigSpec.BooleanValue ENABLE_DRAGON_BALL_WORLD_RUMORS;
    public static final ForgeConfigSpec.DoubleValue DRAGON_BALL_RUMOR_MAX_RANGE;
    public static final ForgeConfigSpec.BooleanValue ENABLE_WORLDBOSS_UNTRANSFORM_ALERT;
    public static final ForgeConfigSpec.BooleanValue ENABLE_COMBAT_SYNERGIES;
    public static final ForgeConfigSpec.BooleanValue ENABLE_WORLDBOSS_SUPPORT_CONTRIBUTION;
    public static final ForgeConfigSpec.BooleanValue ENABLE_DRAGON_RADAR_PARTY_PING;
    public static final ForgeConfigSpec.BooleanValue ENABLE_QUEST_PARTY_ALERTS;
    public static final ForgeConfigSpec.DoubleValue SOUND_VOLUME_MULTIPLIER;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();

        b.push("senzu_teamwork");
        ENABLE_SENZU_THROW_MINIGAME = b
                .comment("Permite lanzar alubias con una tecla configurable y que los compañeros las intercepten en el aire.")
                .define("enableSenzuThrowMinigame", true);
        SENZU_THROW_COOLDOWN_TICKS = b
                .comment("Enfriamiento en ticks entre lanzamientos (200 ticks = 10 segundos).")
                .defineInRange("senzuThrowCooldownTicks", 200, 20, 1200);
        SENZU_THROW_CHARGE_TICKS = b
                .comment("Duracion en ticks de la pequena carga antes de lanzar el objeto (10 ticks = 0.5 segundos).")
                .defineInRange("senzuThrowChargeTicks", 10, 4, 40);
        SENZU_THROW_RANGE = b
                .comment("Rango maximo en bloques para fijar y lanzar Semillas del Ermitaño / Pothara / Insectos a un aliado.")
                .defineInRange("senzuThrowRange", 45.0, 15.0, 80.0);
        AUTO_EAT_CAUGHT_SENZU = b
                .comment("Si es true, atrapar una alubia en el aire la consume al instante; si es false, la guarda en tu inventario.")
                .define("autoEatCaughtSenzu", false);
        SENZU_CATCH_WINDOW_RADIUS = b
                .comment("Distancia en bloques a la que aparece el aviso para interceptar la alubia en el aire.")
                .defineInRange("senzuCatchWindowRadius", 7.5, 3.0, 16.0);
        ENABLE_SENZU_KO_REVIVE = b
                .comment("Permite dar una alubia (o bolsa de alubias) a un compañero caido en KO para reanimarlo.")
                .define("enableSenzuKoRevive", true);
        SENZU_KO_REVIVE_MIN_PERCENT = b
                .comment("Porcentaje minimo de vida/Ki/stamina restaurado al reanimar a un compañero en KO con una alubia.")
                .defineInRange("senzuKoReviveMinPercent", 0.65, 0.25, 1.0);
        SENZU_KO_CONSUME_WORLDBOSS_LIFE = b
                .comment("Si esta en true, reanimar a un compañero KO con una alubia en una raid de World Boss consume 1 vida de la raid; en false actua como rescate especial.")
                .define("senzuKoConsumeWorldBossLife", false);
        ENABLE_FUSION_ITEM_THROW = b
                .comment("Permite lanzar pendientes Pothara e Insectos de Fusion (Daima) con la tecla de lanzamiento para que tu compañero los atrape en el aire (divide pares automaticamente).")
                .define("enableFusionItemThrow", true);
        AUTO_EQUIP_CAUGHT_POTHARA = b
                .comment("Al atrapar un Pothara en el aire, lo equipa automaticamente en el slot head_tech de Curios si esta vacio; si esta ocupado pasa al inventario.")
                .define("autoEquipCaughtPothara", true);
        AUTO_EAT_CAUGHT_BEETLE = b
                .comment("Si es true, atrapar un Insecto de Fusion en el aire lo consume al instante; si es false, lo coloca en tu mano/inventario para comerlo cuando ambos esten listos.")
                .define("autoEatCaughtBeetle", false);
        ONLY_PARTY_CAN_CATCH_FUSION_ITEMS = b
                .comment("Si es true y el lanzador esta en una Party, solo miembros de su Party pueden interceptar Pothara o Insectos de Fusion lanzados (evita robos en servidores).")
                .define("onlyPartyCanCatchFusionItems", true);
        SENZU_GIVE_COOLDOWN_TICKS = b
                .comment("Enfriamiento en ticks al dar una alubia a un compañero en KO (40 ticks = 2 segundos, evita doble gasto accidental).")
                .defineInRange("senzuGiveCooldownTicks", 40, 10, 200);
        SENZU_GIVE_CHARGE_TICKS = b
                .comment("Tiempo en ticks manteniendo la tecla K para entregar una alubia a un compañero en KO (30 ticks = 1.5 segundos).")
                .defineInRange("senzuGiveChargeTicks", 30, 10, 100);
        PROTECT_FUSION_ITEMS_FROM_HAZARDS = b
                .comment("Si es true, devuelve automaticamente un Pothara o Insecto de Fusion al lanzador si cae en lava o al vacio.")
                .define("protectFusionItemsFromHazards", true);
        b.pop();

        b.push("ko_rescue_carry");
        ENABLE_KO_CARRY = b
                .comment("Permite cargar al hombro a compañeros caidos en KO usando Shift + Clic Derecho.")
                .define("enableKoCarry", true);
        NOTIFY_PARTY_MEMBER_KO = b
                .comment("Envia una alerta en el Action Bar a los miembros de la Party cuando un compañero cae en KO.")
                .define("notifyPartyMemberKo", true);
        ALLOW_CARRY_NON_PARTY = b
                .comment("Si es false, solo puedes cargar en KO a miembros de tu misma Party (evita griefing/secuestros en PvP). Por defecto true para cooperativo libre.")
                .define("allowCarryNonParty", true);
        CANCEL_CARRY_ON_HIT = b
                .comment("Si es true, recibir un golpe real (no bloqueado/negado) suelta automaticamente al compañero que llevas cargado.")
                .define("cancelCarryOnHit", true);
        b.pop();

        b.push("ki_healing");
        ENABLE_KI_HEALING = b
                .comment("Permite curar aliados y mobs amistosos usando Ctrl + Alt + Clic Derecho consumiendo Ki y Stamina.")
                .define("enableKiHealing", true);
        KI_HEAL_RANGE = b
                .comment("Alcance maximo en bloques para curar con Ki.")
                .defineInRange("kiHealRange", 5.5, 2.5, 12.0);
        KI_HEAL_COOLDOWN_TICKS = b
                .comment("Enfriamiento base en ticks entre pulsos de curacion por Ki (80 ticks = 4.0s, ajustado por clase).")
                .defineInRange("kiHealCooldownTicks", 40, 20, 200);
        KI_HEAL_BASE_HP_PERCENT = b
                .comment("Porcentaje base de vida maxima del objetivo curado por pulso (8% base, escalado por clase entre 0.65x y 1.75x).")
                .defineInRange("kiHealBaseHpPercent", 0.095, 0.03, 0.50);
        KI_HEAL_MAX_HP_PERCENT_CAP = b
                .comment("Techo maximo absoluto de vida del objetivo que puede curar un solo pulso (16% por defecto, evita reemplazar Alubias Senzu).")
                .defineInRange("kiHealMaxHpPercentCap", 0.21, 0.08, 0.75);
        KI_HEAL_KI_COST_PERCENT = b
                .comment("Porcentaje base de Ki maximo del sanador consumido por pulso (18% base; Cleric/Spiritualist gastan menos, clases fisicas mas).")
                .defineInRange("kiHealKiCostPercent", 0.30, 0.05, 0.80);
        KI_HEAL_STAMINA_COST_PERCENT = b
                .comment("Porcentaje base de Stamina maxima consumido por pulso (5% base; evita spam infinito en combate).")
                .defineInRange("kiHealStaminaCostPercent", 0.05, 0.0, 0.30);
        KI_HEAL_IN_COMBAT_MULTIPLIER = b
                .comment("Multiplicador de curacion cuando el objetivo esta activamente en combate (0.80 = 20% menos curacion bajo fuego enemigo).")
                .defineInRange("kiHealInCombatMultiplier", 0.90, 0.40, 1.0);
        ENABLE_NAMEKIAN_HEAL_BONUS = b
                .comment("Otorga un +8% de eficacia curativa a jugadores de raza Namekian (respetando siempre el techo maximo por pulso).")
                .define("enableNamekianHealBonus", true);
        ONLY_HEAL_PARTY_PLAYERS = b
                .comment("Si es true y el sanador esta en una Party, solo permite curar a jugadores de su misma Party (evita curar rivales en PvP/Torneos).")
                .define("onlyHealPartyPlayers", true);
        b.pop();

        b.push("animations");
        GIVE_SENZU_ANIMATION = b
                .comment("Animacion nativa de DragonMineZ al dar una alubia a un compañero en KO (ej: ki.bigbang_cast, ki.soul_punisher_cast, base.crouching, base.eat).")
                .define("giveSenzuAnimation", "ki.bigbang_cast");
        ENABLE_KI_LEVITATION_SPHERE = b
                .comment("Si es true, rodea al compañero KO con una esfera de Ki (estilo manga DBS) mientras lo transportas volando.")
                .define("enableKiLevitationSphere", true);
        ENABLE_KI_SENSE_COMBAT_MARKERS = b
                .comment("Si es true, activa los marcadores visuales de 'Sentir el Ki' en combate (baliza en aliados KO, indicador direccional fuera de camara, anillo de fijacion al lanzar y pulso en aliados criticos).")
                .define("enableKiSenseCombatMarkers", true);
        ENABLE_HIGH_FORM_FUSION_DRAIN = b
                .comment("Si es true, las transformaciones de alto poder (SSJ3 en adelante) aceleran el desgaste del tiempo de fusion.")
                .define("enableHighFormFusionDrain", true);
        HIGH_FORM_FUSION_EXTRA_DRAIN_PERCENT = b
                .comment("Porcentaje extra de desgaste del tiempo de fusion desde SSJ3 en adelante (0.05 = 5% mas rapido).")
                .defineInRange("highFormFusionExtraDrainPercent", 0.05, 0.0, 1.0);
        ENABLE_RESCUE_KI_DASH = b
                .comment("Si es true, permite usar el Impulso de Ki de Rescate hacia un compañero en KO dentro de tu cono de vision.")
                .define("enableRescueKiDash", true);
        RESCUE_DASH_COOLDOWN_TICKS = b
                .comment("Enfriamiento en ticks del Impulso de Ki de Rescate (160 = 8s).")
                .defineInRange("rescueDashCooldownTicks", 160, 40, 600);
        ENABLE_COMBAT_PINGS = b
                .comment("Si es true, habilita las señales rapidas de combate para la Party (Necesito Semilla, Ayuda KO, Estoy Herido).")
                .define("enableCombatPings", true);
        COMBAT_PING_COOLDOWN_TICKS = b
                .comment("Enfriamiento en ticks entre señales rapidas de combate (100 = 5s).")
                .defineInRange("combatPingCooldownTicks", 100, 40, 400);
        ENABLE_DRAGON_BALL_PARTY_ALERTS = b
                .comment("Si es true, avisa a tu Party cuando alguien recoge una Esfera del Dragon o invoca a Shenron/Porunga.")
                .define("enableDragonBallPartyAlerts", true);
        ENABLE_DRAGON_BALL_WORLD_RUMORS = b
                .comment("Si es true, jugadores fuera de la Party que busquen Esferas (con Radar o una Esfera) reciben pistas imprecisas de direccion, y el servidor recibe aviso anonimo al invocar a Shenlong/Porunga.")
                .define("enableDragonBallWorldRumors", true);
        DRAGON_BALL_RUMOR_MAX_RANGE = b
                .comment("Distancia maxima en bloques a la que llegan los rumores de Esferas del Dragon a cazadores fuera de Party.")
                .defineInRange("dragonBallRumorMaxRange", 1500.0, 200.0, 5000.0);
        ENABLE_WORLDBOSS_UNTRANSFORM_ALERT = b
                .comment("Si es true, avisa de forma discreta a tu Party cuando un compañero pierde su transformacion en medio de un World Boss.")
                .define("enableWorldBossUntransformAlert", true);
        ENABLE_COMBAT_SYNERGIES = b
                .comment("Si es true, activa sinergias cooperativas con eventos nativos de DMZ (Barrera protectora, Parry protector y Ataque Combinado).")
                .define("enableCombatSynergies", true);
        ENABLE_WORLDBOSS_SUPPORT_CONTRIBUTION = b
                .comment("Si es true, revivir o curar aliados con Semillas del Ermitaño y rescatarlos suma contribucion en World Bosses.")
                .define("enableWorldBossSupportContribution", true);
        ENABLE_DRAGON_RADAR_PARTY_PING = b
                .comment("Si es true, al usar el Radar del Dragon se comparte un pulso breve de ubicacion y rango con tu Party.")
                .define("enableDragonRadarPartyPing", true);
        ENABLE_QUEST_PARTY_ALERTS = b
                .comment("Si es true, avisa de forma discreta a tu Party cuando un compañero inicia o completa una mision de saga.")
                .define("enableQuestPartyAlerts", true);
        SOUND_VOLUME_MULTIPLIER = b
                .comment("Multiplicador global de volumen para los sonidos del addon (0.0 = silencio, 1.0 = normal).")
                .defineInRange("soundVolumeMultiplier", 1.0, 0.0, 1.0);
        b.pop();

        COMMON_SPEC = b.build();
    }

    private TeamworkConfig() {}
}
