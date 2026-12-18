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
 * Manages the logic for cursed CaveVillagers to follow a player, forming a militia chain.
 * This class implements tick events to recalculate paths and link villagers to their target player.
 *
 * @see MilitiaNodeUtils
 */
public class GlobalFollowMilitiaCalculator implements StartLevelTick, ServerStopped {

    /**
     * Internal helper class to hold pathing and ownership information for a single CaveVillager.
     */
    private static class PathingInfo {
        private final CaveVillager villager;
        private ServerPlayer owner;
        private Path path;

        /**
         * Constructs a PathingInfo instance for a given villager.
         *
         * @param villager The CaveVillager entity being tracked.
         */
        public PathingInfo(CaveVillager villager) {
            this.villager = villager;
            // owner and path are initialized to null by default
        }

        /**
         * Updates the owner and path for this villager.
         *
         * @param owner The player who is the target owner.
         * @param path The calculated path from the villager to the owner.
         */
        public void updatePath(ServerPlayer owner, Path path) {
            this.owner = owner;
            this.path = path;
        }

        /**
         * Clears the current pathing state for this villager.
         * This is useful for resetting AI behavior.
         */
        public void clearPath() {
            this.owner = null;
            this.path = null;
        }

        /**
         * @return The associated CaveVillager entity.
         */
        public CaveVillager villager() {
            return villager;
        }

        /**
         * @return The current target player owner, or null if none is set.
         */
        public ServerPlayer owner() {
            return owner;
        }

        /**
         * @return The current calculated path to the owner, or null.
         */
        public Path path() {
            return path;
        }
    }

    /**
     * Maximum squared distance used to search for a player to follow.
     * This limits the search radius to 32 blocks in any direction.
     */
    public static int MAX_MILITIA_SEARCH_DPETH = 32;

    /**
     * Constructs a new GlobalFollowMilitiaCalculator instance.
     */
    public GlobalFollowMilitiaCalculator() {

    }

    private List<ServerPlayer> players = new ArrayList<>();
    private List<PathingInfo> villagers = new ArrayList<>();

    /**
     * Registers the default instance of the calculator with the server lifecycle events.
     */
    public static void registerDefault() {
        var defaultInstance = new GlobalFollowMilitiaCalculator();
        ServerTickEvents.START_LEVEL_TICK.register(defaultInstance);
        ServerLifecycleEvents.SERVER_STOPPED.register(defaultInstance);
    }

    /**
     * Executed at the start of every level tick. This method recalculates paths for all
     * cursed villagers and establishes the militia following chain.
     *
     * @param level The server level on which the tick is occurring.
     */
    @Override
    public void onStartTick(ServerLevel level) {
        // Optimization: Only run the complex logic every 10 ticks (half a second)
        if (level.getGameTime() % 10 != 0) {
            return;
        }

        // 1. Collect players and villagers
        players.clear();

        for (var player : level.players()) {
            // Only consider players who can act as a militia leader
            if (CaveVillager.canBeLeader(player))
                players.add(player);
        }

        villagers.clear();

        for (var entity : level.getAllEntities()) {
            if (!(entity instanceof CaveVillager villager))
                continue;

            // Only process villagers that are cursed (i.e., part of the militia system)
            if (!villager.isCursed()) {
                continue;
            }

            villagers.add(new PathingInfo(villager));
        }

        // 2. Calculate paths for each villager to the nearest valid player
        for (var info : villagers) {
            // If the villager already has a target, we track it but don't recalculate paths for it here
            if (info.villager.getTarget() != null)
                continue;

            for (var player : players) {
                // Check if the player is within the maximum search distance squared
                if (info.villager.distanceToSqr(player) > (MAX_MILITIA_SEARCH_DPETH * MAX_MILITIA_SEARCH_DPETH))
                    continue; // Keep tracking, but don't attempt pathfinding

                // Generate a path from the villager to the player's block position
                var nav = info.villager.getNavigation();
                var path = nav.createPath(
                        player.blockPosition(),
                        1, MAX_MILITIA_SEARCH_DPETH);

                // If pathfinding failed or the path is unreachable, skip this player
                if (path == null || !path.canReach())
                    continue;

                // Update the path only if it's new or shorter than the existing one
                if (info.path == null || info.path.getNodeCount() > path.getNodeCount()) {
                    info.updatePath(player, path);
                }
            }
        }

        // 3. Sort villagers to establish a logical following chain
        // Sorting ensures that villagers are processed in order of their target player ID,
        // allowing us to link them sequentially.
        villagers.sort((p1, p2) -> {
            // Handle cases where one or both villagers have no valid path/owner
            boolean null1 = (p1.owner() == null || p1.path() == null);
            boolean null2 = (p2.owner() == null || p2.path() == null);

            if (null1 && null2)
                return 0; // Both are null, treat as equal
            if (null1)
                return 1; // p1 is null, push it to the end
            if (null2)
                return -1; // p2 is null, pull it to the front

            // Both have valid paths: sort primarily by player ID, then by path length
            int idCompare = Integer.compare(p1.owner().getId(), p2.owner().getId());
            if (idCompare != 0) {
                return idCompare;
            }
            return Integer.compare(p1.path().getNodeCount(), p2.path().getNodeCount());
        });

        // 4. Link villagers into a chain based on the sorted order
        ServerPlayer currentPlayer = null;
        MilitiaNode previousNode = null;

        for (var info : villagers) {
            boolean playerHaveBeenChanged = currentPlayer != info.owner;

            currentPlayer = info.owner;

            if (info.owner == null) {
                // If the villager has no target player, eject them from the militia system
                MilitiaNodeUtils.eject((MilitiaNode) info.villager);
            } else if (playerHaveBeenChanged) {
                // If we switched to a new target player, start a new chain link
                MilitiaNodeUtils.link((MilitiaNode) info.villager, (MilitiaNode) currentPlayer);
            } else {
                // If we are continuing the same chain, link to the previous villager in the chain
                MilitiaNodeUtils.link((MilitiaNode) info.villager, previousNode);
            }

            // Update the previous node for the next iteration
            previousNode = (MilitiaNode) info.villager;
        }
    }

    /**
     * Cleans up internal lists when the Minecraft server stops to prevent memory leaks.
     *
     * @param server The Minecraft server instance being stopped.
     */
    @Override
    public void onServerStopped(MinecraftServer server) {
        players.clear();
        villagers.clear();
    }
}
