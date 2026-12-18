package com.suring_fun.attender.block;

import com.suring_fun.attender.entity.ModEntities;
import com.suring_fun.attender.entity.attender.AttenderMob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.entity.monster.skeleton.Skeleton;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * Block entity responsible for spawning Attender mobs in a timed sequence.
 * This block acts as an explosive spawner that activates when a player is nearby.
 */
public class AttenderSpawnerBlockEntity extends BlockEntity {
    /**
     * Initial spawn delay in ticks. This corresponds to the first wave occurring after 2 seconds.
     */
    private int spawnDelay = 40;

    /**
     * Constructs a new AttenderSpawnerBlockEntity.
     *
     * @param pos The position where the block entity is located.
     * @param state The current state of the block.
     */
    public AttenderSpawnerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.ATTENDER_SPAWNER_BE, pos, state);
    }

    /**
     * Handles the logic for spawning mobs based on proximity and cooldown timers.
     * This method is called every server tick.
     *
     * @param level The level instance where the block entity resides.
     * @param pos The position of the block entity.
     * @param state The state of the block.
     * @param be The BlockEntity instance.
     */
    public static void serverTick(Level level, BlockPos pos, BlockState state, AttenderSpawnerBlockEntity be) {
        // Ensure the level is a server-side level before proceeding with spawning logic.
        if (!(level instanceof ServerLevel serverLevel))
            return;

        // 1. Only activate if a non-spectator player is within 36 blocks of the spawner.
        if (!serverLevel.hasNearbyAlivePlayer(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 36.0)) {
            return;
        }

        // 2. Emit flame particles every few ticks to visually indicate the spawner is active.
        if (serverLevel.getRandom().nextInt(4) == 0) {
            serverLevel.sendParticles(
                    ParticleTypes.FLAME,
                    pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5,
                    2, 0.3, 0.2, 0.3, 0.01);
        }

        // If the spawn delay is greater than 0, we are currently waiting for the next spawn cycle.
        if (--be.spawnDelay > 0)
            return;

        // Reset cooldown: Set the next spawn delay to a random value between 60 and 140 ticks (3 to 7 seconds).
        be.spawnDelay = 60 + serverLevel.getRandom().nextInt(80);

        // 3. Cap local mobs within 12 blocks to prevent overwhelming the area.
        // Check the number of mobs of type AttenderMob, Skeleton, or Enderman within a 12-block radius.
        int nearbyMobs = serverLevel.getEntitiesOfClass(
                Mob.class,
                new AABB(pos).inflate(12.0),
                m -> m instanceof AttenderMob || m instanceof Skeleton || m instanceof Enderman).size();
        if (nearbyMobs >= 8)
            return;

        // 4. Spawn 2 mobs per wave, distributing them based on weighted probabilities.
        for (int i = 0; i < 2; i++) {
            // Calculate random position within a 12-block radius around the center, plus some jitter.
            double x = pos.getX() + 0.5 + (serverLevel.getRandom().nextDouble() - 0.5) * 6.0;
            double y = pos.getY() + 1.0;
            double z = pos.getZ() + 0.5 + (serverLevel.getRandom().nextDouble() - 0.5) * 6.0;

            float roll = serverLevel.getRandom().nextFloat();
            Mob mob;
            if (roll < 0.3f) {
                // 30% chance for Nether Attender
                mob = ModEntities.NETHER_ATTENDER.create(serverLevel, EntitySpawnReason.SPAWNER);
            }
            else if (roll < 0.725f) {
                // 42.5% chance for regular Attender
                mob = ModEntities.ATTENDER.create(serverLevel, EntitySpawnReason.SPAWNER);
            } else if (roll < 0.9f) {
                // 17.5% chance for Skeleton
                mob = EntityTypes.SKELETON.create(serverLevel, EntitySpawnReason.SPAWNER);
            } else {
                // 10% chance for rare Enderman
                mob = EntityTypes.ENDERMAN.create(serverLevel, EntitySpawnReason.SPAWNER);
            }

            if (mob != null) {
                // Set the mob's position and rotation randomly within the calculated bounds.
                mob.snapTo(x, y, z, serverLevel.getRandom().nextFloat() * 360.0f, 0.0f);
                // Finalize the spawn process, setting difficulty and spawn reason.
                mob.finalizeSpawn(serverLevel, serverLevel.getCurrentDifficultyAt(pos), EntitySpawnReason.SPAWNER,
                        null);
                // Add the newly created mob to the server level.
                serverLevel.addFreshEntity(mob);
            }
        }
    }
}
