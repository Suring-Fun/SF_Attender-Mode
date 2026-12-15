package com.suring_fun.attender.entity.attender;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

public class FlyToTargetGoal extends Goal {
    private final AttenderMob mob;
    private final double speedModifier;
    private int recalcTicks = 0;

    public FlyToTargetGoal(AttenderMob mob, double speedModifier) {
        this.mob = mob;
        this.speedModifier = speedModifier;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        LivingEntity target = this.mob.getTarget();
        return target != null && target.isAlive();
    }

    @Override
    public boolean canContinueToUse() {
        LivingEntity target = this.mob.getTarget();
        return target != null && target.isAlive();
    }

    @Override
    public void start() {
        this.recalcTicks = 0;
    }

    @Override
    public void stop() {
        this.mob.getNavigation().stop();
    }

    @Override
    public void tick() {
        LivingEntity target = this.mob.getTarget();
        if (target == null) {
            return;
        }

        // Поворачиваемся к цели каждый тик для плавной анимации и взрыва
        this.mob.getLookControl().setLookAt(target, 30.0f, 30.0f);

        double distSqr = this.mob.distanceToSqr(target);

        if (distSqr < 25.0) {
            // Ближняя дистанция (< 5 блоков): летим напрямую по прямой без 3D A*
            if (!this.mob.getNavigation().isDone()) {
                this.mob.getNavigation().stop();
            }
            this.mob.getMoveControl().setWantedPosition(
                    target.getX(),
                    target.getY() + target.getBbHeight() * 0.5,
                    target.getZ(),
                    this.speedModifier
            );
            this.recalcTicks = 0;
        } else {
            // Дальняя дистанция: пересчитываем 3D-путь раз в 12 тиков (+ случайный сдвиг 0–3 тика,
            // чтобы толпа дронов не считала пути в один и тот же тик)
            if (--this.recalcTicks <= 0) {
                this.recalcTicks = 12 + this.mob.getRandom().nextInt(4);
                this.mob.getNavigation().moveTo(target, this.speedModifier);
            }
        }
    }
}
