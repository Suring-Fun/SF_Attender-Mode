package com.suring_fun.attender.entity.cave_villager;

import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.ServerStopped;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.StartLevelTick;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.pathfinder.Path;

/**
 * NOTE: MilitiaNode support for LivingEntity is implemented via Mixins.
 * GlobalFollowMilitiaCalculator
 */
public class GlobalFollowMilitiaCalculator implements StartLevelTick, ServerStopped {

    private static class PathingInfo {
        private final CaveVillager villager;
        private ServerPlayer owner;
        private Path path;

        public PathingInfo(CaveVillager villager) {
            this.villager = villager;
            // owner и path по умолчанию инициализируются как null
        }

        // Меняем строго вместе
        public void updatePath(ServerPlayer owner, Path path) {
            this.owner = owner;
            this.path = path;
        }

        // Сброс состояния (удобно для ИИ в Minecraft)
        public void clearPath() {
            this.owner = null;
            this.path = null;
        }

        public CaveVillager villager() {
            return villager;
        }

        public ServerPlayer owner() {
            return owner;
        }

        public Path path() {
            return path;
        }
    }

    // XXX: Isn't it a qute heavy?

    public static int MAX_MILITIA_SEARCH_DPETH = 32;

    public GlobalFollowMilitiaCalculator() {

    }

    private List<ServerPlayer> players = new ArrayList<>();
    private List<PathingInfo> villagers = new ArrayList<>();

    public static void registerDefault() {
        var defaultInstance = new GlobalFollowMilitiaCalculator();
        ServerTickEvents.START_LEVEL_TICK.register(defaultInstance);
        ServerLifecycleEvents.SERVER_STOPPED.register(defaultInstance);
    }

    @Override
    public void onStartTick(ServerLevel level) {
        if (level.getGameTime() % 10 != 0) {
            return;
        }

        // Need to recalculate villager-players pair....

        // 1. Collect players & villagers

        players.clear();

        for (var player : level.players()) {
            if (CaveVillager.canBeLeader(player))
                players.add(player);
        }

        villagers.clear();

        for (var entity : level.getAllEntities()) {
            if (!(entity instanceof CaveVillager villager))
                continue;

            if (!villager.isCursed()) {
                continue;
            }

            villagers.add(new PathingInfo(villager));
        }

        // For each player, check
        for (var info : villagers) {
            if (info.villager.getTarget() != null)
                continue; // Track villager (to call eject), but not count paths.

            for (var player : players) {
                if (info.villager.distanceToSqr(player) > (MAX_MILITIA_SEARCH_DPETH * MAX_MILITIA_SEARCH_DPETH))
                    continue; // Keep tracking.

                var nav = info.villager.getNavigation();
                var path = nav.createPath(
                        player.blockPosition(),
                        1, MAX_MILITIA_SEARCH_DPETH);

                if (path == null || !path.canReach())
                    continue;

                if (info.path == null || info.path.getNodeCount() > path.getNodeCount()) {
                    info.updatePath(player, path);
                }
            }
        }

        // Now, we have pairs 'villager-player'.
        // need to tetcher villagers to make them follow each
        // other by a chain.

        // 1. Sort it.

        villagers.sort((p1, p2) -> {
            // 1. Обрабатываем null (отправляем в конец)
            boolean null1 = (p1.owner() == null || p1.path() == null);
            boolean null2 = (p2.owner() == null || p2.path() == null);

            if (null1 && null2)
                return 0; // Оба null — считаем равными
            if (null1)
                return 1; // p1 null -> ставим после p2
            if (null2)
                return -1; // p2 null -> ставим после p1

            // 2. Оба не null — сравниваем по возрастанию
            int idCompare = Integer.compare(p1.owner().getId(), p2.owner().getId());
            if (idCompare != 0) {
                return idCompare;
            }
            return Integer.compare(p1.path().getNodeCount(), p2.path().getNodeCount());
        });

        // Now we could easilly handle players and create chains

        ServerPlayer currentPlayer = null;
        MilitiaNode previousNode = null;

        for (var info : villagers) {
            boolean playerHaveBeenChanged = currentPlayer != info.owner;

            currentPlayer = info.owner;

            if (info.owner == null) {
                // It have no access to any player.
                MilitiaNodeUtils.eject((MilitiaNode) info.villager);
            } else if (playerHaveBeenChanged) {
                // We swpapped to new player. Start new chain.
                MilitiaNodeUtils.link((MilitiaNode) info.villager, (MilitiaNode) currentPlayer);
            } else {
                // We keep handling current chain.
                MilitiaNodeUtils.link((MilitiaNode) info.villager, previousNode);
            }

            previousNode = (MilitiaNode) info.villager;
        }
    }

    @Override
    public void onServerStopped(MinecraftServer server) {
        players.clear();
        villagers.clear();
    }
}
