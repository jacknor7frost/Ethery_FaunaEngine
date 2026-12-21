package com.ethery.faunaengine.registry;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;

public class ModBiomeTags {

    public static final TagKey<Biome> CAMEL_BIOMES =
            TagKey.create(net.minecraft.core.registries.Registries.BIOME,
                    new ResourceLocation("etheryfaunaengine", "camel_biomes"));

    public static final TagKey<Biome> LLAMA_BIOMES =
            TagKey.create(net.minecraft.core.registries.Registries.BIOME,
                    new ResourceLocation("etheryfaunaengine", "llama_biomes"));

    public static final TagKey<Biome> GOAT_BIOMES =
            TagKey.create(net.minecraft.core.registries.Registries.BIOME,
                    new ResourceLocation("etheryfaunaengine", "goat_biomes"));

    public static final TagKey<Biome> HORSE_BIOMES =
            TagKey.create(net.minecraft.core.registries.Registries.BIOME,
                    new ResourceLocation("etheryfaunaengine", "horse_biomes"));

    public static final TagKey<Biome> FARM_ANIMAL_BIOMES =
            TagKey.create(net.minecraft.core.registries.Registries.BIOME,
                    new ResourceLocation("etheryfaunaengine", "farm_animal_biomes"));

    public static final TagKey<Biome> CHICKEN_BIOMES =
            TagKey.create(net.minecraft.core.registries.Registries.BIOME,
                    new ResourceLocation("etheryfaunaengine", "chicken_biomes"));

    public static final TagKey<Biome> DEFAULT_PASSIVE_BIOMES =
            TagKey.create(net.minecraft.core.registries.Registries.BIOME,
                    new ResourceLocation("etheryfaunaengine", "default_passive_biomes"));
}
