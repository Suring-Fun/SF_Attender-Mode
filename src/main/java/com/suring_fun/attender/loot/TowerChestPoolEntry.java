package com.suring_fun.attender.loot;

import com.mojang.serialization.MapCodec;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntry;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer;

import java.util.Optional;
import java.util.function.Consumer;

/**
 * Defines the loot distribution rules for the Tower Chest feature.
 * This class acts as a singleton container that expands raw loot entries based on the player's luck modifier.
 */
public class TowerChestPoolEntry extends LootPoolEntryContainer {

    /**
     * Static instance of the TowerChestPoolEntry class, enforcing the singleton pattern.
     */
    public static final TowerChestPoolEntry INSTANCE = new TowerChestPoolEntry();
    /**
     * MapCodec used for serializing and deserializing TowerChestPoolEntry instances within the loot tables.
     */
    public static final MapCodec<TowerChestPoolEntry> CODEC = MapCodec.unit(INSTANCE);

    /**
     * Private constructor to enforce the singleton pattern and initialize the base container.
     */
    private TowerChestPoolEntry() {
        super(Optional.empty(), Optional.empty());
    }

    /**
     * Provides the MapCodec for this loot pool entry container, allowing it to be correctly deserialized.
     *
     * @return The MapCodec associated with this entry container.
     */
    @Override
    public MapCodec<? extends LootPoolEntryContainer> codec() {
        return CODEC;
    }

    /**
     * Expands the raw loot pool entries based on the provided context and consumer.
     * This method determines which items are dropped based on random chance, with probabilities scaled by the player's luck level.
     *
     * @param context The loot context providing access to random number generation and luck values.
     * @param output A consumer function to accept the created LootPoolEntry instances.
     * @return true if any item was dropped during the expansion process, false otherwise.
     */
    @Override
    protected boolean expandRaw(LootContext context, Consumer<LootPoolEntry> output) {
        RandomSource random = context.getRandom();
        // Luck level: 0.0f for no luck, 1.0f for Luck I, 2.0f for Luck II, and so on.
        float luck = context.getLuck();
        // Adds 10% chance for every level of luck (e.g., Luck I adds 0.10f to the base chance).
        float luckBonus = Math.max(0.0f, luck * 0.10f);

        boolean anyDropped = false;

        // 1. Bow and Arrows: Base chance of 50%, increased by luck bonus.
        if (random.nextFloat() < (0.50f + luckBonus)) {
            output.accept(entry(new ItemStack(Items.BOW, 1)));
            output.accept(entry(new ItemStack(Items.ARROW, 64)));
            anyDropped = true;
        }

        // 2. Ender Pearls: Base chance of 50%, increased by luck bonus. Quantity is randomized between 4 and 16.
        if (random.nextFloat() < (0.50f + luckBonus)) {
            int pearls = random.nextIntBetweenInclusive(4, 16);
            output.accept(entry(new ItemStack(Items.ENDER_PEARL, pearls)));
            anyDropped = true;
        }

        // 3. Iron Axe: Base chance of 30%, increased by luck bonus.
        if (random.nextFloat() < (0.30f + luckBonus)) {
            output.accept(entry(new ItemStack(Items.IRON_AXE, 1)));
            anyDropped = true;
        }

        // 4. Apples: Base chance of 20%, increased by luck bonus. Quantity is randomized between 2 and 3.
        if (random.nextFloat() < (0.20f + luckBonus)) {
            int apples = random.nextIntBetweenInclusive(2, 3);
            output.accept(entry(new ItemStack(Items.APPLE, apples)));
            anyDropped = true;
        }

        // 5. Bread: This item is only considered if no other primary loot has been dropped.
        // The chance decreases as luck increases, simulating diminishing returns for common food items.
        if (!anyDropped) {
            int breadCount = random.nextIntBetweenInclusive(2, 3);
            output.accept(entry(new ItemStack(Items.BREAD, breadCount)));
        }

        return true;
    }

    /**
     * Helper method to create a LootPoolEntry for a given ItemStack.
     * This entry has a fixed weight of 1 and ensures the item stack is copied when created.
     *
     * @param stack The ItemStack to be created for the loot entry.
     * @return A configured LootPoolEntry.
     */
    private static LootPoolEntry entry(ItemStack stack) {
        return new LootPoolEntry() {
            @Override
            public int getWeight(float luck) {
                return 1;
            }

            @Override
            public void createItemStack(Consumer<ItemStack> stackConsumer, LootContext lootContext) {
                // Create a copy of the stack to ensure the original template is not modified.
                stackConsumer.accept(stack.copy());
            }
        };
    }
}
