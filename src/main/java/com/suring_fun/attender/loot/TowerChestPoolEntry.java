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

public class TowerChestPoolEntry extends LootPoolEntryContainer {

    public static final TowerChestPoolEntry INSTANCE = new TowerChestPoolEntry();
    public static final MapCodec<TowerChestPoolEntry> CODEC = MapCodec.unit(INSTANCE);

    private TowerChestPoolEntry() {
        super(Optional.empty(), Optional.empty());
    }

    @Override
    public MapCodec<? extends LootPoolEntryContainer> codec() {
        return CODEC;
    }

    @Override
    protected boolean expandRaw(LootContext context, Consumer<LootPoolEntry> output) {
        RandomSource random = context.getRandom();
        boolean anyDropped = false;

        // 1. Лук и стак стрел (шанс 50%)
        if (random.nextFloat() < 0.50f) {
            output.accept(entry(new ItemStack(Items.BOW, 1)));
            output.accept(entry(new ItemStack(Items.ARROW, 64)));
            anyDropped = true;
        }

        // 2. Эндер-жемчуг 4–16 шт (шанс 50%)
        if (random.nextFloat() < 0.50f) {
            int pearls = random.nextIntBetweenInclusive(4, 16);
            output.accept(entry(new ItemStack(Items.ENDER_PEARL, pearls)));
            anyDropped = true;
        }

        // 3. Железный топор (шанс 30%)
        if (random.nextFloat() < 0.30f) {
            output.accept(entry(new ItemStack(Items.IRON_AXE, 1)));
            anyDropped = true;
        }

        // 4. Яблоки 2–3 шт (шанс 20%)
        if (random.nextFloat() < 0.20f) {
            int apples = random.nextIntBetweenInclusive(2, 3);
            output.accept(entry(new ItemStack(Items.APPLE, apples)));
            anyDropped = true;
        }

        // 5. Если ничего из вышеперечисленного не выпало (шанс 14%) — 2–3 батона
        if (!anyDropped) {
            int breadCount = random.nextIntBetweenInclusive(2, 3);
            output.accept(entry(new ItemStack(Items.BREAD, breadCount)));
        }

        return true;
    }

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
