package com.suring_fun.attender.entity.attender;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.function.BiPredicate;

/**
 * A mob entity that extends AttenderMob, specifically designed to interact with
 * gold blocks in the Nether biome.
 */
public class NetherAttenderMob extends AttenderMob {

    // ==================== FIELDS ====================
    /**
     * A predicate used to check if a given block position contains a gold-related block.
     * This includes Gold Blocks, Raw Gold Blocks, Gilded Blackstone, and Nether Gold Ore.
     */
    public static final BiPredicate<Level, BlockPos> GOLD_PREDICATE = (level, pos) -> {
        BlockState state = level.getBlockState(pos);
        return state.is(Blocks.GOLD_BLOCK)
                || state.is(Blocks.RAW_GOLD_BLOCK)
                || state.is(Blocks.GILDED_BLACKSTONE)
                || state.is(Blocks.NETHER_GOLD_ORE);
    };

    // ==================== METHODS ====================

    /**
     * Constructs a new NetherAttenderMob.
     *
     * @param type  The type of entity this mob represents.
     * @param level The level the entity is spawned in.
     */
    public NetherAttenderMob(EntityType<? extends AttenderMob> type, Level level) {
        super(type, level);
    }

    /**
     * Overrides the method to set up the curiosity goals for this mob.
     * This configures the mob to seek out doors, gold blocks, and consume blocks to
     * multiply gold.
     */
    @Override
    protected void addCuriosityGoals() {
        // Add a goal to seek doors.
        this.goalSelector.addGoal(2, new CuriosityToObjectGoal(this, CuriosityToObjectGoal.DOOR_PREDICATE));
        // Add a goal to seek gold blocks.
        this.goalSelector.addGoal(2, new CuriosityToObjectGoal(this, GOLD_PREDICATE));
        // Add a goal to consume blocks to multiply gold.
        this.goalSelector.addGoal(1, new ConsumeBlockToMultiplyOrGrowGoal(this, GOLD_PREDICATE));
        this.goalSelector.addGoal(1, new FlyingOpenDoorGoal(this));
    }

    /**
     * Determines if this entity is immune to fire and lava.
     *
     * @return true if the entity is immune to fire and lava, false otherwise.
     */
    @Override
    public boolean fireImmune() {
        return true; // Safe in Nether lava & fire (great for riding over lava lakes!)
    }

    /**
     * Handles the explosion effect when this entity detonates.
     *
     * @param level  The server level where the explosion occurs.
     * @param radius The radius of the explosion.
     */
    @Override
    protected void detonate(ServerLevel level, float radius) {
        // Incendiary explosion: sets fire around the crater!
        level.explode(
                this,
                getExplosionDamageSource(level),
                null,
                this.getX(),
                this.getY(),
                this.getZ(),
                radius,
                true,
                Level.ExplosionInteraction.MOB);
    }

    /**
     * Awards loot when this entity is killed.
     *
     * @param level   The server level where the loot is awarded.
     * @param wasBaby Indicates whether the entity was a baby when killed.
     */
    @Override
    protected void awardKillLoot(ServerLevel level, boolean wasBaby) {
        if (this.lastHurtByPlayerMemoryTime > 0) {
            // Award experience orb based on whether it was a baby.
            ExperienceOrb.award(level, this.position(), wasBaby ? 12 : 5);

            // Determine the number of gold nuggets to award.
            int nuggets = wasBaby ? 2 + level.getRandom().nextInt(3) : 4 + level.getRandom().nextInt(5);
            // Add an item entity containing the calculated number of gold nuggets.
            level.addFreshEntity(new ItemEntity(level, this.getX(), this.getY(), this.getZ(),
                    new ItemStack(Items.GOLD_NUGGET, nuggets)));

            // Conditionally award a gold ingot if it wasn't a baby and a random chance
            // succeeds.
            if (!wasBaby && level.getRandom().nextFloat() < 0.35f) {
                level.addFreshEntity(new ItemEntity(level, this.getX(), this.getY(), this.getZ(),
                        new ItemStack(Items.GOLD_INGOT, 1)));
            }
        }
    }

    /**
     * Handles the tick logic for the attender, such as particle effects.
     *
     * @param level The server level where the tick is processed.
     */
    @Override
    protected void onAttenderTick(ServerLevel level) {
        // Emit subtle flame sparks while flying based on a random chance.
        if (level.getRandom().nextInt(5) == 0) {
            level.sendParticles(ParticleTypes.FLAME, this.getX(), this.getY() + 0.4, this.getZ(), 1, 0.2, 0.2, 0.2,
                    0.01);
        }
    }

    /**
     * Checks if mob can eat it to multiply or grow up.
     *
     * @param stack item that is offered.
     * @return true if it can be eaten.
     */
    public boolean isConsumableByMob(ItemStack stack) {
        return stack.is(Items.GUNPOWDER)
                || stack.is(Items.GOLD_NUGGET)
                || stack.is(Items.GOLDEN_HELMET)
                || stack.is(Items.GOLDEN_CHESTPLATE)
                || stack.is(Items.GOLDEN_LEGGINGS);
    }
}
