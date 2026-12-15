package com.suring_fun.attender.entity.attender;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.Level;

import java.util.function.BiPredicate;

public class ConsumeBlockToMultiplyGoal extends Goal {
    private final AttenderMob mob;
    private final BiPredicate<Level, BlockPos> foodPredicate;
    private int scanCooldown = 0;

    public ConsumeBlockToMultiplyGoal(AttenderMob mob, BiPredicate<Level, BlockPos> foodPredicate) {
        this.mob = mob;
        this.foodPredicate = foodPredicate;
        // No MOVE/LOOK flags needed: CuriosityToObjectGoal flies the Drone to the block,
        // and this Goal passively eats it the moment the Drone gets within 1 block!
    }

    @Override
    public boolean canUse() {
        if (this.mob.isBaby() || this.mob.isDyingBrick() || this.mob.isSpawningBabies()) {
            return false;
        }
        if (--this.scanCooldown > 0) {
            return false;
        }
        this.scanCooldown = 10; // Check every 0.5 seconds
        return true;
    }

    @Override
    public void start() {
        Level level = this.mob.level();
        BlockPos origin = this.mob.blockPosition();
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-1, -1, -1), origin.offset(1, 1, 1))) {
            if (this.foodPredicate.test(level, pos)) {
                level.destroyBlock(pos, false);
                level.playSound(null, pos, SoundEvents.GENERIC_EAT.value(), SoundSource.HOSTILE, 1.2f, 0.9f);
                this.mob.startBabySpawningFlash();
                break;
            }
        }
    }

    @Override
    public boolean canContinueToUse() {
        return false;
    }
}