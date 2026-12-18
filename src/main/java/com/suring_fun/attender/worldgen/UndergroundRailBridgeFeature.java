package com.suring_fun.attender.worldgen;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.entity.vehicle.minecart.MinecartChest;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;

import java.util.ArrayList;
import java.util.List;

/**
 * Implements a world generation feature responsible for creating underground rail bridge structures.
 * This feature generates tracks, shell blocks, and associated entities like minecarts based on predefined geometric patterns.
 */
public class UndergroundRailBridgeFeature implements Feature {

    public static final UndergroundRailBridgeFeature INSTANCE = new UndergroundRailBridgeFeature();
    public static final MapCodec<UndergroundRailBridgeFeature> CODEC = MapCodec.unit(INSTANCE);

    private static final int TIER_COUNT = 6;
    private static final int GRID_STEP = 18;
    private static final float LINE_CHANCE = 0.85f;
    private static final int MIN_Y = -58;
    private static final int MAX_Y = 14;
    private static final int TORCH_INTERVAL = 4;
    private static final float MINECART_CHANCE = 0.20f;
    private static final int ROOF_TRACE_HEIGHT = 100;
    private static final int ARCH_EXTEND_RADIUS = 12;

    // Precalculated offsets for tunnel cross-section (instead of nested loops and distSq)
    private static final int[][] INNER_OFFSETS;
    private static final int[][] SHELL_OFFSETS;
    // Maximum dy for the upper shell for each dSide from [-4..4] (index dSide + 4)
    private static final int[] TOP_SHELL_DY_BY_SIDE = new int[9];

    static {
        List<int[]> inner = new ArrayList<>();
        List<int[]> shell = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            TOP_SHELL_DY_BY_SIDE[i] = -999;
        }
        for (int dSide = -4; dSide <= 4; dSide++) {
            for (int dy = -2; dy <= 5; dy++) {
                int distSq = dSide * dSide + (dy - 1) * (dy - 1);
                if (distSq <= 9) {
                    inner.add(new int[] { dSide, dy });
                } else if (distSq <= 16) {
                    shell.add(new int[] { dSide, dy });
                    if (dy >= 1 && dy > TOP_SHELL_DY_BY_SIDE[dSide + 4]) {
                        TOP_SHELL_DY_BY_SIDE[dSide + 4] = dy;
                    }
                }
            }
        }
        INNER_OFFSETS = inner.toArray(new int[0][]);
        SHELL_OFFSETS = shell.toArray(new int[0][]);
    }

    /**
     * Represents the specification for a generated segment of the rail bridge, including its position, orientation, power status, and if it marks the end of a track.
     */
    private record SegmentSpec(int x, int y, int z, boolean alongX, boolean isPowered, boolean isEndCap) {
    }

    /**
     * Provides the map codec for this feature, allowing it to be serialized and deserialized in world data.
     *
     * @return The MapCodec for this feature.
     */
    @Override
    public MapCodec<? extends Feature> codec() {
        return CODEC;
    }

    /**
     * Attempts to place the rail bridge feature in the given world generation level.
     * It iterates through defined tiers and attempts to place line segments along the X and Z axes based on probability checks.
     *
     * @param level The world generation level where the feature should be placed.
     * @param chunkGenerator The chunk generator used for the level.
     * @param random The random source to use for generation.
     * @param origin The starting block position for generation.
     * @return true if the feature successfully generated and placed at least one segment, false otherwise.
     */
    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator chunkGenerator, RandomSource random, BlockPos origin) {
        int chunkStartX = (origin.getX() >> 4) << 4;
        int chunkStartZ = (origin.getZ() >> 4) << 4;
        long worldSeed = level.getSeed();

        int totalHeightSpan = MAX_Y - MIN_Y;
        int tierHeight = Math.max(4, totalHeightSpan / TIER_COUNT);

        List<SegmentSpec> segments = new ArrayList<>(TIER_COUNT * 2);

        for (int tier = 0; tier < TIER_COUNT; tier++) {
            int tierMinY = MIN_Y + tier * tierHeight;
            int tierMaxY = (tier == TIER_COUNT - 1) ? MAX_Y : (tierMinY + tierHeight - 2);
            long tierSalt = tier * 0x9E3779B97F4A7C15L;

            // 1. Line along X
            int gridZ = Math.floorDiv(chunkStartZ, GRID_STEP);
            RandomSource lineRandX = RandomSource.create(worldSeed ^ (gridZ * 341873128712L) ^ tierSalt ^ 0x1A2B3C4DL);
            if (lineRandX.nextFloat() < LINE_CHANCE) {
                int trackZ = gridZ * GRID_STEP + lineRandX.nextInt(GRID_STEP);
                int trackY = lineRandX.nextIntBetweenInclusive(tierMinY, tierMaxY);
                boolean isPowered = lineRandX.nextBoolean();
                int startChunkX = lineRandX.nextIntBetweenInclusive(-200, 200);
                int lengthChunks = lineRandX.nextIntBetweenInclusive(15, 40);
                int modX = Math.floorMod((chunkStartX >> 4) - startChunkX, 45);

                if (trackZ >= chunkStartZ && trackZ < chunkStartZ + 16 && modX < lengthChunks) {
                    segments.add(
                            new SegmentSpec(chunkStartX, trackY, trackZ, true, isPowered, modX == lengthChunks - 1));
                }
            }

            // 2. Line along Z
            int gridX = Math.floorDiv(chunkStartX, GRID_STEP);
            RandomSource lineRandZ = RandomSource.create(worldSeed ^ (gridX * 132897987541L) ^ tierSalt ^ 0x5E6F7A8BL);
            if (lineRandZ.nextFloat() < LINE_CHANCE) {
                int trackX = gridX * GRID_STEP + lineRandZ.nextInt(GRID_STEP);
                int trackY = lineRandZ.nextIntBetweenInclusive(tierMinY, tierMaxY);
                boolean isPowered = lineRandZ.nextBoolean();
                int startChunkZ = lineRandZ.nextIntBetweenInclusive(-200, 200);
                int lengthChunks = lineRandZ.nextIntBetweenInclusive(15, 40);
                int modZ = Math.floorMod((chunkStartZ >> 4) - startChunkZ, 45);

                if (trackX >= chunkStartX && trackX < chunkStartX + 16 && modZ < lengthChunks) {
                    segments.add(
                            new SegmentSpec(trackX, trackY, chunkStartZ, false, isPowered, modZ == lengthChunks - 1));
                }
            }
        }

        if (segments.isEmpty()) {
            return false;
        }

        for (SegmentSpec seg : segments) {
            buildChunkSegment(level, random, seg, segments);
        }
        return true;
    }

    /**
     * Builds a single segment of the rail bridge within the specified chunk by placing shell blocks, base blocks, rails, and optional torches/minecarts.
     *
     * @param level The world generation level.
     * @param random The random source.
     * @param seg The segment specification to build.
     * @param allSegments The list of all generated segments, used for collision detection.
     */
    private void buildChunkSegment(WorldGenLevel level, RandomSource random, SegmentSpec seg,
            List<SegmentSpec> allSegments) {
        int startX = seg.x;
        int y = seg.y;
        int startZ = seg.z;
        boolean alongX = seg.alongX;
        boolean isPoweredVariant = seg.isPowered;

        int stepX = alongX ? 1 : 0;
        int stepZ = alongX ? 0 : 1;
        int sideX = alongX ? 0 : 1;
        int sideZ = alongX ? 1 : 0;

        RailShape railShape = alongX ? RailShape.EAST_WEST : RailShape.NORTH_SOUTH;
        BlockState baseBlock = isPoweredVariant
                ? Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState()
                : Blocks.GLOWSTONE.defaultBlockState();
        BlockState railState = isPoweredVariant
                ? Blocks.POWERED_RAIL.defaultBlockState()
                        .setValue(PoweredRailBlock.SHAPE, railShape)
                        .setValue(PoweredRailBlock.POWERED, true)
                : Blocks.RAIL.defaultBlockState()
                        .setValue(RailBlock.SHAPE, railShape);
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockState shellBlock = Blocks.POLISHED_BLACKSTONE.defaultBlockState();

        int totalScanLen = 16 + ARCH_EXTEND_RADIUS * 2;
        boolean[] rawUpperArch = new boolean[totalScanLen];
        boolean[] lowerOreHit = new boolean[16];

        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

        // PASS 1: Scanning with reuse of MutableBlockPos and 1 ray per column to detect hazards and ore presence
        for (int i = -ARCH_EXTEND_RADIUS; i < 16 + ARCH_EXTEND_RADIUS; i++) {
            int bx = startX + stepX * i;
            int bz = startZ + stepZ * i;
            boolean insideCurrentChunk = (i >= 0 && i < 16);

            if (!insideCurrentChunk && !level.hasChunk(bx >> 4, bz >> 4)) {
                continue;
            }

            int scanIdx = i + ARCH_EXTEND_RADIUS;

            // Inner void (29 points) check for ore or existing structures
            for (int[] off : INNER_OFFSETS) {
                int dSide = off[0];
                int dy = off[1];
                cursor.set(bx + sideX * dSide, y + dy, bz + sideZ * dSide);
                BlockState existing = level.getBlockState(cursor);

                if (isProtectedRailBlock(existing)) {
                    continue;
                }

                if (isOreBlock(existing)) {
                    if (dy >= 1) {
                        // Mark upper arch if ore is found at a positive height offset
                        rawUpperArch[scanIdx] = true;
                    } else if (insideCurrentChunk) {
                        // Mark lower ore hit if found within the current chunk bounds
                        lowerOreHit[i] = true;
                    }
                }

                // Clear existing non-air blocks within the current chunk area
                if (insideCurrentChunk && !existing.isAir()) {
                    level.setBlock(cursor, air, 2);
                }
            }

            // Outer arch: check exactly 1 vertical column for each dSide [-4..4] for hazards
            if (!rawUpperArch[scanIdx]) {
                for (int dSide = -4; dSide <= 4; dSide++) {
                    int topDy = TOP_SHELL_DY_BY_SIDE[dSide + 4];
                    if (topDy < 1) {
                        continue;
                    }
                    cursor.set(bx + sideX * dSide, y + topDy, bz + sideZ * dSide);
                    // Check if there is any hazard (fluid or falling block) above this point
                    if (hasHazardAbove(level, cursor, ROOF_TRACE_HEIGHT)) {
                        rawUpperArch[scanIdx] = true;
                        break;
                    }
                }
            }
        }

        // 1D-curving (sliding window algorithm O(N) instead of O(N * R)) to smooth the arch
        boolean[] finalUpperArch = new boolean[16];
        int lastHazardIdx = -999;
        // Scan forward
        for (int s = 0; s < totalScanLen; s++) {
            if (rawUpperArch[s]) {
                lastHazardIdx = s;
            }
            int i = s - ARCH_EXTEND_RADIUS;
            if (i >= 0 && i < 16 && (s - lastHazardIdx) <= ARCH_EXTEND_RADIUS) {
                finalUpperArch[i] = true;
            }
        }
        lastHazardIdx = 999;
        // Scan backward
        for (int s = totalScanLen - 1; s >= 0; s--) {
            if (rawUpperArch[s]) {
                lastHazardIdx = s;
            }
            int i = s - ARCH_EXTEND_RADIUS;
            if (i >= 0 && i < 16 && (lastHazardIdx - s) <= ARCH_EXTEND_RADIUS) {
                finalUpperArch[i] = true;
            }
        }
        
        // PASS 2: Building shell, base, rails, and end cap in the end of the line
        for (int i = 0; i < 16; i++) {
            int bx = startX + stepX * i;
            int bz = startZ + stepZ * i;
            for (int[] off : SHELL_OFFSETS) {
                int dSide = off[0];
                int dy = off[1];
                int tx = bx + sideX * dSide;
                int ty = y + dy;
                int tz = bz + sideZ * dSide;
                if (dy >= 1) {
                    // Place shell block if it's not in the upper arch area or if it's inside another tunnel
                    if (!finalUpperArch[i] || isInsideOtherTunnelFast(tx, ty, tz, alongX, allSegments)) {
                        continue;
                    }
                    cursor.set(tx, ty, tz);
                    if (!isProtectedRailBlock(level.getBlockState(cursor))) {
                        level.setBlock(cursor, shellBlock, 2);
                    }
                } else {
                    // Place shell block on the lower level if it's not protected and either has fluid or was hit by ore
                    cursor.set(tx, ty, tz);
                    BlockState existing = level.getBlockState(cursor);
                    if (!isProtectedRailBlock(existing) && (!existing.getFluidState().isEmpty() || lowerOreHit[i])) {
                        level.setBlock(cursor, shellBlock, 2);
                    }
                }
            }
            
            // Place base block
            cursor.set(bx, y, bz);
            if (level.getBlockState(cursor).is(Blocks.BEDROCK)) {
                continue;
            }
            cursor.set(bx, y + 1, bz);
            if (level.getBlockState(cursor).is(Blocks.BEDROCK)) {
                continue;
            }
            cursor.set(bx, y, bz);
            level.setBlock(cursor, baseBlock, 2);
            
            cursor.set(bx, y + 1, bz);
            // End cap at the very end of the track to prevent minecarts from falling into lava
            if (seg.isEndCap && i == 15) {
                level.setBlock(cursor, shellBlock, 2);
                continue;
            }
            
            // Place rail block
            cursor.set(bx, y + 1, bz);
            level.setBlock(cursor, railState, 2);
            
            // Place redstone torch if powered and interval met
            if (isPoweredVariant && (i % TORCH_INTERVAL == 0)) {
                int sx = bx + sideX;
                int sz = bz + sideZ;
                cursor.set(sx, y, sz);
                if (!level.getBlockState(cursor).is(Blocks.BEDROCK)) {
                    level.setBlock(cursor, baseBlock, 2);
                    cursor.set(sx, y + 1, sz);
                    if (!level.getBlockState(cursor).is(Blocks.BEDROCK)) {
                        level.setBlock(cursor, Blocks.REDSTONE_TORCH.defaultBlockState(), 2);
                    }
                }
            }
            
            // Spawn minecart randomly
            if (i == 6 && random.nextFloat() < MINECART_CHANCE) {
                spawnRandomMinecart(level, random, bx, y + 1, bz, alongX);
            }
        }
    }

    /**
     * Instantaneous mathematical check for intersection with perpendicular tunnels in a chunk
     * without calling getBlockState, used to prevent overlapping tunnel structures.
     *
     * @param x The x-coordinate of the potential intersection point.
     * @param y The y-coordinate of the potential intersection point.
     * @param z The z-coordinate of the potential intersection point.
     * @param currentAlongX Indicates if the current segment is aligned along the X-axis.
     * @param allSegments The list of all generated segments.
     * @return true if an intersection with another tunnel is detected.
     */
    private boolean isInsideOtherTunnelFast(int x, int y, int z, boolean currentAlongX, List<SegmentSpec> allSegments) {
        for (SegmentSpec other : allSegments) {
            if (other.alongX == currentAlongX) {
                continue;
            }
            // Calculate distance components relative to the perpendicular tunnel's center line
            int dSide = other.alongX ? (z - other.z) : (x - other.x);
            int dy = y - other.y;
            // Check if the point is within the vertical and lateral bounds of the other tunnel's cross-section
            if (dy >= -1 && dy <= 5 && Math.abs(dSide) <= 4) {
                // Check if the point falls within the inner 3x3 area of the other tunnel's cross-section
                if (dSide * dSide + (dy - 1) * (dy - 1) <= 9) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Checks if a given BlockState represents an ore block that can be found in the Blasted Wastes.
     *
     * @param state The block state to check.
     * @return true if the block is any of the defined ore types.
     */
    private boolean isOreBlock(BlockState state) {
        return state.is(Blocks.COAL_ORE)
                || state.is(Blocks.IRON_ORE)
                || state.is(Blocks.COPPER_ORE)
                || state.is(Blocks.GOLD_ORE)
                || state.is(Blocks.REDSTONE_ORE)
                || state.is(Blocks.EMERALD_ORE)
                || state.is(Blocks.LAPIS_ORE)
                || state.is(Blocks.DIAMOND_ORE)
                || state.is(Blocks.ANCIENT_DEBRIS);
    }

    /**
     * Checks if a block above the cursor position contains a hazard (like falling blocks or fluids) within a specified trace height.
     *
     * @param level The world generation level.
     * @param cursor The mutable block position to check.
     * @param traceHeight The maximum height to scan for hazards.
     * @return true if a hazard is found above the cursor.
     */
    private boolean hasHazardAbove(WorldGenLevel level, BlockPos.MutableBlockPos cursor, int traceHeight) {
        int maxY = level.getMaxY();
        // Scan upwards in steps of 3 to check for hazards
        for (int step = 0; step <= traceHeight && cursor.getY() <= maxY; step += 3) {
            BlockState state = level.getBlockState(cursor);
            // Check for fluid presence or if the block is a falling block
            if (!state.getFluidState().isEmpty() || state.getBlock() instanceof FallingBlock) {
                return true;
            }
            // If the block is solid and not a hazard, we can stop tracing upwards
            if (state.isSolidRender()) {
                return false;
            }
            cursor.move(Direction.UP, 3);
        }
        return false;
    }

    /**
     * Checks if a block state represents a block that is part of the rail structure or related components, which should not be replaced.
     *
     * @param state The block state to check.
     * @return true if the block is a rail, powered rail, torch, or polished Blackstone brick.
     */
    private boolean isProtectedRailBlock(BlockState state) {
        return state.is(Blocks.BEDROCK)
                || state.is(Blocks.RAIL)
                || state.is(Blocks.POWERED_RAIL)
                || state.is(Blocks.REDSTONE_TORCH)
                || state.is(Blocks.POLISHED_BLACKSTONE_BRICKS)
                || state.is(Blocks.GLOWSTONE);
    }

    /**
     * Spawns a random minecart (standard, TNT, or chest) at the specified location to populate the rail bridge.
     *
     * @param level The world generation level.
     * @param random The random source.
     * @param x The x-coordinate for spawning.
     * @param y The y-coordinate for spawning.
     * @param z The z-coordinate for spawning.
     * @param alongX Indicates the direction of the minecart movement.
     */
    private void spawnRandomMinecart(WorldGenLevel level, RandomSource random, int x, int y, int z, boolean alongX) {
        AbstractMinecart cart;
        float roll = random.nextFloat();
        if (roll < 0.45f) {
            // 45% chance for standard minecart
            cart = EntityTypes.MINECART.create(level.getLevel(), EntitySpawnReason.CHUNK_GENERATION);
        } else if (roll < 0.75f) {
            // 30% chance for TNT minecart
            cart = EntityTypes.TNT_MINECART.create(level.getLevel(), EntitySpawnReason.CHUNK_GENERATION);
        } else {
            // 25% chance for chest minecart
            MinecartChest chestCart = EntityTypes.CHEST_MINECART.create(
                    level.getLevel(), EntitySpawnReason.CHUNK_GENERATION);
            if (chestCart != null) {
                // Assign loot table specific to the WoodenSpiralTowerFeature context
                chestCart.setLootTable(WoodenSpiralTowerFeature.TOWER_CHEST_LOOT, random.nextLong());
            }
            cart = chestCart;
        }
        if (cart != null) {
            // Snap the entity to the correct position and rotation based on direction
            cart.snapTo(x + 0.5, y + 0.1, z + 0.5, alongX ? 90.0F : 0.0F, 0.0F);
            level.addFreshEntity(cart);
        }
    }
}
