package com.suring_fun.attender.entity.cave_villager;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

public final class MilitiaNodeUtils {

    private MilitiaNodeUtils() {
    }

    @Nullable
    public static LivingEntity getLeader(LivingEntity entity) {
        return entity instanceof MilitiaNode node ? node.attender$getMilitiaLeader() : null;
    }

    @Nullable
    public static CaveVillager getFollower(LivingEntity entity) {
        return entity instanceof MilitiaNode node ? node.attender$getMilitiaFollower() : null;
    }

    /**
     * Проверяет, валиден ли ведомый у этого узла, и автоматически чистит ссылку, если он умер или выгружен.
     */
    @Nullable
    public static CaveVillager getValidFollower(LivingEntity leader) {
        CaveVillager follower = getFollower(leader);
        if (follower == null) {
            return null;
        }
        if (!follower.isAlive() || follower.isRemoved() || !follower.isCursed() || getLeader(follower) != leader) {
            if (leader instanceof MilitiaNode node) {
                node.attender$setMilitiaFollower(null);
            }
            return null;
        }
        return follower;
    }

    /**
     * Аккуратно вырезает жителя из списка и смыкает образовавшийся разрыв между его ведущим и ведомым.
     */
    public static void unlink(CaveVillager villager) {
        if (!(villager instanceof MilitiaNode node)) {
            return;
        }

        LivingEntity prev = node.attender$getMilitiaLeader();
        CaveVillager next = node.attender$getMilitiaFollower();

        if (prev instanceof MilitiaNode prevNode && prevNode.attender$getMilitiaFollower() == villager) {
            prevNode.attender$setMilitiaFollower(next);
        }
        if (next instanceof MilitiaNode nextNode && nextNode.attender$getMilitiaLeader() == villager) {
            nextNode.attender$setMilitiaLeader(prev);
        }

        node.attender$setMilitiaLeader(null);
        node.attender$setMilitiaFollower(null);
    }

    /**
     * Встраивает жителя (novice) сразу после целевого узла (target — игрок или другой боец).
     */
    public static void insertAfter(LivingEntity target, CaveVillager novice) {
        if (target == novice || !(target instanceof MilitiaNode targetNode) || !(novice instanceof MilitiaNode noviceNode)) {
            return;
        }

        // 1. Вынимаем novice из старой позиции, если он уже был в цепи
        unlink(novice);

        // 2. Берём актуального ведомого за target
        CaveVillager nextAfterTarget = getValidFollower(target);

        // 3. Связываем target <-> novice
        targetNode.attender$setMilitiaFollower(novice);
        noviceNode.attender$setMilitiaLeader(target);

        // 4. Если за target уже кто-то шёл — ставим его за спину novice
        if (nextAfterTarget != null && nextAfterTarget != novice && nextAfterTarget instanceof MilitiaNode nextNode) {
            noviceNode.attender$setMilitiaFollower(nextAfterTarget);
            nextNode.attender$setMilitiaLeader(novice);
        }
    }

    /**
     * Поднимается от любого узла вверх по цепочке до командира-игрока (с защитой от петель).
     */
    @Nullable
    public static Player resolveRootPlayer(LivingEntity start, int maxSteps) {
        LivingEntity curr = start;
        int steps = 0;

        while (curr != null && maxSteps > steps) {
            if (curr instanceof Player player) {
                return (player.isAlive() && !player.isSpectator() && CaveVillager.hasWeaponInAnyHand(player))
                        ? player
                        : null;
            }
            if (curr instanceof CaveVillager cv) {
                if (!cv.isAlive() || cv.isRemoved() || !cv.isCursed()) {
                    return null;
                }
                curr = getLeader(cv);
            } else {
                return null;
            }
            steps++;
        }
        return null;
    }

    /**
     * Вычисляет текущий ранг жителя (0 — сразу за игроком, 1 — второй и т.д., 999 — не в строю).
     */
    public static int computeRank(CaveVillager villager, int maxSteps) {
        LivingEntity curr = getLeader(villager);
        int rank = 0;

        while (curr != null && maxSteps > rank) {
            if (curr instanceof Player player) {
                return (player.isAlive() && !player.isSpectator() && CaveVillager.hasWeaponInAnyHand(player))
                        ? rank
                        : 999;
            }
            if (curr instanceof CaveVillager cv) {
                if (!cv.isAlive() || cv.isRemoved() || !cv.isCursed()) {
                    return 999;
                }
                curr = getLeader(cv);
                rank++;
            } else {
                return 999;
            }
        }
        return 999;
    }
}
