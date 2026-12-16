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

/**
 * Defines the registration and setup for the Attender Spawner block, item, and block entity.
 */
public class ModBlocks {
    /** The unique identifier for the Attender Spawner block and related items. */
    public static final Identifier SPAWNER_ID = Identifier.fromNamespaceAndPath("sf_attender_mode", "attender_spawner");
    /** The ResourceKey for the Attender Spawner Block. */
    public static final ResourceKey<Block> SPAWNER_BLOCK_KEY = ResourceKey.create(Registries.BLOCK, SPAWNER_ID);
    /** The ResourceKey for the Attender Spawner Item. */
    public static final ResourceKey<Item> SPAWNER_ITEM_KEY = ResourceKey.create(Registries.ITEM, SPAWNER_ID);

    /**
     * Registers the Attender Spawner Block.
     * This block is configured with properties suitable for a durable, high-impact block.
     */
    public static final Block ATTENDER_SPAWNER = Registry.register(
        BuiltInRegistries.BLOCK,
        SPAWNER_BLOCK_KEY,
        new AttenderSpawnerBlock(BlockBehaviour.Properties.of()
            .setId(SPAWNER_BLOCK_KEY)
            .strength(50.0f, 1200.0f) // Blast-proof like Obsidian!
            .sound(SoundType.METAL)
            .noOcclusion()
            .requiresCorrectToolForDrops())
    );

    /**
     * Registers the Item associated with the Attender Spawner Block.
     */
    public static final Item ATTENDER_SPAWNER_ITEM = Registry.register(
        BuiltInRegistries.ITEM,
        SPAWNER_ITEM_KEY,
        new BlockItem(ATTENDER_SPAWNER, new Item.Properties().setId(SPAWNER_ITEM_KEY))
    );

    /**
     * Registers the Block Entity Type for the Attender Spawner block.
     */
    public static final BlockEntityType<AttenderSpawnerBlockEntity> ATTENDER_SPAWNER_BE = Registry.register(
        BuiltInRegistries.BLOCK_ENTITY_TYPE,
        SPAWNER_ID,
        FabricBlockEntityTypeBuilder.create(AttenderSpawnerBlockEntity::new, ATTENDER_SPAWNER).build()
    );

    /**
     * Initializes the registration process.
     * Static initialization triggers the registration of the defined blocks, items, and block entities.
     */
    public static void register() {
        // Static initialization triggers registration
    }
}
