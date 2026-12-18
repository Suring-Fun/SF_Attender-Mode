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

/**
 * Represents an item that functions as a compass, searching for a specific biome type
 * (Blasted Wastes) in the vicinity.
 */
public class BlastedCompassItem extends Item {
    // ==================== FIELDS ====================

    /**
     * Constructs a new BlastedCompassItem with the specified properties.
     *
     * @param properties The properties to apply to the item.
     */
    public BlastedCompassItem(Properties properties) {
        super(properties);
    }

    // ==================== METHODS ====================

    /**
     * Handles the interaction when the item is used (right-clicked).
     * This method checks if the player is on a server level and attempts to find a
     * biome matching the 'BLASTED_WASTES_KEY' near the player.
     *
     * @param level The level the player is interacting with.
     * @param player The player performing the interaction.
     * @param hand The hand used for the interaction.
     * @return The result of the interaction.
     */
    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);

        // Check if the current level is a ServerLevel and the player is a ServerPlayer
        if (level instanceof ServerLevel serverLevel
                && player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
            serverPlayer.sendOverlayMessage(Component.literal("Searching for Blasted Wastes..."));

            // Attempt to find the closest biome that holds the 'BLASTED_WASTES_KEY'
            // Search radius is 6400 blocks, with a search area of 64x64x64 around the player.
            Pair<BlockPos, Holder<Biome>> found = serverLevel.findClosestBiome3d(
                    holder -> holder.is(ModEntities.BLASTED_WASTES_KEY),
                    player.blockPosition(),
                    6400,
                    64,
                    64);

            if (found != null) {
                BlockPos targetPos = found.getFirst();
                GlobalPos globalPos = GlobalPos.of(serverLevel.dimension(), targetPos);

                // Set the lodestone tracker on the item stack with the found global position
                stack.set(DataComponents.LODESTONE_TRACKER, new LodestoneTracker(Optional.of(globalPos), false));

                // Play a sound indicating the compass has locked onto the location
                serverLevel.playSound(null, player.blockPosition(), SoundEvents.LODESTONE_COMPASS_LOCK,
                        SoundSource.PLAYERS, 1.0f, 1.0f);
                serverPlayer.sendOverlayMessage(
                        Component.literal(
                                "Blasted Wastes located at X: " + targetPos.getX() + ", Z: " + targetPos.getZ()));
                // Add a cooldown to prevent spamming the search
                player.getCooldowns().addCooldown(stack, 60);
            } else {
                // Inform the player if no matching biome was found nearby
                serverPlayer.sendOverlayMessage(Component.literal("No Blasted Wastes found nearby."));
            }

        }
        return InteractionResult.SUCCESS;
    }
}
