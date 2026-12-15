package com.suring_fun.attender.entity.attender;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.function.BiPredicate;

public class NetherAttenderMob extends AttenderMob {

    public NetherAttenderMob(EntityType<? extends AttenderMob> type, Level level) {
        super(type, level);
    }

    public static final BiPredicate<Level, BlockPos> GOLD_PREDICATE = (level, pos) -> {
        BlockState state = level.getBlockState(pos);
        return state.is(Blocks.GOLD_BLOCK)
                || state.is(Blocks.RAW_GOLD_BLOCK)
                || state.is(Blocks.GILDED_BLACKSTONE)
                || state.is(Blocks.NETHER_GOLD_ORE);
    };

    @Override
    protected void addCuriosityGoals() {
        this.goalSelector.addGoal(2, new CuriosityToObjectGoal(this, CuriosityToObjectGoal.DOOR_PREDICATE));
        this.goalSelector.addGoal(2, new CuriosityToObjectGoal(this, GOLD_PREDICATE));
        this.goalSelector.addGoal(1, new ConsumeBlockToMultiplyGoal(this, GOLD_PREDICATE));
    }

    @Override
    public boolean fireImmune() {
        return true; // Safe in Nether lava & fire (great for riding over lava lakes!)
    }

    @Override
    protected void detonate(ServerLevel level, float radius) {
        // Incendiary explosion: sets fire around the crater!
        level.explode(
                this,
                this.getX(),
                this.getY(),
                this.getZ(),
                radius,
                true,
                Level.ExplosionInteraction.MOB);
    }

    @Override
    protected void awardKillLoot(ServerLevel level, boolean wasBaby) {
        if (this.lastHurtByPlayerMemoryTime > 0) {
            ExperienceOrb.award(level, this.position(), wasBaby ? 12 : 5);

            int nuggets = wasBaby ? 2 + level.getRandom().nextInt(3) : 4 + level.getRandom().nextInt(5);
            level.addFreshEntity(new ItemEntity(level, this.getX(), this.getY(), this.getZ(),
                    new ItemStack(Items.GOLD_NUGGET, nuggets)));

            if (!wasBaby && level.getRandom().nextFloat() < 0.35f) {
                level.addFreshEntity(new ItemEntity(level, this.getX(), this.getY(), this.getZ(),
                        new ItemStack(Items.GOLD_INGOT, 1)));
            }
        }
    }

    @Override
    protected void onAttenderTick(ServerLevel level) {
        // Emit subtle flame sparks while flying
        if (level.getRandom().nextInt(5) == 0) {
            level.sendParticles(ParticleTypes.FLAME, this.getX(), this.getY() + 0.4, this.getZ(), 1, 0.2, 0.2, 0.2,
                    0.01);
        }
    }
}
