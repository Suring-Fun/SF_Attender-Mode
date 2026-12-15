package com.suring_fun.attender.entity;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;

import java.util.Comparator;
import java.util.EnumSet;

public class FollowArmedMilitiaGoal extends Goal {
    private final CaveVillager villager;
    private final double speedModifier;
    private final double linkRange;
    private final double stopDistance;
    private final int maxChainLength;

    private LivingEntity anchor;
    private int scanCooldown = 0;
    private int repathCooldown = 0;

    public FollowArmedMilitiaGoal(CaveVillager villager, double speedModifier, double linkRange, double stopDistance,
            int maxChainLength) {
        this.villager = villager;
        this.speedModifier = speedModifier;
        this.linkRange = linkRange;
        this.stopDistance = stopDistance;
        this.maxChainLength = maxChainLength;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (!this.villager.isCursed()) {
            resetMilitiaState();
            return false;
        }

        // Если боец сейчас дерётся — ставим движение в колонне на паузу, но НЕ забываем
        // ведущего!
        if (this.villager.getTarget() != null) {
            if (!isAnchorValidForCombat(this.anchor)) {
                resetMilitiaState();
            }
            return false;
        }

        if (--this.scanCooldown > 0 && isAnchorValid(this.anchor)) {
            updateRankFromAnchor();
            return true;
        }
        this.scanCooldown = 5;

        return findBestAnchor();
    }

    @Override
    public void stop() {
        // Сбрасываем привязку только если цель остановилась НЕ из-за начала боя
        if (this.villager.getTarget() == null) {
            resetMilitiaState();
        }
        this.villager.getNavigation().stop();
    }

    // Мягкая проверка ведущего на время боя (разрешаем отбежать до 14 блоков)
    private boolean isAnchorValidForCombat(LivingEntity entity) {
        if (entity == null || !entity.isAlive()) {
            return false;
        }
        if (this.villager.distanceToSqr(entity) > 196.0) { // 14 * 14
            return false;
        }
        if (entity instanceof Player player) {
            return CaveVillager.hasWeaponInAnyHand(player);
        }
        if (entity instanceof CaveVillager other) {
            return other.isCursed() && other.getMilitiaRank() >= 0;
        }
        return false;
    }

    @Override
    public boolean canContinueToUse() {
        if (!this.villager.isCursed() || this.villager.getTarget() != null) {
            resetMilitiaState();
            return false;
        }
        if (--this.scanCooldown <= 0) {
            this.scanCooldown = 5;
            if (!findBestAnchor()) {
                return false;
            }
        }
        if (isAnchorValid(this.anchor)) {
            updateRankFromAnchor();
            return true;
        }
        resetMilitiaState();
        return false;
    }

    @Override
    public void start() {
        this.repathCooldown = 0;
    }

    private void resetMilitiaState() {
        if (this.anchor instanceof CaveVillager prevLeader && prevLeader.getMilitiaFollower() == this.villager) {
            prevLeader.setMilitiaFollower(null);
        }
        this.anchor = null;
        this.villager.setMilitiaAnchor(null);
        this.villager.setMilitiaRank(999);
    }

    private void attachTo(LivingEntity newAnchor, int newRank) {
        if (this.anchor != newAnchor && this.anchor instanceof CaveVillager prevLeader) {
            if (prevLeader.getMilitiaFollower() == this.villager) {
                prevLeader.setMilitiaFollower(null);
            }
        }
        this.anchor = newAnchor;
        this.villager.setMilitiaAnchor(newAnchor);
        this.villager.setMilitiaRank(newRank);
        if (newAnchor instanceof CaveVillager leader) {
            leader.setMilitiaFollower(this.villager);
        }
    }

    private void updateRankFromAnchor() {
        if (this.anchor instanceof Player) {
            this.villager.setMilitiaRank(0);
        } else if (this.anchor instanceof CaveVillager other) {
            this.villager.setMilitiaRank(other.getMilitiaRank() + 1);
        }
    }

    @Override
    public void tick() {
        if (this.anchor == null) {
            return;
        }

        this.villager.getLookControl().setLookAt(this.anchor, 15.0f, (float) this.villager.getMaxHeadXRot());

        double distSqr = this.villager.distanceToSqr(this.anchor);
        double stopDistSqr = this.stopDistance * this.stopDistance;

        if (distSqr > stopDistSqr) {
            // Пересчитываем путь раз в 4 тика, чтобы моб ровно шёл по центрам блоков
            // (особенно на мостиках в 1 блок)
            if (--this.repathCooldown <= 0 || this.villager.getNavigation().isDone()) {
                this.repathCooldown = 4;
                this.villager.getNavigation().moveTo(this.anchor, this.speedModifier);
            }
        } else {
            // Подошли на дистанцию строя — просто останавливаемся, без отталкивания назад
            this.repathCooldown = 0;
            this.villager.getNavigation().stop();
        }
    }

    private boolean findBestAnchor() {
        var searchBox = this.villager.getBoundingBox().inflate(this.linkRange);

        // 1. Ищем игрока с оружием в руках
        var players = this.villager.level().getEntitiesOfClass(
                Player.class,
                searchBox,
                p -> p.isAlive() && !p.isSpectator() && CaveVillager.hasWeaponInAnyHand(p));

        if (!players.isEmpty()) {
            var nearestPlayer = players.stream()
                    .min(Comparator.comparingDouble(this.villager::distanceToSqr))
                    .orElse(null);

            if (nearestPlayer != null) {
                // Проверяем, не занято ли уже место №0 прямо за этим игроком другим жителем
                var existingPointMan = this.villager.level().getEntitiesOfClass(
                        CaveVillager.class,
                        nearestPlayer.getBoundingBox().inflate(this.linkRange),
                        other -> other != this.villager
                                && other.isAlive()
                                && other.isCursed()
                                && other.getMilitiaRank() == 0
                                && other.getMilitiaAnchor() == nearestPlayer);

                // Если место №0 свободно (или его занимаем мы сами) — встаём первым за игроком
                if (existingPointMan.isEmpty()) {
                    attachTo(nearestPlayer, 0);
                    return true;
                }
            }
        }

        // 2. Ищем соседа в цепи, у которого свободен слот ведомого (strict single-file)
        int currentRank = this.villager.getMilitiaRank();
        var freeNeighbors = this.villager.level().getEntitiesOfClass(
                CaveVillager.class,
                searchBox,
                other -> other != this.villager
                        && other.isAlive()
                        && other.isCursed()
                        && other.getMilitiaRank() >= 0
                        && this.maxChainLength > other.getMilitiaRank()
                        && currentRank >= other.getMilitiaRank()
                        && other.isFollowerSlotFree(this.villager));

        if (!freeNeighbors.isEmpty()) {
            // Выбираем свободное звено с наименьшим рангом (чтобы мгновенно закрывать
            // разрывы в середине строя, а иначе вставать в хвост)
            var bestLeader = freeNeighbors.stream()
                    .min(Comparator.comparingInt(CaveVillager::getMilitiaRank)
                            .thenComparingDouble(this.villager::distanceToSqr))
                    .orElse(null);

            if (bestLeader != null) {
                attachTo(bestLeader, bestLeader.getMilitiaRank() + 1);
                return true;
            }
        }

        resetMilitiaState();
        return false;
    }

    private boolean isAnchorValid(LivingEntity entity) {
        if (entity == null || !entity.isAlive()) {
            return false;
        }
        double maxDist = this.linkRange + 3.0;
        if (this.villager.distanceToSqr(entity) > maxDist * maxDist) {
            return false;
        }
        if (entity instanceof Player player) {
            return CaveVillager.hasWeaponInAnyHand(player);
        }
        if (entity instanceof CaveVillager other) {
            return other.isCursed()
                    && other.getMilitiaRank() >= 0
                    && this.maxChainLength > other.getMilitiaRank()
                    && this.villager.getMilitiaRank() > other.getMilitiaRank()
                    && other.getMilitiaFollower() == this.villager;
        }
        return false;
    }
}
