package com.suring_fun.attender.block;

import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;

public class ModBlocks {
    public static final Identifier SPAWNER_ID = Identifier.fromNamespaceAndPath("sf_attender_mode", "attender_spawner");
    public static final ResourceKey<Block> SPAWNER_BLOCK_KEY = ResourceKey.create(Registries.BLOCK, SPAWNER_ID);
    public static final ResourceKey<Item> SPAWNER_ITEM_KEY = ResourceKey.create(Registries.ITEM, SPAWNER_ID);

    public static final Block ATTENDER_SPAWNER = Registry.register(
        BuiltInRegistries.BLOCK,
        SPAWNER_BLOCK_KEY,
        new AttenderSpawnerBlock(BlockBehaviour.Properties.of()
            .setId(SPAWNER_BLOCK_KEY)
            .strength(50.0f, 1200.0f) // Blast-proof like Obsidian!
            .sound(SoundType.METAL)
            .noOcclusion().
            requiresCorrectToolForDrops())
    );

    public static final Item ATTENDER_SPAWNER_ITEM = Registry.register(
        BuiltInRegistries.ITEM,
        SPAWNER_ITEM_KEY,
        new BlockItem(ATTENDER_SPAWNER, new Item.Properties().setId(SPAWNER_ITEM_KEY))
    );

    public static final BlockEntityType<AttenderSpawnerBlockEntity> ATTENDER_SPAWNER_BE = Registry.register(
        BuiltInRegistries.BLOCK_ENTITY_TYPE,
        SPAWNER_ID,
        FabricBlockEntityTypeBuilder.create(AttenderSpawnerBlockEntity::new, ATTENDER_SPAWNER).build()
    );

    public static void register() {
        // Static initialization triggers registration
    }
}
