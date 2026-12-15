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

public class CaveVillagerNavigation extends PathNavigation {
    public CaveVillagerNavigation(Mob mob, Level level) {
        super(mob, level);
        this.setCanOpenDoors(true);
        this.setCanFloat(true);
    }

    @Override
    public boolean canNavigateGround() {
        return true;
    }

    @Override
    protected PathFinder createPathFinder(int maxVisitedNodes) {
        this.nodeEvaluator = new ClimbableWalkNodeEvaluator();
        this.nodeEvaluator.setCanPassDoors(true);
        this.nodeEvaluator.setCanOpenDoors(true);
        this.nodeEvaluator.setCanFloat(true);
        return new PathFinder(this.nodeEvaluator, maxVisitedNodes);
    }

    @Override
    protected Vec3 getTempMobPos() {
        return new Vec3(this.mob.getX(), this.mob.getY(0.5), this.mob.getZ());
    }

    @Override
    protected boolean canUpdatePath() {
        return this.mob.onGround() || this.mob.onClimbable() || this.mob.isInWater() || this.mob.isInLava();
    }

    public boolean isRequiringClimbingUp() {
        if (this.path == null || this.path.isDone() || !this.mob.onClimbable()) {
            return false;
        }
        return (getClimbSegmentTargetY() + 0.35) > this.mob.getY();
    }

    public boolean isRequiringClimbingDown() {
        if (this.path == null || this.path.isDone() || !this.mob.onClimbable()) {
            return false;
        }
        return this.mob.getY() - 0.15 > getClimbSegmentTargetY();
    }

    @Override
    protected void followThePath() {
        if (this.path == null || this.path.isDone()) {
            return;
        }
        Vec3 mobCenter = this.getTempMobPos();
        BlockPos nextPos = this.path.getNextNodePos();
        double targetX = nextPos.getX() + 0.5;
        double targetZ = nextPos.getZ() + 0.5;
        
        // ИСПРАВЛЕНИЕ: Динамический расчёт правильной высоты (Y) для полублоков, заборов и стен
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
            
            // Пересчитываем Y для нового узла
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
        
        // Прыжок через яму в 1 блок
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
        
        // Центрирование на узких блоках (рельсы, заборы, стены, лестницы)
        BlockPos mobPos = this.mob.blockPosition();
        BlockState currentState = this.level.getBlockState(mobPos);
        BlockState belowState = this.level.getBlockState(mobPos.below());
        boolean onNarrowOrClimbable = currentState.is(BlockTags.CLIMBABLE)
                || belowState.is(BlockTags.CLIMBABLE)
                || currentState.getBlock() instanceof TrapDoorBlock
                || belowState.getBlock() instanceof TrapDoorBlock
                || currentState.is(BlockTags.RAILS)
                || currentState.is(BlockTags.FENCES)   // Добавлено
                || currentState.is(BlockTags.WALLS);   // Добавлено
                
        if (onNarrowOrClimbable) {
            Vec3 vel = this.mob.getDeltaMovement();
            this.mob.setDeltaMovement(
                    vel.x + (targetX - this.mob.getX()) * 0.20,
                    vel.y,
                    vel.z + (targetZ - this.mob.getZ()) * 0.20);
        }
    }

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

    private static class ClimbableWalkNodeEvaluator extends WalkNodeEvaluator {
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

        private boolean isJumpHeadroomClear(int x, int y, int z) {
            BlockPos base = new BlockPos(x, y, z);
            return isPassableBlock(base) && isPassableBlock(base.above()) && isPassableBlock(base.above(2));
        }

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
            // ИСПРАВЛЕНИЕ: Разрешаем навигатору строить путь поверх заборов и стен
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

        private boolean isHeadroomClear(int x, int y, int z) {
            BlockPos footPos = new BlockPos(x, y, z);
            BlockPos headPos = footPos.above();
            return isPassableBlock(footPos) && isPassableBlock(headPos);
        }

        private boolean isPassableBlock(BlockPos pos) {
            BlockState state = this.currentContext.getBlockState(pos);
            if (state.is(BlockTags.CLIMBABLE) || state.getBlock() instanceof TrapDoorBlock
                    || state.is(BlockTags.RAILS)) {
                return true;
            }
            return state.getCollisionShape(this.currentContext.level(), pos).isEmpty();
        }

        private boolean isFlatOrNoCollision(PathfindingContext context, BlockPos pos, BlockState state) {
            if (state.getBlock() instanceof TrapDoorBlock) {
                return false;
            }
            var shape = state.getCollisionShape(context.level(), pos);
            return shape.isEmpty() || 0.15 >= shape.max(Direction.Axis.Y);
        }
    }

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