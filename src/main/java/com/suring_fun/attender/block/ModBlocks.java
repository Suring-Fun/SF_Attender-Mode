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
 * Manages the registration of the Attender Spawner block, its corresponding item, and its Block Entity Type.
 * This class centralizes the definition and setup for the explosive spawner mechanism.
 */
public class ModBlocks {
    /** The unique identifier used for the Attender Spawner block and related items within the mod's namespace. */
    public static final Identifier SPAWNER_ID = Identifier.fromNamespaceAndPath("sf_attender_mode", "attender_spawner");
    /** The ResourceKey used to register the Attender Spawner Block in the game registries. */
    public static final ResourceKey<Block> SPAWNER_BLOCK_KEY = ResourceKey.create(Registries.BLOCK, SPAWNER_ID);
    /** The ResourceKey used to register the Attender Spawner Item in the game registries. */
    public static final ResourceKey<Item> SPAWNER_ITEM_KEY = ResourceKey.create(Registries.ITEM, SPAWNER_ID);

    /**
     * The Attender Spawner Block instance. It is configured with high durability and a metallic sound.
     * This block acts as a gravity-affected explosive spawner.
     */
    public static final Block ATTENDER_SPAWNER = Registry.register(
        BuiltInRegistries.BLOCK,
        SPAWNER_BLOCK_KEY,
        new AttenderSpawnerBlock(BlockBehaviour.Properties.of()
            .setId(SPAWNER_BLOCK_KEY)
            .strength(50.0f, 1200.0f) // High strength to simulate blast resistance, similar to Obsidian.
            .sound(SoundType.METAL)
            .noOcclusion()
            .requiresCorrectToolForDrops())
    );

    /**
     * The Item instance associated with the Attender Spawner Block, allowing it to be placed in the world.
     */
    public static final Item ATTENDER_SPAWNER_ITEM = Registry.register(
        BuiltInRegistries.ITEM,
        SPAWNER_ITEM_KEY,
        new BlockItem(ATTENDER_SPAWNER, new Item.Properties().setId(SPAWNER_ITEM_KEY))
    );

    /**
     * The Block Entity Type used to manage the state and logic of the Attender Spawner block.
     */
    public static final BlockEntityType<AttenderSpawnerBlockEntity> ATTENDER_SPAWNER_BE = Registry.register(
        BuiltInRegistries.BLOCK_ENTITY_TYPE,
        SPAWNER_ID,
        FabricBlockEntityTypeBuilder.create(AttenderSpawnerBlockEntity::new, ATTENDER_SPAWNER).build()
    );

    /**
     * Executes the registration process for all defined blocks, items, and block entities.
     * This method is typically called during the mod's initialization phase.
     */
    public static void register() {
        // Registration is handled via static initialization of the constants above.
    }
}
