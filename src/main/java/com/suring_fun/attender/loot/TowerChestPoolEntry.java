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
        float luck = context.getLuck(); // 0.0f без удачи, 1.0f с Удачей I, 2.0f с Удачей II и т.д.
        float luckBonus = Math.max(0.0f, luck * 0.10f); // +10% к шансу за каждый уровень удачи

        boolean anyDropped = false;

        // 1. Лук и стак стрел (50% + 10% за уровень удачи)
        if (random.nextFloat() < (0.50f + luckBonus)) {
            output.accept(entry(new ItemStack(Items.BOW, 1)));
            output.accept(entry(new ItemStack(Items.ARROW, 64)));
            anyDropped = true;
        }

        // 2. Эндер-жемчуг 4–16 шт (50% + 10% за уровень удачи)
        if (random.nextFloat() < (0.50f + luckBonus)) {
            int pearls = random.nextIntBetweenInclusive(4, 16);
            output.accept(entry(new ItemStack(Items.ENDER_PEARL, pearls)));
            anyDropped = true;
        }

        // 3. Железный топор (30% + 10% за уровень удачи)
        if (random.nextFloat() < (0.30f + luckBonus)) {
            output.accept(entry(new ItemStack(Items.IRON_AXE, 1)));
            anyDropped = true;
        }

        // 4. Яблоки 2–3 шт (20% + 10% за уровень удачи)
        if (random.nextFloat() < (0.20f + luckBonus)) {
            int apples = random.nextIntBetweenInclusive(2, 3);
            output.accept(entry(new ItemStack(Items.APPLE, apples)));
            anyDropped = true;
        }

        // 5. Хлеб (при Удаче I шанс падает с 14% до 5.04%, при Удаче II — до 1.2%)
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
