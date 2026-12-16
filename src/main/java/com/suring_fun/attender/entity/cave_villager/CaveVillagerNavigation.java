package com.suring_fun.attender.entity.cave_villager;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Implements pathfinding navigation specifically tailored for mobs in cave environments,
 * allowing them to navigate complex terrain features like climbable surfaces and doors.
 */
public class CaveVillagerNavigation extends PathNavigation {
    /**
     * Constructs a new CaveVillagerNavigation instance.
     *
     * @param mob The mob this navigation is configured for.
     * @param level The level context for the navigation.
     */
    public CaveVillagerNavigation(Mob mob, Level level) {
        super(mob, level);
        this.setCanOpenDoors(true);
        this.setCanFloat(true);
    }

    /**
     * Determines if the mob can navigate on the ground.
     *
     * @return true if ground navigation is allowed, false otherwise.
     */
    @Override
    public boolean canNavigateGround() {
        return true;
    }

    /**
     * Creates the pathfinder used for pathfinding calculations.
     *
     * @param maxVisitedNodes The maximum number of nodes to visit during pathfinding.
     * @return A configured PathFinder instance.
     */
    @Override
    protected PathFinder createPathFinder(int maxVisitedNodes) {
        this.nodeEvaluator = new ClimbableWalkNodeEvaluator();
        this.nodeEvaluator.setCanPassDoors(true);
        this.nodeEvaluator.setCanOpenDoors(true);
        this.nodeEvaluator.setCanFloat(true);
        return new PathFinder(this.nodeEvaluator, maxVisitedNodes);
    }

    /**
     * Gets the temporary position of the mob, adjusting the Y coordinate to account for the mob's radius.
     *
     * @return A Vec3 representing the mob's position.
     */
    @Override
    protected Vec3 getTempMobPos() {
        return new Vec3(this.mob.getX(), this.mob.getY(0.5), this.mob.getZ());
    }

    /**
     * Checks if the current movement state allows for path updates (e.g., on ground, climbing, in water, or lava).
     *
     * @return true if the mob is in a state that requires path recalculation, false otherwise.
     */
    @Override
    protected boolean canUpdatePath() {
        return this.mob.onGround() || this.mob.onClimbable() || this.mob.isInWater() || this.mob.isInLava();
    }

    /**
     * Checks if the mob is currently requiring climbing upwards to proceed along the path.
     *
     * @return true if climbing up is required, false otherwise.
     */
    public boolean isRequiringClimbingUp() {
        if (this.path == null || this.path.isDone() || !this.mob.onClimbable()) {
            return false;
        }
        // Check if the target Y level is significantly higher than the current mob Y level.
        return (getClimbSegmentTargetY() + 0.35) > this.mob.getY();
    }

    /**
     * Checks if the mob is currently requiring climbing downwards to proceed along the path.
     *
     * @return true if climbing down is required, false otherwise.
     */
    public boolean isRequiringClimbingDown() {
        if (this.path == null || this.path.isDone() || !this.mob.onClimbable()) {
            return false;
        }
        // Check if the current Y level is significantly lower than the target Y level.
        return this.mob.getY() - 0.15 > getClimbSegmentTargetY();
    }

    /**
     * Follows the calculated path to guide the mob's movement.
     * This method handles path advancement, movement calculation, and special handling for climbing and jumping.
     */
    @Override
    protected void followThePath() {
        if (this.path == null || this.path.isDone()) {
            return;
        }
        Vec3 mobCenter = this.getTempMobPos();
        BlockPos nextPos = this.path.getNextNodePos();
        double targetX = nextPos.getX() + 0.5;
        double targetZ = nextPos.getZ() + 0.5;

        // Correction: Dynamic calculation of the correct height (Y) for half-blocks, fences, and walls.
        double targetY = nextPos.getY();
        BlockPos checkPos = nextPos;
        for (int i = 0; i < 3; i++) {
            BlockState state = this.level.getBlockState(checkPos);
            VoxelShape shape = state.getCollisionShape(this.level, checkPos);
            if (!shape.isEmpty()) {
                targetY = checkPos.getY() + shape.max(Direction.Axis.Y);
                break;
            }
            checkPos = checkPos.below();
        }

        double dx = Math.abs(this.mob.getX() - targetX);
        double dy = Math.abs(this.mob.getY() - targetY);
        double dz = Math.abs(this.mob.getZ() - targetZ);
        boolean reachedNode = 0.55 > dx && 0.55 > dz && 0.85 > dy;

        if (reachedNode
                || (this.canCutCorner(this.path.getNextNode().type) && shouldTargetNextNodeInDirection(mobCenter))) {
            this.path.advance();
            if (this.path.isDone()) {
                return;
            }
            nextPos = this.path.getNextNodePos();
            targetX = nextPos.getX() + 0.5;
            targetZ = nextPos.getZ() + 0.5;

            // Recalculate Y for the new node
            targetY = nextPos.getY();
            checkPos = nextPos;
            for (int i = 0; i < 3; i++) {
                BlockState state = this.level.getBlockState(checkPos);
                VoxelShape shape = state.getCollisionShape(this.level, checkPos);
                if (!shape.isEmpty()) {
                    targetY = checkPos.getY() + shape.max(Direction.Axis.Y);
                    break;
                }
                checkPos = checkPos.below();
            }
        }

        this.mob.getMoveControl().setWantedPosition(targetX, targetY, targetZ, this.speedModifier);

        // Jump over a pit by 1 block
        int currIdx = this.path.getNextNodeIndex();
        if (currIdx > 0 && this.mob.onGround()) {
            Node prevNode = this.path.getNode(currIdx - 1);
            Node currNode = this.path.getNode(currIdx);
            int spanX = Math.abs(currNode.x - prevNode.x);
            int spanZ = Math.abs(currNode.z - prevNode.z);
            if ((spanX == 2 && spanZ == 0) || (spanX == 0 && spanZ == 2)) {
                double distToEdge = Math.hypot(
                        (prevNode.x + 0.5) - this.mob.getX(),
                        (prevNode.z + 0.5) - this.mob.getZ());
                if (distToEdge >= 0.25 && 0.95 >= distToEdge) {
                    this.mob.getJumpControl().jump();
                    double dirX = targetX - this.mob.getX();
                    double dirZ = targetZ - this.mob.getZ();
                    double len = Math.hypot(dirX, dirZ);
                    if (len > 0.05) {
                        Vec3 vel = this.mob.getDeltaMovement();
                        this.mob.setDeltaMovement((dirX / len) * 0.26, vel.y, (dirZ / len) * 0.26);
                    }
                }
            }
        }

        // Centering on narrow blocks (rails, fences, walls, stairs)
        BlockPos mobPos = this.mob.blockPosition();
        BlockState currentState = this.level.getBlockState(mobPos);
        BlockState belowState = this.level.getBlockState(mobPos.below());
        boolean onNarrowOrClimbable = currentState.is(BlockTags.CLIMBABLE)
                || belowState.is(BlockTags.CLIMBABLE)
                || currentState.getBlock() instanceof TrapDoorBlock
                || belowState.getBlock() instanceof TrapDoorBlock
                || currentState.is(BlockTags.RAILS)
                || currentState.is(BlockTags.FENCES)   // Added
                || currentState.is(BlockTags.WALLS);   // Added

        if (onNarrowOrClimbable) {
            Vec3 vel = this.mob.getDeltaMovement();
            this.mob.setDeltaMovement(
                    vel.x + (targetX - this.mob.getX()) * 0.20,
                    vel.y,
                    vel.z + (targetZ - this.mob.getZ()) * 0.20);
        }
    }

    /**
     * Determines if the mob should target the next node in the direction of the path.
     *
     * @param mobCenter The current position of the mob.
     * @return true if the next node in the forward direction is a viable target.
     */
    private boolean shouldTargetNextNodeInDirection(Vec3 mobCenter) {
        if (this.path.getNextNodeIndex() + 1 >= this.path.getNodeCount()) {
            return false;
        }
        Vec3 currentTarget = Vec3.atBottomCenterOf(this.path.getNextNodePos());
        if (!mobCenter.closerThan(currentTarget, 1.5)) {
            return false;
        }
        Vec3 nextTarget = Vec3.atBottomCenterOf(this.path.getNode(this.path.getNextNodeIndex() + 1).asBlockPos());
        Vec3 toNext = nextTarget.subtract(currentTarget);
        Vec3 toMob = mobCenter.subtract(currentTarget);
        return toNext.dot(toMob) > 0.0;
    }

    /**
     * Calculates the target Y level for climbing segments along the path.
     *
     * @return The calculated target Y coordinate for the climb segment.
     */
    private double getClimbSegmentTargetY() {
        int index = this.path.getNextNodeIndex();
        int count = this.path.getNodeCount();
        Node first = this.path.getNode(index);
        int targetY = first.y;
        for (int i = index + 1; count > i; i++) {
            Node n = this.path.getNode(i);
            if (n.x == first.x && n.z == first.z) {
                targetY = n.y;
            } else {
                targetY = n.y;
                break;
            }
        }
        return targetY;
    }

    /**
     * Evaluator for walk nodes, specifically designed to handle climbing and block interactions.
     */
    private static class ClimbableWalkNodeEvaluator extends WalkNodeEvaluator {
        /**
         * Checks if a jump is possible across a gap between three points (start, middle, land).
         *
         * @param startX X coordinate of the starting position.
         * @param y Y coordinate of the jump level.
         * @param startZ Z coordinate of the starting position.
         * @param midX X coordinate of the middle position.
         * @param midZ Z coordinate of the middle position.
         * @param landX X coordinate of the landing position.
         * @param landZ Z coordinate of the landing position.
         * @return true if the jump head room is clear for all three points.
         */
        private boolean canJumpAcrossGap(int startX, int y, int startZ, int midX, int midZ, int landX, int landZ) {
            BlockPos startBelow = new BlockPos(startX, y - 1, startZ);
            if (this.currentContext.getBlockState(startBelow).getCollisionShape(this.currentContext.level(), startBelow)
                    .isEmpty()) {
                return false;
            }
            BlockPos midBelow = new BlockPos(midX, y - 1, midZ);
            if (!this.currentContext.getBlockState(midBelow).getCollisionShape(this.currentContext.level(), midBelow)
                    .isEmpty()) {
                return false;
            }
            if (!this.currentContext.getBlockState(midBelow).getFluidState().isEmpty()) {
                return false;
            }
            BlockPos landBelow = new BlockPos(landX, y - 1, landZ);
            if (this.currentContext.getBlockState(landBelow).getCollisionShape(this.currentContext.level(), landBelow)
                    .isEmpty()) {
                return false;
            }
            return isJumpHeadroomClear(startX, y, startZ)
                    && isJumpHeadroomClear(midX, y, midZ)
                    && isJumpHeadroomClear(landX, y, landZ);
        }

        /**
         * Checks if there is sufficient vertical space (headroom) above a block for movement.
         *
         * @param x X coordinate.
         * @param y Y coordinate.
         * @param z Z coordinate.
         * @return true if the space above the block is clear.
         */
        private boolean isJumpHeadroomClear(int x, int y, int z) {
            BlockPos base = new BlockPos(x, y, z);
            return isPassableBlock(base) && isPassableBlock(base.above()) && isPassableBlock(base.above(2));
        }

        /**
         * Determines the path type for a given coordinate based on block properties.
         *
         * @param context The pathfinding context.
         * @param x X coordinate.
         * @param y Y coordinate.
         * @param z Z coordinate.
         * @return The determined PathType.
         */
        @Override
        public PathType getPathType(PathfindingContext context, int x, int y, int z) {
            BlockPos pos = new BlockPos(x, y, z);
            BlockState state = context.getBlockState(pos);
            if (state.is(BlockTags.CLIMBABLE)) {
                return PathType.WALKABLE;
            }
            if (state.getBlock() instanceof TrapDoorBlock) {
                return state.getValue(TrapDoorBlock.OPEN)
                        ? PathType.DOOR_OPEN
                        : PathType.DOOR_WOOD_CLOSED;
            }
            // Allow navigator to build path over fences and walls
            if (state.is(BlockTags.FENCES) || state.is(BlockTags.WALLS)) {
                return PathType.WALKABLE;
            }

            boolean isPassableDecor = state.is(BlockTags.RAILS)
                    || (!state.isAir()
                            && state.getFluidState().isEmpty()
                            && isFlatOrNoCollision(context, pos, state));
            if (isPassableDecor) {
                BlockPos belowPos = pos.below();
                BlockState belowState = context.getBlockState(belowPos);
                if (!belowState.getCollisionShape(context.level(), belowPos).isEmpty()
                        || belowState.is(BlockTags.CLIMBABLE)) {
                    return PathType.WALKABLE;
                }
                return PathType.OPEN;
            }
            return super.getPathType(context, x, y, z);
        }

        /**
         * Determines the number of neighboring nodes reachable from the current node.
         *
         * @param outputArray Array to store reachable nodes.
         * @param node The current node being evaluated.
         * @return The number of reachable nodes found.
         */
        @Override
        public int getNeighbors(Node[] outputArray, Node node) {
            int count = super.getNeighbors(outputArray, node);
            BlockPos pos = new BlockPos(node.x, node.y, node.z);
            BlockState state = this.currentContext.getBlockState(pos);
            BlockState belowState = this.currentContext.getBlockState(pos.below());
            BlockState aboveState = this.currentContext.getBlockState(pos.above());
            boolean canClimbHere = state.is(BlockTags.CLIMBABLE)
                    || state.getBlock() instanceof TrapDoorBlock;

            if ((canClimbHere || aboveState.is(BlockTags.CLIMBABLE)) && outputArray.length > count) {
                if (isHeadroomClear(node.x, node.y + 1, node.z)) {
                    Node upNode = this.getNode(node.x, node.y + 1, node.z);
                    if (upNode != null && !upNode.closed) {
                        upNode.type = PathType.WALKABLE;
                        upNode.costMalus = 0.0F;
                        outputArray[count++] = upNode;
                    }
                }
            }
            if ((canClimbHere || belowState.is(BlockTags.CLIMBABLE) || belowState.getBlock() instanceof TrapDoorBlock)
                    && outputArray.length > count) {
                if (isHeadroomClear(node.x, node.y - 1, node.z)) {
                    Node downNode = this.getNode(node.x, node.y - 1, node.z);
                    if (downNode != null && !downNode.closed) {
                        downNode.type = PathType.WALKABLE;
                        downNode.costMalus = 0.0F;
                        outputArray[count++] = downNode;
                    }
                }
            }

            int[][] cardinals = { { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 } };
            for (int[] dir : cardinals) {
                if (count >= outputArray.length) {
                    break;
                }
                int midX = node.x + dir[0];
                int midZ = node.z + dir[1];
                int landX = node.x + dir[0] * 2;
                int landZ = node.z + dir[1] * 2;
                if (canJumpAcrossGap(node.x, node.y, node.z, midX, midZ, landX, landZ)) {
                    Node jumpNode = this.getNode(landX, node.y, landZ);
                    if (jumpNode != null && !jumpNode.closed) {
                        jumpNode.type = PathType.WALKABLE;
                        jumpNode.costMalus = 1.5F;
                        outputArray[count++] = jumpNode;
                    }
                }
            }
            return count;
        }

        /**
         * Checks if there is sufficient vertical space above a block for movement.
         *
         * @param x X coordinate.
         * @param y Y coordinate.
         * @param z Z coordinate.
         * @return true if the space above the block is clear.
         */
        private boolean isHeadroomClear(int x, int y, int z) {
            BlockPos footPos = new BlockPos(x, y, z);
            BlockPos headPos = footPos.above();
            return isPassableBlock(footPos) && isPassableBlock(headPos);
        }

        /**
         * Checks if a block is passable for movement, considering climbable surfaces and open spaces.
         *
         * @param pos The block position to check.
         * @return true if the block is passable.
         */
        private boolean isPassableBlock(BlockPos pos) {
            BlockState state = this.currentContext.getBlockState(pos);
            if (state.is(BlockTags.CLIMBABLE) || state.getBlock() instanceof TrapDoorBlock
                    || state.is(BlockTags.RAILS)) {
                return true;
            }
            return state.getCollisionShape(this.currentContext.level(), pos).isEmpty();
        }

        /**
         * Checks if a block is flat or has no collision, allowing movement on top of it.
         *
         * @param context The pathfinding context.
         * @param pos The block position.
         * @param state The block state.
         * @return true if the block is flat or has minimal vertical collision.
         */
        private boolean isFlatOrNoCollision(PathfindingContext context, BlockPos pos, BlockState state) {
            if (state.getBlock() instanceof TrapDoorBlock) {
                return false;
            }
            var shape = state.getCollisionShape(context.level(), pos);
            return shape.isEmpty() || 0.15 >= shape.max(Direction.Axis.Y);
        }
    }

    /**
     * Calculates the velocity vector for ladder climbing movement.
     *
     * @return A Vec3 representing the desired movement velocity.
     */
    public Vec3 getLadderClimbVelocity() {
        if (this.path == null || this.path.isDone() || !this.mob.onClimbable()) {
            return null;
        }
        double targetY = getClimbSegmentTargetY();
        double dy = (targetY + 0.35) - this.mob.getY();
        if (dy > 0.15) {
            BlockPos nextPos = this.path.getNextNodePos();
            double vx = (nextPos.getX() + 0.5 - this.mob.getX()) * 0.25;
            double vz = (nextPos.getZ() + 0.5 - this.mob.getZ()) * 0.25;
            return new Vec3(vx, 0.24, vz);
        } else if (-0.45 > dy) {
            BlockPos nextPos = this.path.getNextNodePos();
            double vx = (nextPos.getX() + 0.5 - this.mob.getX()) * 0.25;
            double vz = (nextPos.getZ() + 0.5 - this.mob.getZ()) * 0.25;
            return new Vec3(vx, -0.22, vz);
        } else {
            BlockPos exitPos = getClimbExitHorizontalPos();
            double exitDx = (exitPos.getX() + 0.5) - this.mob.getX();
            double exitDz = (exitPos.getZ() + 0.5) - this.mob.getZ();
            double horizDist = Math.sqrt(exitDx * exitDx + exitDz * exitDz);
            double vx = 0.0;
            double vz = 0.0;
            if (horizDist > 0.05) {
                vx = (exitDx / horizDist) * 0.22;
                vz = (exitDz / horizDist) * 0.22;
            }
            return new Vec3(vx, 0.14, vz);
        }
    }

    /**
     * Gets the horizontal position where the climb exits.
     *
     * @return The BlockPos where the climb exits.
     */
    private BlockPos getClimbExitHorizontalPos() {
        int index = this.path.getNextNodeIndex();
        int count = this.path.getNodeCount();
        Node first = this.path.getNode(index);
        for (int i = index + 1; count > i; i++) {
            Node n = this.path.getNode(i);
            if (n.x != first.x || n.z != first.z) {
                return n.asBlockPos();
            }
        }
        return first.asBlockPos();
    }
}
