package com.ethery.faunaengine;

import com.ethery.faunaengine.registry.ModBiomeTags;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.Saddleable;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Mod.EventBusSubscriber(modid = EtheryFaunaEngine.MODID)
public class PopulationManager {

    private static int tickCounter = 0;
    public static final Set<String> ANIMAL_TYPES = new HashSet<>();
    private static boolean configLoaded = false;

    private static final Random RNG = new Random();

    // Despawn tracking
    private static final Map<UUID, Long> animalDespawnTracker = new ConcurrentHashMap<>();
    private static final Map<String, Long> lastDespawnTime = new ConcurrentHashMap<>();

    // Respawn cooldowns (per animal type)
    private static final Map<String, Long> lastRespawnTime = new ConcurrentHashMap<>();

    // Global spawn cooldown
    private static long lastAnySpawnTime = 0;

    // Config values (cached for performance)
    private static int despawnRadius = 96;
    private static int softDespawnRadius = 96;
    private static int hardDespawnRadius = 192;
    private static int gracePeriodTicks = 400;
    private static int despawnCooldownTicks = 600;
    private static int respawnCooldownTicks = 1200;
    private static int scanIntervalTicks = 100;
    private static int maxPerType = 12;
    private static int spawnRadius = 80;
    private static boolean enableDespawning = true;
    private static boolean enableRespawning = true;
    private static int globalSpawnCooldownTicks = 200;

    public static void onConfigReady() {
        reloadConfig();
        ANIMAL_TYPES.clear();
        ANIMAL_TYPES.addAll(Config.getManagedAnimals());
        configLoaded = true;
        EtheryFaunaEngine.LOGGER.info("PopulationManager config loaded with animals: {}", ANIMAL_TYPES);
    }

    private static void reloadConfig() {
        despawnRadius = Config.SERVER_CONFIG.despawnRadius.get();
        softDespawnRadius = despawnRadius;
        hardDespawnRadius = despawnRadius * 2;
        gracePeriodTicks = 400;
        despawnCooldownTicks = 600;
        respawnCooldownTicks = Config.SERVER_CONFIG.respawnCooldownTicks.get();
        scanIntervalTicks = Config.SERVER_CONFIG.scanIntervalTicks.get();
        maxPerType = Config.SERVER_CONFIG.maxAnimalsPerType.get();
        spawnRadius = Config.SERVER_CONFIG.spawnRadius.get();
        enableDespawning = Config.SERVER_CONFIG.enableDespawning.get();
        enableRespawning = Config.SERVER_CONFIG.enableRespawning.get();
        globalSpawnCooldownTicks = Config.SERVER_CONFIG.globalSpawnCooldownTicks.get();
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!configLoaded) return;

        tickCounter++;
        if (tickCounter >= scanIntervalTicks) {
            tickCounter = 0;
            performPopulationScan();
        }
    }

    private static void performPopulationScan() {
        var server = net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        for (ServerLevel level : server.getAllLevels()) {
            scanLevel(level);
        }
    }

    private static void scanLevel(ServerLevel level) {
        List<? extends Player> players = level.players();
        if (players.isEmpty()) {
            animalDespawnTracker.clear();
            return;
        }
        if (!enableDespawning && !enableRespawning) return;

        // Collect managed animals around each player individually (avoids giant AABB when players are far apart)
        int maxRange = Math.max(hardDespawnRadius, spawnRadius + 32);
        Set<Animal> uniqueAnimals = new HashSet<>();
        for (Player player : players) {
            AABB playerBounds = player.getBoundingBox().inflate(maxRange);
            uniqueAnimals.addAll(level.getEntitiesOfClass(
                    Animal.class,
                    playerBounds,
                    a -> ANIMAL_TYPES.contains(a.getEncodeId())
            ));
        }

        long currentWorldTime = level.getGameTime();
        List<Animal> toDespawn = new ArrayList<>();
        Map<String, Integer> typeCounts = new HashMap<>();

        for (Animal animal : uniqueAnimals) {
            String type = animal.getEncodeId();
            typeCounts.put(type, typeCounts.getOrDefault(type, 0) + 1);

            if (!enableDespawning) continue;

            double nearestDistSqr = Double.MAX_VALUE;
            for (Player player : players) {
                double d = animal.distanceToSqr(player);
                if (d < nearestDistSqr) nearestDistSqr = d;
            }

            // Skip expensive fence/persistence scan if the animal is still within normal range
            int softSqr = softDespawnRadius * softDespawnRadius;
            if (nearestDistSqr < softSqr) {
                animalDespawnTracker.remove(animal.getUUID());
                continue;
            }

            if (isPersistent(level, animal)) {
                animalDespawnTracker.remove(animal.getUUID());
                continue;
            }

            Long lastDespawn = lastDespawnTime.get(type);
            boolean onCooldown = (lastDespawn != null && (currentWorldTime - lastDespawn) < despawnCooldownTicks);

            int hardSqr = hardDespawnRadius * hardDespawnRadius;
            if (nearestDistSqr >= hardSqr) {
                if (!onCooldown) {
                    toDespawn.add(animal);
                    animalDespawnTracker.remove(animal.getUUID());
                    lastDespawnTime.put(type, currentWorldTime);
                    typeCounts.put(type, typeCounts.get(type) - 1);
                }
                continue;
            }

            // Between softSqr and hardSqr
            Long entryTime = animalDespawnTracker.get(animal.getUUID());
            if (entryTime == null) {
                animalDespawnTracker.put(animal.getUUID(), currentWorldTime);
            } else if (!onCooldown && (currentWorldTime - entryTime >= gracePeriodTicks)) {
                double distance = Math.sqrt(nearestDistSqr);
                double excess = distance - softDespawnRadius;
                double maxExcess = hardDespawnRadius - softDespawnRadius;
                double chance = (maxExcess > 0) ? Math.min(0.95, excess / maxExcess) : 1.0;
                if (RNG.nextDouble() < chance) {
                    toDespawn.add(animal);
                    animalDespawnTracker.remove(animal.getUUID());
                    lastDespawnTime.put(type, currentWorldTime);
                    typeCounts.put(type, typeCounts.get(type) - 1);
                }
            }
        }

        // Execute despawning
        for (Animal animal : toDespawn) {
            animal.remove(Entity.RemovalReason.DISCARDED);
        }

        // Respawning
        if (enableRespawning) {
            respawnAnimals(level, players, typeCounts, currentWorldTime);
        }

        // Cleanup tracker
        Set<UUID> active = new HashSet<>();
        for (Animal a : uniqueAnimals) active.add(a.getUUID());
        animalDespawnTracker.keySet().retainAll(active);
    }


    private static void respawnAnimals(ServerLevel level,
                                       List<? extends Player> players,
                                       Map<String, Integer> currentCounts,
                                       long currentWorldTime) {
        if (players.isEmpty()) return;

        if (currentWorldTime - lastAnySpawnTime < globalSpawnCooldownTicks) {
            return;
        }

        // Shuffle species order so every valid animal gets a fair chance
        List<String> shuffledTypes = new ArrayList<>(ANIMAL_TYPES);
        Collections.shuffle(shuffledTypes, RNG);

        for (String animalType : shuffledTypes) {
            int current = currentCounts.getOrDefault(animalType, 0);
            if (current >= maxPerType) continue;

            Long lastRespawn = lastRespawnTime.get(animalType);
            if (lastRespawn != null && (currentWorldTime - lastRespawn) < respawnCooldownTicks) {
                continue;
            }

            Player targetPlayer = players.get(RNG.nextInt(players.size()));

            if (isValidBiomeForAnimal(level, targetPlayer.blockPosition(), animalType)) {
                if (spawnAnimalNearPlayer(level, targetPlayer, animalType, spawnRadius)) {
                    lastRespawnTime.put(animalType, currentWorldTime);
                    lastAnySpawnTime = currentWorldTime;
                    break;
                }
            }
        }
    }

    private static boolean isValidBiomeForAnimal(ServerLevel level, BlockPos pos, String animalType) {
        var biome = level.getBiome(pos);
        switch (animalType) {
            case "minecraft:mooshroom":
                return biome.is(net.minecraft.world.level.biome.Biomes.MUSHROOM_FIELDS);
            case "minecraft:camel":
                return biome.is(ModBiomeTags.CAMEL_BIOMES);
            case "minecraft:llama":
                return biome.is(ModBiomeTags.LLAMA_BIOMES);
            case "minecraft:goat":
                return biome.is(ModBiomeTags.GOAT_BIOMES);
            case "minecraft:horse":
            case "minecraft:donkey":
            case "minecraft:mule":
                return biome.is(ModBiomeTags.HORSE_BIOMES);
            case "minecraft:cow":
            case "minecraft:sheep":
            case "minecraft:pig":
                return biome.is(ModBiomeTags.FARM_ANIMAL_BIOMES);
            case "minecraft:chicken":
                return biome.is(ModBiomeTags.CHICKEN_BIOMES);
            case "minecraft:rabbit":
                return true;
            default:
                return biome.is(ModBiomeTags.DEFAULT_PASSIVE_BIOMES);
        }
    }
    private static boolean spawnAnimalNearPlayer(ServerLevel level, Player player, String animalType, int radius) {
        ResourceLocation entityKey = ResourceLocation.tryParse(animalType);
        if (entityKey == null) return false;
        var entityType = ForgeRegistries.ENTITY_TYPES.getValue(entityKey);
        if (entityType == null) return false;

        int minSpawnDist = Math.min(36, radius / 2);
        int minSpawnDistSqr = minSpawnDist * minSpawnDist;
        var lookVec = player.getLookAngle();

        for (int attempt = 0; attempt < 20; attempt++) {
            int offsetX = RNG.nextInt(radius * 2 + 1) - radius;
            int offsetZ = RNG.nextInt(radius * 2 + 1) - radius;
            double distSqr = offsetX * offsetX + offsetZ * offsetZ;
            if (distSqr < minSpawnDistSqr) continue;

            // Avoid popping into existence directly in front of the player's camera
            double dist = Math.sqrt(distSqr);
            double dot = (offsetX / dist) * lookVec.x + (offsetZ / dist) * lookVec.z;
            if (dot > 0.25 && dist < 56.0) continue;

            int x = player.getBlockX() + offsetX;
            int z = player.getBlockZ() + offsetZ;
            BlockPos checkPos = new BlockPos(x, player.getBlockY(), z);
            if (!level.isLoaded(checkPos)) continue;

            int groundY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            BlockPos groundPos = new BlockPos(x, groundY - 1, z);
            BlockPos spawnPos = new BlockPos(x, groundY, z);

            BlockState groundState = level.getBlockState(groundPos);
            BlockState spawnState = level.getBlockState(spawnPos);

            if (!groundState.isSolid()) continue;
            if (!spawnState.isAir()) continue;
            if (groundState.getBlock() instanceof LeavesBlock) continue;
            if (level.getRawBrightness(spawnPos, 0) <= 8) continue;
            if (spawnState.is(Blocks.WATER)) continue;

            String groundBlock = groundState.getBlock().toString().toLowerCase();
            boolean isNaturalGround = groundBlock.contains("grass") ||
                    groundBlock.contains("dirt") ||
                    groundBlock.contains("podzol") ||
                    groundBlock.contains("mycelium") ||
                    groundBlock.contains("sand") ||
                    groundBlock.contains("gravel") ||
                    groundBlock.contains("snow");
            if (!isNaturalGround) continue;

            if (!isValidBiomeForAnimal(level, groundPos, animalType)) continue;

            var entity = entityType.create(level);
            if (entity instanceof Animal animal) {
                animal.moveTo(x + 0.5, groundY, z + 0.5, RNG.nextFloat() * 360.0F, 0.0F);
                animal.finalizeSpawn(level, level.getCurrentDifficultyAt(spawnPos), MobSpawnType.NATURAL, null, null);
                level.addFreshEntity(animal);
                return true;
            }
        }
        return false;
    }

    private static boolean isPersistent(ServerLevel level, Animal animal) {
        if (animal instanceof TamableAnimal ta && ta.isTame()) return true;
        if (animal instanceof Saddleable s && s.isSaddled()) return true;
        if (animal.isLeashed()) return true;
        if (animal.hasCustomName()) return true;
        if (animal.isInLove()) return true;
        if (animal.isBaby()) return true;
        if (animal.isPersistenceRequired()) return true;
// Protect livestock kept near fences or fence gates (player pens)
        BlockPos pos = animal.blockPosition();
        for (BlockPos check : BlockPos.betweenClosed(pos.offset(-5, -1, -5), pos.offset(5, 2, 5))) {
            BlockState state = level.getBlockState(check);
            if (state.is(BlockTags.FENCES) || state.is(BlockTags.FENCE_GATES)) {
                return true;
            }
        }
        return false;
    }
}
