package com.ethery.faunaengine;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import org.apache.commons.lang3.tuple.Pair;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Mod.EventBusSubscriber(modid = EtheryFaunaEngine.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public class Config {

    public static class ServerConfig {
        public final ForgeConfigSpec.IntValue scanIntervalTicks;
        public final ForgeConfigSpec.IntValue despawnRadius;
        public final ForgeConfigSpec.IntValue spawnRadius;
        public final ForgeConfigSpec.IntValue maxAnimalsPerType;
        public final ForgeConfigSpec.IntValue respawnCooldownTicks;
        public final ForgeConfigSpec.IntValue globalSpawnCooldownTicks;
        public final ForgeConfigSpec.BooleanValue enableDespawning;
        public final ForgeConfigSpec.BooleanValue enableRespawning;
        public final ForgeConfigSpec.ConfigValue<List<? extends String>> managedAnimals;

        ServerConfig(ForgeConfigSpec.Builder builder) {
            builder.comment("Ethery FaunaEngine - Passive Animal Population Manager")
                    .push("general");

            scanIntervalTicks = builder
                    .comment("How often to scan for animals (in ticks). 20 ticks = 1 second. Default: 200 (10 seconds)")
                    .defineInRange("scanIntervalTicks", 200, 20, 120000);

            despawnRadius = builder
                    .comment("Soft despawn distance in blocks (hard despawn = 2x this). Default: 128")
                    .defineInRange("despawnRadius", 128, 24, 512);

            spawnRadius = builder
                    .comment("Max radius around player to respawn animals (blocks). Default: 64")
                    .defineInRange("spawnRadius", 64, 24, 512);

            maxAnimalsPerType = builder
                    .comment("Maximum number of each animal type allowed near players before respawning stops. Default: 3")
                    .defineInRange("maxAnimalsPerType", 3, 1, 50);

            respawnCooldownTicks = builder
                    .comment("Minimum ticks between respawns of the SAME animal type. 20 ticks = 1 second, 24000 = 1 MC day. Default: 12000 (10 minutes)")
                    .defineInRange("respawnCooldownTicks", 12000, 120, 720000);

            globalSpawnCooldownTicks = builder
                    .comment("Minimum ticks between ANY animal respawn globally. 20 ticks = 1 second. Default: 3600 (3 minutes)")
                    .defineInRange("globalSpawnCooldownTicks", 3600, 0, 720000);


            enableDespawning = builder
                    .comment("Master switch for despawning distant wild animals. Default: true")
                    .define("enableDespawning", true);

            enableRespawning = builder
                    .comment("Master switch for respawning wild animals. Default: true")
                    .define("enableRespawning", true);

            builder.pop();
            builder.push("animals");

            managedAnimals = builder
                    .comment("List of animal types to manage. Use format: 'modid:entity_name'")
                    .defineList("managedAnimals",
                            Arrays.asList(
                                    "minecraft:cow", "minecraft:sheep", "minecraft:pig",
                                    "minecraft:chicken", "minecraft:rabbit", "minecraft:goat",
                                    "minecraft:mooshroom", "minecraft:horse", "minecraft:donkey",
                                    "minecraft:mule", "minecraft:llama", "minecraft:camel"
                            ),
                            obj -> obj instanceof String && ((String) obj).contains(":")
                    );

            builder.pop();
        }
    }

    public static final ServerConfig SERVER_CONFIG;
    public static final ForgeConfigSpec SERVER_SPEC;

    static {
        final Pair<ServerConfig, ForgeConfigSpec> specPair =
                new ForgeConfigSpec.Builder().configure(ServerConfig::new);
        SERVER_CONFIG = specPair.getLeft();
        SERVER_SPEC = specPair.getRight();
    }

    @SubscribeEvent
    public static void onModConfigEvent(ModConfigEvent event) {
        if (event.getConfig().getSpec() == SERVER_SPEC) {
            EtheryFaunaEngine.LOGGER.info("Ethery FaunaEngine config loaded/reloaded!");
            PopulationManager.onConfigReady();
        }
    }

    public static Set<String> getManagedAnimals() {
        return new HashSet<>(SERVER_CONFIG.managedAnimals.get());
    }
}
