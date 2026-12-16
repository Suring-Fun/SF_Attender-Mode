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
 * Represents a container for loot entries, specifically for a Tower Chest pool.
 * This class defines the rules for what items can be dropped from a tower chest based on luck modifiers.
 */
public class TowerChestPoolEntry extends LootPoolEntryContainer {

    /**
     * Static instance of the TowerChestPoolEntry class.
     */
    public static final TowerChestPoolEntry INSTANCE = new TowerChestPoolEntry();
    /**
     * MapCodec for serializing and deserializing TowerChestPoolEntry instances.
     */
    public static final MapCodec<TowerChestPoolEntry> CODEC = MapCodec.unit(INSTANCE);

    /**
     * Private constructor to enforce singleton pattern.
     */
    private TowerChestPoolEntry() {
        super(Optional.empty(), Optional.empty());
    }

    /**
     * Provides the MapCodec for this loot pool entry container.
     *
     * @return The MapCodec associated with this entry container.
     */
    @Override
    public MapCodec<? extends LootPoolEntryContainer> codec() {
        return CODEC;
    }

    /**
     * Expands the raw loot pool entries based on the provided context and consumer.
     * This method determines which items are dropped based on random chance modified by the luck level.
     *
     * @param context The loot context providing access to random number generation and luck values.
     * @param output A consumer function to accept the created LootPoolEntry instances.
     * @return true if any item was dropped, false otherwise.
     */
    @Override
    protected boolean expandRaw(LootContext context, Consumer<LootPoolEntry> output) {
        RandomSource random = context.getRandom();
        float luck = context.getLuck(); // Luck level: 0.0f for no luck, 1.0f for Luck I, 2.0f for Luck II, and so on.
        float luckBonus = Math.max(0.0f, luck * 0.10f); // Adds 10% chance for every level of luck.

        boolean anyDropped = false;

        // 1. Bow and Arrows (50% + 10% for luck level)
        if (random.nextFloat() < (0.50f + luckBonus)) {
            output.accept(entry(new ItemStack(Items.BOW, 1)));
            output.accept(entry(new ItemStack(Items.ARROW, 64)));
            anyDropped = true;
        }

        // 2. Ender Pearls (4-16 pieces, 50% + 10% for luck level)
        if (random.nextFloat() < (0.50f + luckBonus)) {
            int pearls = random.nextIntBetweenInclusive(4, 16);
            output.accept(entry(new ItemStack(Items.ENDER_PEARL, pearls)));
            anyDropped = true;
        }

        // 3. Iron Axe (30% + 10% for luck level)
        if (random.nextFloat() < (0.30f + luckBonus)) {
            output.accept(entry(new ItemStack(Items.IRON_AXE, 1)));
            anyDropped = true;
        }

        // 4. Apples (2-3 pieces, 20% + 10% for luck level)
        if (random.nextFloat() < (0.20f + luckBonus)) {
            int apples = random.nextIntBetweenInclusive(2, 3);
            output.accept(entry(new ItemStack(Items.APPLE, apples)));
            anyDropped = true;
        }

        // 5. Bread (Chance decreases with luck: 14% to 5.04% for Luck I, down to 1.2% for Luck II)
        if (!anyDropped) {
            int breadCount = random.nextIntBetweenInclusive(2, 3);
            output.accept(entry(new ItemStack(Items.BREAD, breadCount)));
        }

        return true;
    }

    /**
     * Helper method to create a LootPoolEntry for a given ItemStack.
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
                stackConsumer.accept(stack.copy());
            }
        };
    }
}
