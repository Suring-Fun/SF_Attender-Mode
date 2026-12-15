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

public class AttenderSpawnerBlockEntity extends BlockEntity {
    private int spawnDelay = 40; // First wave after 2 seconds

    public AttenderSpawnerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.ATTENDER_SPAWNER_BE, pos, state);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, AttenderSpawnerBlockEntity be) {
        if (!(level instanceof ServerLevel serverLevel))
            return;

        // 1. Only activate if a non-spectator player is within 36 blocks
        if (!serverLevel.hasNearbyAlivePlayer(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 36.0)) {
            return;
        }

        // 2. Emit flame/smoke particles every few ticks so players see it's active
        if (serverLevel.getRandom().nextInt(4) == 0) {
            serverLevel.sendParticles(
                    ParticleTypes.FLAME,
                    pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5,
                    2, 0.3, 0.2, 0.3, 0.01);
        }

        if (--be.spawnDelay > 0)
            return;

        // Reset cooldown: 3 to 7 seconds (60–140 ticks)
        be.spawnDelay = 60 + serverLevel.getRandom().nextInt(80);

        // 3. Cap local mobs within 12 blocks (now includes Endermen!)
        int nearbyMobs = serverLevel.getEntitiesOfClass(
                Mob.class,
                new AABB(pos).inflate(12.0),
                m -> m instanceof AttenderMob || m instanceof Skeleton || m instanceof Enderman).size();
        if (nearbyMobs >= 8)
            return;

        // 4. Spawn 2 mobs per wave: 55% Attender, 35% Skeleton, 10% rare Enderman
        for (int i = 0; i < 2; i++) {
            double x = pos.getX() + 0.5 + (serverLevel.getRandom().nextDouble() - 0.5) * 6.0;
            double y = pos.getY() + 1.0;
            double z = pos.getZ() + 0.5 + (serverLevel.getRandom().nextDouble() - 0.5) * 6.0;

            float roll = serverLevel.getRandom().nextFloat();
            Mob mob;
            if (roll < 0.3f) {
                mob = ModEntities.NETHER_ATTENDER.create(serverLevel, EntitySpawnReason.SPAWNER);
            }
            else if (roll < 0.725f) {
                mob = ModEntities.ATTENDER.create(serverLevel, EntitySpawnReason.SPAWNER);
            } else if (roll < 0.9f) {
                mob = EntityTypes.SKELETON.create(serverLevel, EntitySpawnReason.SPAWNER);
            } else {
                mob = EntityTypes.ENDERMAN.create(serverLevel, EntitySpawnReason.SPAWNER);
            }

            if (mob != null) {
                mob.snapTo(x, y, z, serverLevel.getRandom().nextFloat() * 360.0f, 0.0f);
                mob.finalizeSpawn(serverLevel, serverLevel.getCurrentDifficultyAt(pos), EntitySpawnReason.SPAWNER,
                        null);
                serverLevel.addFreshEntity(mob);
            }
        }
    }
}
