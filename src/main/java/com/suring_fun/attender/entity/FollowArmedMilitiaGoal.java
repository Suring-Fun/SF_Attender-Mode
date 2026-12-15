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

        return findBestInsertionPoint();
    }

    @Override
    public boolean canContinueToUse() {
        if (!this.villager.isCursed() || this.villager.getTarget() != null) {
            if (this.villager.getTarget() == null) {
                resetMilitiaState();
            }
            return false;
        }
        if (--this.scanCooldown <= 0) {
            this.scanCooldown = 5;
            if (!isAnchorValid(this.anchor)) {
                return findBestInsertionPoint();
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

    @Override
    public void stop() {
        if (this.villager.getTarget() == null) {
            resetMilitiaState();
        }
        this.villager.getNavigation().stop();
    }

    private void resetMilitiaState() {
        // Если выходим из строя, смыкаем разрыв между нашим ведущим и нашим ведомым
        LivingEntity myLeader = this.anchor;
        CaveVillager myFollower = this.villager.getMilitiaFollower();

        if (myLeader instanceof CaveVillager leaderVillager && leaderVillager.getMilitiaFollower() == this.villager) {
            leaderVillager.setMilitiaFollower(myFollower);
        }
        if (myFollower != null && myFollower.isAlive() && myFollower.getMilitiaAnchor() == this.villager) {
            myFollower.setMilitiaAnchor(myLeader);
            if (myLeader instanceof Player) {
                myFollower.setMilitiaRank(0);
            } else if (myLeader instanceof CaveVillager lv) {
                myFollower.setMilitiaRank(lv.getMilitiaRank() + 1);
            }
        }

        this.anchor = null;
        this.villager.setMilitiaAnchor(null);
        this.villager.setMilitiaFollower(null);
        this.villager.setMilitiaRank(999);
    }

    private void insertAfter(LivingEntity targetNode) {
        if (this.anchor == targetNode) {
            updateRankFromAnchor();
            return;
        }

        // 1. Сначала аккуратно вынимаем себя из старого места в цепи (если мы уже
        // где-то стояли)
        resetMilitiaState();

        // 2. Смотрим, кто сейчас идёт сразу за targetNode
        CaveVillager displacedFollower = findCurrentFollowerOf(targetNode);

        // 3. Встаём сразу за targetNode
        this.anchor = targetNode;
        this.villager.setMilitiaAnchor(targetNode);
        if (targetNode instanceof Player) {
            this.villager.setMilitiaRank(0);
        } else if (targetNode instanceof CaveVillager leader) {
            this.villager.setMilitiaRank(leader.getMilitiaRank() + 1);
            leader.setMilitiaFollower(this.villager);
        }

        // 4. Если за targetNode уже кто-то шёл — перецепляем его за нашу спину
        if (displacedFollower != null && displacedFollower != this.villager) {
            this.villager.setMilitiaFollower(displacedFollower);
            displacedFollower.setMilitiaAnchor(this.villager);
            displacedFollower.setMilitiaRank(this.villager.getMilitiaRank() + 1);
        }
    }

    private CaveVillager findCurrentFollowerOf(LivingEntity node) {
        if (node instanceof CaveVillager cv) {
            CaveVillager f = cv.getMilitiaFollower();
            if (f != null && f.isAlive() && f.isCursed() && f.getMilitiaAnchor() == cv) {
                return f;
            }
            return null;
        }
        if (node instanceof Player player) {
            var list = this.villager.level().getEntitiesOfClass(
                    CaveVillager.class,
                    player.getBoundingBox().inflate(this.linkRange + 4.0),
                    other -> other != this.villager
                            && other.isAlive()
                            && other.isCursed()
                            && other.getMilitiaAnchor() == player);
            return list.isEmpty() ? null : list.get(0);
        }
        return null;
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

        // Не прерываем движение в прыжке над ямой или на лестнице, даже если уже вошли
        // в радиус stopDistance
        boolean mustFinishMovement = !this.villager.onGround() || this.villager.onClimbable();

        if (distSqr > stopDistSqr || mustFinishMovement) {
            if (--this.repathCooldown <= 0 || this.villager.getNavigation().isDone()) {
                this.repathCooldown = 4;
                this.villager.getNavigation().moveTo(this.anchor, this.speedModifier);
            }
        } else {
            this.repathCooldown = 0;
            this.villager.getNavigation().stop();
        }
    }

    private boolean findBestInsertionPoint() {
        var searchBox = this.villager.getBoundingBox().inflate(this.linkRange);

        // Шаг 1: Находим ближайшего игрока с оружием ИЛИ ближайшего участника ополчения
        Player rootPlayer = null;
        double bestSeedDistSqr = Double.MAX_VALUE;

        var players = this.villager.level().getEntitiesOfClass(
                Player.class,
                searchBox,
                p -> p.isAlive() && !p.isSpectator() && CaveVillager.hasWeaponInAnyHand(p));
        for (Player p : players) {
            double d = this.villager.distanceToSqr(p);
            if (bestSeedDistSqr > d) {
                bestSeedDistSqr = d;
                rootPlayer = p;
            }
        }

        var neighbors = this.villager.level().getEntitiesOfClass(
                CaveVillager.class,
                searchBox,
                other -> other != this.villager
                        && other.isAlive()
                        && other.isCursed()
                        && other.getMilitiaRank() >= 0
                        && this.maxChainLength > other.getMilitiaRank());
        for (CaveVillager neighbor : neighbors) {
            double d = this.villager.distanceToSqr(neighbor);
            if (bestSeedDistSqr > d) {
                // Поднимаемся по цепочке вверх, чтобы найти командира-игрока
                Player candidateRoot = resolveRootPlayer(neighbor);
                if (candidateRoot != null) {
                    bestSeedDistSqr = d;
                    rootPlayer = candidateRoot;
                }
            }
        }

        if (rootPlayer == null) {
            resetMilitiaState();
            return false;
        }

        // Шаг 2: Идём от командира (rootPlayer) вниз по всей цепочке и ищем физически
        // ближайший узел для вставки
        LivingEntity bestNode = rootPlayer;
        double minNodeDistSqr = this.villager.distanceToSqr(rootPlayer);

        LivingEntity cursor = findCurrentFollowerOf(rootPlayer);
        int safetySteps = 0;
        while (cursor instanceof CaveVillager member && this.maxChainLength > safetySteps) {
            if (member != this.villager) {
                double d = this.villager.distanceToSqr(member);
                if (minNodeDistSqr > d) {
                    minNodeDistSqr = d;
                    bestNode = member;
                }
            }
            cursor = findCurrentFollowerOf(member);
            safetySteps++;
        }

        // Защита: если вся цепь уже достигла лимита maxChainLength, не добавляем новых
        if (safetySteps >= this.maxChainLength) {
            resetMilitiaState();
            return false;
        }

        insertAfter(bestNode);
        return true;
    }

    private Player resolveRootPlayer(CaveVillager start) {
        LivingEntity curr = start;
        int steps = 0;
        while (curr != null && 30 > steps) {
            if (curr instanceof Player p) {
                return (p.isAlive() && !p.isSpectator() && CaveVillager.hasWeaponInAnyHand(p)) ? p : null;
            }
            if (curr instanceof CaveVillager cv) {
                if (!cv.isAlive() || !cv.isCursed()) {
                    return null;
                }
                curr = cv.getMilitiaAnchor();
            } else {
                return null;
            }
            steps++;
        }
        return null;
    }

    private boolean isAnchorValid(LivingEntity entity) {
        if (entity == null || !entity.isAlive()) {
            return false;
        }
        double maxDist = this.linkRange + 4.0;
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
                    && this.villager.getMilitiaRank() > other.getMilitiaRank();
        }
        return false;
    }

    private boolean isAnchorValidForCombat(LivingEntity entity) {
        if (entity == null || !entity.isAlive()) {
            return false;
        }
        if (this.villager.distanceToSqr(entity) > 196.0) {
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
}