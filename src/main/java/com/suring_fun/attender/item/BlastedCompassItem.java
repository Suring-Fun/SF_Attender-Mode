package com.suring_fun.attender.item;

import com.mojang.datafixers.util.Pair;
import com.suring_fun.attender.entity.ModEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;

import java.util.Optional;

public class BlastedCompassItem extends Item {
    public BlastedCompassItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);

        if (level instanceof ServerLevel serverLevel
                && player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
            serverPlayer.sendOverlayMessage(Component.literal("Searching for Blasted Wastes..."));

            Pair<BlockPos, Holder<Biome>> found = serverLevel.findClosestBiome3d(
                    holder -> holder.is(ModEntities.BLASTED_WASTES_KEY),
                    player.blockPosition(),
                    6400,
                    64,
                    64);

            if (found != null) {
                BlockPos targetPos = found.getFirst();
                GlobalPos globalPos = GlobalPos.of(serverLevel.dimension(), targetPos);

                stack.set(DataComponents.LODESTONE_TRACKER, new LodestoneTracker(Optional.of(globalPos), false));

                serverLevel.playSound(null, player.blockPosition(), SoundEvents.LODESTONE_COMPASS_LOCK,
                        SoundSource.PLAYERS, 1.0f, 1.0f);
                serverPlayer.sendOverlayMessage(
                        Component.literal(
                                "Blasted Wastes located at X: " + targetPos.getX() + ", Z: " + targetPos.getZ()));
                player.getCooldowns().addCooldown(stack, 60);
            } else {
                serverPlayer.sendOverlayMessage(Component.literal("No Blasted Wastes found nearby."));
            }

        }
        return InteractionResult.SUCCESS;
    }
}
