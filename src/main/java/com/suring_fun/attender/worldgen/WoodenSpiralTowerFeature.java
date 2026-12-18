package com.suring_fun.attender.worldgen;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.storage.loot.LootTable;

/**
 * Implements a world generation feature for creating a Wooden Spiral Tower structure.
 * This feature defines the geometry, block types, and loot table for the tower,
 * incorporating both standard and fireproof variations based on height.
 */
public class WoodenSpiralTowerFeature implements Feature {

    // ==================== FIELDS ====================
    /** The singleton instance of the WoodenSpiralTowerFeature. */
    public static final WoodenSpiralTowerFeature INSTANCE = new WoodenSpiralTowerFeature();
    /** The MapCodec for serializing and deserializing this Feature. */
    public static final MapCodec<WoodenSpiralTowerFeature> CODEC = MapCodec.unit(INSTANCE);
    /** The ResourceKey for the loot table associated with the chest at the top of the tower. */
    public static final ResourceKey<LootTable> TOWER_CHEST_LOOT = ResourceKey.create(
            Registries.LOOT_TABLE,
            Identifier.fromNamespaceAndPath("sf_attender_mode", "chests/wooden_spiral_tower"));

    // ==================== METHODS ====================

    /**
     * Provides the MapCodec for this feature.
     *
     * @return The MapCodec for this feature.
     */
    @Override
    public MapCodec<? extends Feature> codec() {
        return CODEC;
    }

    /**
     * Determines if the tower feature can be placed at the given surface origin.
     * It checks for solid ground and excludes incompatible block types like Mangrove Planks or Crimson Planks.
     *
     * @param level The world generation level where the feature is being placed.
     * @param chunkGenerator The chunk generator responsible for generating the chunk.
     * @param random The random source used for generation.
     * @param surfaceOrigin The block position where the feature should start.
     * @return true if the feature can be successfully placed, false otherwise.
     */
    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator chunkGenerator, RandomSource random,
            BlockPos surfaceOrigin) {
        // Check if the surface below the origin is solid and not incompatible block types.
        BlockState ground = level.getBlockState(surfaceOrigin.below());
        if (!ground.isSolid() || ground.is(Blocks.MANGROVE_PLANKS) || ground.is(Blocks.CRIMSON_PLANKS)) {
            return false;
        }

        // Define vertical bounds for the tower structure.
        int minY = level.getMinY() + 1;
        int maxY = surfaceOrigin.getY() + 18;
        int fireproofY = -20;

        // Define block states for different parts of the tower.
        BlockState upperWall = Blocks.MANGROVE_PLANKS.defaultBlockState();
        BlockState upperPillar = Blocks.MANGROVE_LOG.defaultBlockState();
        BlockState upperStair = Blocks.MANGROVE_STAIRS.defaultBlockState();
        BlockState upperDoor = Blocks.MANGROVE_DOOR.defaultBlockState();

        BlockState lowerWall = Blocks.CRIMSON_PLANKS.defaultBlockState();
        BlockState lowerPillar = Blocks.CRIMSON_STEM.defaultBlockState();
        BlockState lowerStair = Blocks.CRIMSON_STAIRS.defaultBlockState();
        BlockState lowerDoor = Blocks.CRIMSON_DOOR.defaultBlockState();

        BlockState lightBlock = Blocks.SHROOMLIGHT.defaultBlockState();
        BlockState window = Blocks.GLASS.defaultBlockState();
        BlockState air = Blocks.AIR.defaultBlockState();

        // Defines the coordinates for corner placements relative to the origin.
        int[][] cornerLandings = {
                { -1, -1 }, // 0: SW
                { 1, -1 }, // 1: SE
                { 1, 1 }, // 2: NE
                { -1, 1 } // 3: NW
        };

        // Defines the directions for attached stairs relative to the origin.
        int[][] attachedStairs = {
                { -1, 0 }, // 0: West -> SW
                { 0, -1 }, // 1: North -> SE
                { 1, 0 }, // 2: East -> NE
                { 0, 1 } // 3: South -> NW
        };
        Direction[] stairFacings = {
                Direction.NORTH,
                Direction.EAST,
                Direction.SOUTH,
                Direction.WEST
        };

        // PASS 1: Walls, windows, central pillar, and spiral staircase.
        for (int y = minY; y <= maxY; y++) {
            
            // Determine the index for the spiral pattern based on the current Y level.
            int stepIndex = Math.floorMod(y, 4);
            
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    // Determine if the current level is fireproof based on a random check around a base level.
                    // Update fireproof to get dithering effect.
                    boolean isFireproof = y <= fireproofY + random.nextIntBetweenInclusive(-3, 3);
                    BlockState wall = isFireproof ? lowerWall : upperWall;
                    BlockState pillar = isFireproof ? lowerPillar : upperPillar;
                    BlockState stairBase = isFireproof ? lowerStair : upperStair;
                    
                    BlockPos pos = new BlockPos(surfaceOrigin.getX() + dx, y, surfaceOrigin.getZ() + dz);

                    // Skip if the position is occupied by bedrock.
                    if (level.getBlockState(pos).is(Blocks.BEDROCK)) {
                        continue;
                    }

                    boolean isCorner = Math.abs(dx) == 2 && Math.abs(dz) == 2;
                    boolean isWall = Math.abs(dx) == 2 || Math.abs(dz) == 2;

                    if (isCorner) {
                        if (y == maxY) {
                            // Place corner stairs at the top level.
                            level.setBlock(pos, getCornerStair(stairBase, dx, Half.BOTTOM), 2);
                        } else {
                            // Place pillars in intermediate corners.
                            level.setBlock(pos, pillar, 2);
                        }
                    } else if (isWall) {
                        // Check if the position is on the center line of a wall segment (for windows).
                        boolean isCenterOfWall = (dx == 0 && Math.abs(dz) == 2) || (dz == 0 && Math.abs(dx) == 2);
                        // Create windows in both the ground and upper sections.
                        if (isCenterOfWall) {
                            level.setBlock(pos, window, 2);
                        } else {
                            level.setBlock(pos, wall, 2);
                        }
                    } else if (dx == 0 && dz == 0) {
                        // Handle the center block.
                        if (Math.floorMod(y, 4) == 0) {
                            level.setBlock(pos, lightBlock, 2);
                        } else {
                            level.setBlock(pos, pillar, 2);
                        }
                    } else {
                        // Fill remaining space with air.
                        level.setBlock(pos, air, 2);
                    }
                }
            }

            // Recalc blocks second time.
            boolean isFireproof = y <= fireproofY + random.nextIntBetweenInclusive(-3, 3);
            BlockState wall = isFireproof ? lowerWall : upperWall;
            BlockState stairBase = isFireproof ? lowerStair : upperStair;
                    
            // Handle the base layer placement.
            if (y == minY) {
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx != 0 || dz != 0) {
                            level.setBlock(new BlockPos(surfaceOrigin.getX() + dx, y, surfaceOrigin.getZ() + dz), wall,
                                    2);
                        }
                    }
                }
                continue; // Move to the next Y level after handling the base.
            }

            // Place the spiral staircase elements.
            int lx = cornerLandings[stepIndex][0];
            int lz = cornerLandings[stepIndex][1];
            level.setBlock(new BlockPos(surfaceOrigin.getX() + lx, y, surfaceOrigin.getZ() + lz), wall, 2);

            int sx = attachedStairs[stepIndex][0];
            int sz = attachedStairs[stepIndex][1];
            BlockPos stairPos = new BlockPos(surfaceOrigin.getX() + sx, y, surfaceOrigin.getZ() + sz);
            // Set the facing direction for the stair based on the step index.
            level.setBlock(stairPos, stairBase.setValue(StairBlock.FACING, stairFacings[stepIndex]), 2);
        }

        // PASS 2: Doors every 10 blocks with random directions on the tower.
        Direction[] horizontalDirs = { Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST };
        for (int y = minY + 1; y <= maxY - 3; y++) {
            int relY = y - surfaceOrigin.getY();
            if (relY % 10 == 0) {
                boolean isFireproof = y <= fireproofY + random.nextIntBetweenInclusive(-3, 3);
                BlockState wall = isFireproof ? lowerWall : upperWall;
                BlockState doorBase = isFireproof ? lowerDoor : upperDoor;

                // Select a random direction for the door opening.
                Direction outDir = horizontalDirs[random.nextInt(horizontalDirs.length)];

                // Calculate positions for the door and the outside area.
                BlockPos doorBottom = surfaceOrigin.atY(y).relative(outDir, 2);
                BlockPos doorTop = doorBottom.above();
                BlockPos outsideBottom = surfaceOrigin.atY(y).relative(outDir, 3);
                BlockPos outsideTop = outsideBottom.above();

                // Check if the outside area contains liquid.
                boolean isLiquidOutside = !level.getFluidState(outsideBottom).isEmpty()
                        || !level.getFluidState(outsideTop).isEmpty();

                if (!isLiquidOutside) {
                    // Create an internal threshold block to prevent falling into a shaft.
                    BlockPos insideFloor = surfaceOrigin.atY(y - 1).relative(outDir, 1);
                    if (level.getBlockState(insideFloor).isAir()) {
                        level.setBlock(insideFloor, wall, 2);
                    }

                    // Place walls for the threshold under the door and outside.
                    level.setBlock(doorBottom.below(), wall, 2);
                    level.setBlock(outsideBottom.below(), wall, 2);

                    // Set the door block state to face inwards (opposite of the opening direction).
                    BlockState doorState = doorBase.setValue(DoorBlock.FACING, outDir.getOpposite());
                    level.setBlock(doorBottom, doorState.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER), 2);
                    level.setBlock(doorTop, doorState.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), 2);
                }
            }
        }

        // PASS 3: Viewing platform and Loot Chest on the top of the central pillar.
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx != 0 || dz != 0) {
                    level.setBlock(new BlockPos(surfaceOrigin.getX() + dx, maxY, surfaceOrigin.getZ() + dz), upperWall,
                            2);
                }
            }
        }

        BlockPos chestPos = new BlockPos(surfaceOrigin.getX(), maxY + 1, surfaceOrigin.getZ());
        // Randomly determine the facing direction for the chest.
        Direction chestFacing = horizontalDirs[random.nextInt(horizontalDirs.length)];
        level.setBlock(chestPos, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, chestFacing), 2);

        // Link the loot table and pass the seed from random for loot generation.
        RandomizableContainer.setBlockEntityLootTable(level, random, chestPos, TOWER_CHEST_LOOT);

        // PASS 4: Rounding of the base and the roof cornice.
        addRoundedTrim(level, surfaceOrigin, surfaceOrigin.getY(), upperStair, Half.BOTTOM);
        addRoundedTrim(level, surfaceOrigin, maxY, upperStair, Half.TOP);

        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (Math.abs(dx) == 2 || Math.abs(dz) == 2) {
                    BlockPos topPos = new BlockPos(surfaceOrigin.getX() + dx, maxY + 1, surfaceOrigin.getZ() + dz);
                    if (Math.abs(dx) == 2 && Math.abs(dz) == 2) {
                        level.setBlock(topPos, getCornerStair(upperStair, dx, Half.BOTTOM), 2);
                    } else if ((dx + dz) % 2 == 0) {
                        level.setBlock(topPos, upperWall, 2);
                    }
                }
            }
        }
        return true;
    }

    /**
     * Adds rounded trim elements to the specified level by placing stairs around the origin.
     *
     * @param level The world generation level to modify.
     * @param origin The base position for the trim.
     * @param y The vertical level at which to place the trim.
     * @param stairBase The block state configuration for the stairs.
     * @param half The half block state to apply.
     */
    private void addRoundedTrim(WorldGenLevel level, BlockPos origin, int y, BlockState stairBase, Half half) {
        for (int i = -1; i <= 1; i++) {
            // Check and place trim in the North direction.
            BlockPos northPos = new BlockPos(origin.getX() + i, y, origin.getZ() - 3);
            if (level.getBlockState(northPos).isAir()) {
                level.setBlock(northPos,
                        stairBase.setValue(StairBlock.FACING, Direction.SOUTH).setValue(StairBlock.HALF, half), 2);
            }
            // Check and place trim in the South direction.
            BlockPos southPos = new BlockPos(origin.getX() + i, y, origin.getZ() + 3);
            if (level.getBlockState(southPos).isAir()) {
                level.setBlock(southPos,
                        stairBase.setValue(StairBlock.FACING, Direction.NORTH).setValue(StairBlock.HALF, half), 2);
            }
            // Check and place trim in the West direction.
            BlockPos westPos = new BlockPos(origin.getX() - 3, y, origin.getZ() + i);
            if (level.getBlockState(westPos).isAir()) {
                level.setBlock(westPos,
                        stairBase.setValue(StairBlock.FACING, Direction.EAST).setValue(StairBlock.HALF, half), 2);
            }
            // Check and place trim in the East direction.
            BlockPos eastPos = new BlockPos(origin.getX() + 3, y, origin.getZ() + i);
            if (level.getBlockState(eastPos).isAir()) {
                level.setBlock(eastPos,
                        stairBase.setValue(StairBlock.FACING, Direction.WEST).setValue(StairBlock.HALF, half), 2);
            }
        }
    }

    /**
     * Calculates and returns the BlockState for a corner stair based on the direction.
     *
     * @param stairBase The base block state for the stair.
     * @param dx The delta X component of the corner.
     * @param half The half block state to apply.
     * @return The configured BlockState for the corner stair.
     */
    private BlockState getCornerStair(BlockState stairBase, int dx, Half half) {
        // Determine the facing direction based on the sign of dx.
        Direction facing = (dx < 0) ? Direction.EAST : Direction.WEST;
        return stairBase.setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, half);
    }
}
