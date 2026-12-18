package com.suring_fun.attender.worldgen;

import com.mojang.serialization.MapCodec;
import com.suring_fun.attender.entity.ModEntities;
import com.suring_fun.attender.entity.cave_villager.CaveVillager;
import com.suring_fun.attender.generators.MarkovNameGenerator;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.npc.villager.VillagerType;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.storage.loot.LootTable;

/**
 * Feature responsible for generating the layout of an underground house structure.
 * This feature defines the geometry, block types, and entity spawning logic for a dungeon-like house.
 */
public class UndergroundHouseFeature implements Feature {

    // ==================== FIELDS ====================
    /** The singleton instance of the UndergroundHouseFeature. */
    public static final UndergroundHouseFeature INSTANCE = new UndergroundHouseFeature();
    /** The MapCodec for serializing and deserializing this feature. */
    public static final MapCodec<UndergroundHouseFeature> CODEC = MapCodec.unit(INSTANCE);

    /** The ResourceKey for the loot table associated with the underground house chests. */
    public static final ResourceKey<LootTable> UNDERGROUND_HOUSE_LOOT = ResourceKey.create(
            Registries.LOOT_TABLE,
            Identifier.fromNamespaceAndPath("sf_attender_mode", "chests/underground_house"));

    /** Array of block states representing fun decorative blocks (50% chance). */
    private static final BlockState[] FUN_DECOR_BLOCKS = {
            Blocks.JUKEBOX.defaultBlockState(),
            Blocks.NOTE_BLOCK.defaultBlockState(),
            Blocks.BELL.defaultBlockState(),
            Blocks.DECORATED_POT.defaultBlockState(),
            Blocks.AMETHYST_BLOCK.defaultBlockState(),
            Blocks.CRYING_OBSIDIAN.defaultBlockState(),
            Blocks.LODESTONE.defaultBlockState(),
            Blocks.TARGET.defaultBlockState(),
            Blocks.POTTED_CRIMSON_FUNGUS.defaultBlockState(),
            Blocks.CHISELED_BOOKSHELF.defaultBlockState()
    };

    /** Array of block states representing all 13 villager workstations plus the enchanting table (50% chance). */
    private static final BlockState[] PROFESSION_AND_ENCHANT_BLOCKS = {
            Blocks.BLAST_FURNACE.defaultBlockState(),
            Blocks.SMOKER.defaultBlockState(),
            Blocks.CARTOGRAPHY_TABLE.defaultBlockState(),
            Blocks.BREWING_STAND.defaultBlockState(),
            Blocks.COMPOSTER.defaultBlockState(),
            Blocks.BARREL.defaultBlockState(),
            Blocks.FLETCHING_TABLE.defaultBlockState(),
            Blocks.CAULDRON.defaultBlockState(),
            Blocks.LECTERN.defaultBlockState(),
            Blocks.STONECUTTER.defaultBlockState(),
            Blocks.LOOM.defaultBlockState(),
            Blocks.SMITHING_TABLE.defaultBlockState(),
            Blocks.GRINDSTONE.defaultBlockState(),
            Blocks.ENCHANTING_TABLE.defaultBlockState()
    };

    private static final MarkovNameGenerator names = new MarkovNameGenerator("/data/sf_attender_mode/names/euro_names.json");

    // ==================== METHODS ====================

    /**
     * Provides the MapCodec for this feature.
     *
     * @return The MapCodec for UndergroundHouseFeature.
     */
    @Override
    public MapCodec<? extends Feature> codec() {
        return CODEC;
    }

    /**
     * Determines if the feature can be placed at the given position.
     *
     * @param level The world generation level.
     * @param chunkGenerator The chunk generator.
     * @param random The random source.
     * @param origin The starting block position.
     * @return true if the feature can be placed, false otherwise.
     */
    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator chunkGenerator, RandomSource random, BlockPos origin) {
        BlockState ground = level.getBlockState(origin.below());
        // Check if the placement is valid based on height, solidity, fluid, and specific block types.
        if (origin.getY() > 22 || !ground.isSolid() || !level.getFluidState(origin).isEmpty()
                || ground.is(Blocks.POLISHED_BLACKSTONE_BRICKS) || ground.is(Blocks.CRIMSON_PLANKS)) {
            return false;
        }

        // Check if the space above the origin is clear enough for the structure.
        for (int dy = 1; dy <= 5; dy++) {
            if (!level.getBlockState(origin.above(dy)).isAir()) {
                return false;
            }
        }

        int floors = random.nextIntBetweenInclusive(3, 10);
        int floorHeight = 4;

        // 40% chance for the abandoned/cursed variant (cobwebs on every floor + iron bar roof cage)
        boolean isCursedHouse = random.nextFloat() < 0.40f;

        BlockState wall = Blocks.CRIMSON_PLANKS.defaultBlockState();
        BlockState pillar = Blocks.CRIMSON_STEM.defaultBlockState();
        BlockState floorBlock = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
        BlockState window = Blocks.GLASS.defaultBlockState();
        BlockState light = Blocks.SHROOMLIGHT.defaultBlockState();
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockState fence = Blocks.CRIMSON_FENCE.defaultBlockState();
        BlockState ironBars = Blocks.IRON_BARS.defaultBlockState();
        BlockState cobweb = Blocks.COBWEB.defaultBlockState();

        // Foundation (7x7)
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                BlockPos base = origin.offset(dx, -1, dz);
                if (!level.getBlockState(base).isSolid()) {
                    level.setBlock(base, floorBlock, 2);
                }
            }
        }

        BlockPos prevLadderHole = null;
        BlockState prevLadderState = null;

        for (int f = 0; f < floors; f++) {
            int baseY = origin.getY() + f * floorHeight;
            int rot = random.nextInt(4);

            Direction doorOutDir = rotateDir(Direction.NORTH, rot);
            Direction doorRightDir = doorOutDir.getClockWise();
            BlockPos leftDoorPos = origin.atY(baseY + 1).relative(doorOutDir, 3);
            BlockPos rightDoorPos = leftDoorPos.relative(doorRightDir, 1);

            for (int dy = 0; dy <= floorHeight; dy++) {
                int y = baseY + dy;
                boolean isFloor = (dy == 0);
                boolean isCeiling = (dy == floorHeight);

                for (int dx = -3; dx <= 3; dx++) {
                    for (int dz = -3; dz <= 3; dz++) {
                        BlockPos pos = new BlockPos(origin.getX() + dx, y, origin.getZ() + dz);
                        boolean isCorner = Math.abs(dx) == 3 && Math.abs(dz) == 3;
                        boolean isWall = Math.abs(dx) == 3 || Math.abs(dz) == 3;

                        if (isFloor || isCeiling) {
                            // Continue the ladder seamlessly through the floor slab
                            if (isFloor && prevLadderHole != null && prevLadderState != null
                                    && pos.getX() == prevLadderHole.getX()
                                    && pos.getZ() == prevLadderHole.getZ()) {
                                level.setBlock(pos, prevLadderState, 2);
                                continue;
                            }

                            if (isCeiling && ((dx == 0 && dz == 0) || (isCorner && f == floors - 1))) {
                                level.setBlock(pos, light, 2);
                            } else {
                                level.setBlock(pos, floorBlock, 2);
                            }
                        } else if (isCorner) {
                            level.setBlock(pos, (dy == 2) ? light : pillar, 2);
                        } else if (isWall) {
                            boolean isDoorZone = (pos.getX() == leftDoorPos.getX() && pos.getZ() == leftDoorPos.getZ())
                                    || (pos.getX() == rightDoorPos.getX() && pos.getZ() == rightDoorPos.getZ());
                            boolean isWindow = (dy == 2) && (Math.abs(dx) == 1 || Math.abs(dz) == 1) && !isDoorZone;
                            level.setBlock(pos, isWindow ? window : wall, 2);
                        } else {
                            // Do not overwrite the trapdoor placed above the previous floor's ladder
                            if (dy == 1 && level.getBlockState(pos).is(Blocks.CRIMSON_TRAPDOOR)) {
                                continue;
                            }
                            level.setBlock(pos, air, 2);
                        }
                    }
                }
            }

            // Exterior balcony on upper floors
            if (f > 0) {
                level.setBlock(leftDoorPos.relative(doorOutDir, 1).below(), floorBlock, 2);
                level.setBlock(rightDoorPos.relative(doorOutDir, 1).below(), floorBlock, 2);
            }

            // Double doors
            Direction doorFacing = doorOutDir.getOpposite();
            BlockState leftDoor = Blocks.CRIMSON_DOOR.defaultBlockState()
                    .setValue(DoorBlock.FACING, doorFacing)
                    .setValue(DoorBlock.HINGE, DoorHingeSide.RIGHT);
            level.setBlock(leftDoorPos, leftDoor.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER), 2);
            level.setBlock(leftDoorPos.above(), leftDoor.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), 2);

            BlockState rightDoor = Blocks.CRIMSON_DOOR.defaultBlockState()
                    .setValue(DoorBlock.FACING, doorFacing)
                    .setValue(DoorBlock.HINGE, DoorHingeSide.LEFT);
            level.setBlock(rightDoorPos, rightDoor.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER), 2);
            level.setBlock(rightDoorPos.above(), rightDoor.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), 2);

            // Ladder in rotated (-2, -2) corner + trapdoor at the top of the shaft
            Direction ladderFacing = rotateDir(Direction.SOUTH, rot);
            BlockState ladderState = Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, ladderFacing);
            for (int dy = 1; dy <= floorHeight; dy++) {
                BlockPos ladderPos = rotateOffset(origin, -2, baseY + dy, -2, rot);
                level.setBlock(ladderPos, ladderState, 2);
            }

            BlockPos holeCeilingPos = rotateOffset(origin, -2, baseY + floorHeight, -2, rot);
            BlockPos trapdoorPos = holeCeilingPos.above();
            BlockState trapdoorState = Blocks.CRIMSON_TRAPDOOR.defaultBlockState()
                    .setValue(TrapDoorBlock.FACING, ladderFacing)
                    .setValue(TrapDoorBlock.HALF, Half.BOTTOM)
                    .setValue(TrapDoorBlock.OPEN, false);
            level.setBlock(trapdoorPos, trapdoorState, 2);
            // 2 Beds (clear of all 4 corners)
            placeBed(level, rotateOffset(origin, 2, baseY + 1, -1, rot), rotateDir(Direction.SOUTH, rot));
            placeBed(level, rotateOffset(origin, 0, baseY + 1, 2, rot), rotateDir(Direction.EAST, rot));
            // Loot chest
            BlockPos chestPos = rotateOffset(origin, -2, baseY + 1, 1, rot);
            Direction chestFacing = rotateDir(Direction.EAST, rot);
            level.setBlock(chestPos, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, chestFacing), 2);
            RandomizableContainer.setBlockEntityLootTable(level, random, chestPos, UNDERGROUND_HOUSE_LOOT);
            // 1. Select the central block of the floor and determine the villager profession
            BlockState centerBlock;
            ResourceKey<VillagerProfession> professionKey;

            if (random.nextBoolean()) {
                // 50% — decorative block (villager gets a random "mystical/everyday" profession)
                centerBlock = FUN_DECOR_BLOCKS[random.nextInt(FUN_DECOR_BLOCKS.length)];
                ResourceKey<VillagerProfession>[] fallbackProfs = new ResourceKey[] {
                        VillagerProfession.CLERIC,
                        VillagerProfession.LIBRARIAN,
                        VillagerProfession.CARTOGRAPHER,
                        VillagerProfession.MASON
                };
                professionKey = fallbackProfs[random.nextInt(fallbackProfs.length)];
            } else {
                // 50% — workstation or enchanting table with precise profession binding
                int idx = random.nextInt(PROFESSION_AND_ENCHANT_BLOCKS.length);
                centerBlock = PROFESSION_AND_ENCHANT_BLOCKS[idx];
                professionKey = getProfessionForBlock(centerBlock.getBlock());
            }
            level.setBlock(origin.atY(baseY + 1), centerBlock, 2);

            // 2. Spawn Cave Villager (1 per floor in a normal house, or 1 for the whole house if
            // you want less load)
            if (random.nextFloat() <= 0.75f) {
                CaveVillager caveVillager = ModEntities.CAVE_VILLAGER.create(
                        level.getLevel(), EntitySpawnReason.CHUNK_GENERATION);
                if (caveVillager != null) {
                    double vx = origin.getX() + 0.5 + (random.nextDouble() - 0.5) * 2.0;
                    double vz = origin.getZ() + 0.5 + (random.nextDouble() - 0.5) * 2.0;
                    caveVillager.snapTo(vx, baseY + 1.0, vz, random.nextFloat() * 360.0F, 0.0F);

                    Holder<VillagerProfession> profHolder = BuiltInRegistries.VILLAGER_PROFESSION
                            .getOrThrow(professionKey);
                    Holder<VillagerType> typeHolder = BuiltInRegistries.VILLAGER_TYPE
                            .getOrThrow(VillagerType.PLAINS);

                    caveVillager.setupCaveVillager(level.getLevel(), profHolder, typeHolder, isCursedHouse);

                    // If the house is cursed, assign a localized sign "Patient No.XXXXX"
                    if (isCursedHouse) {
                        int patientNumber = random.nextIntBetweenInclusive(10000, 99999);
                        caveVillager.setCustomName(Component.translatable(
                                "entity.sf_attender_mode.cave_villager.cursed_name",
                                String.valueOf(patientNumber)).setStyle(Style.EMPTY.withColor(0xFF5555).withItalic(false)));
                        // false = name is visible when aiming (like a sign), true = glows through walls always
                        caveVillager.setCustomNameVisible(false);
                    }
                    else {
                        caveVillager.setCustomName(Component.literal(names.generate(random, 4, 32)));
                    }

                    level.addFreshEntity(caveVillager);
                }
            }

            // 40% Cursed House: 2–4 cobwebs on every floor
            if (isCursedHouse) {
                int webCount = random.nextIntBetweenInclusive(2, 4);
                int placedWebs = 0;
                for (int attempt = 0; attempt < 20 && placedWebs < webCount; attempt++) {
                    int wx = random.nextIntBetweenInclusive(-2, 2);
                    int wy = random.nextIntBetweenInclusive(baseY + 1, baseY + floorHeight - 1);
                    int wz = random.nextIntBetweenInclusive(-2, 2);
                    BlockPos webPos = new BlockPos(origin.getX() + wx, wy, origin.getZ() + wz);
                    boolean isOnCurrentLadder = (webPos.getX() == holeCeilingPos.getX()
                            && webPos.getZ() == holeCeilingPos.getZ());
                    boolean isOnPrevLadder = (prevLadderHole != null && webPos.getX() == prevLadderHole.getX()
                            && webPos.getZ() == prevLadderHole.getZ());
                    if (!isOnCurrentLadder && !isOnPrevLadder && level.getBlockState(webPos).isAir()) {
                        level.setBlock(webPos, cobweb, 2);
                        placedWebs++;
                    }
                }
            }
            // Update ladder tracking for the next floor
            prevLadderHole = holeCeilingPos;
            prevLadderState = ladderState;
        }
        // --- ROOF PARAPET & 40% IRON BAR CAGE (1 passage, flag 2) ---
        int roofY = origin.getY() + floors * floorHeight + 1;
        int cageTopY = roofY + 3;

        if (!isCursedHouse) {
            // Normal house: corner glow lights + fence around the roof perimeter
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    boolean isEdge = Math.abs(dx) == 3 || Math.abs(dz) == 3;
                    boolean isCorner = Math.abs(dx) == 3 && Math.abs(dz) == 3;
                    if (!isEdge)
                        continue;

                    BlockPos pos = new BlockPos(origin.getX() + dx, roofY, origin.getZ() + dz);
                    if (level.getBlockState(pos).isAir()) {
                        if (isCorner) {
                            level.setBlock(pos, light, 2);
                        } else {
                            BlockState connectedFence = withPrecomputedConnections(
                                    level, origin, dx, roofY, dz, roofY, false, fence);
                            level.setBlock(pos, connectedFence, 2);
                        }
                    }
                }
            }
        } else {
            // Cursed house (40%): corner glow lights in the foundation + cage made of iron bars
            for (int y = roofY; y <= cageTopY; y++) {
                boolean isRoofCap = (y == cageTopY);
                for (int dx = -3; dx <= 3; dx++) {
                    for (int dz = -3; dz <= 3; dz++) {
                        boolean isEdge = Math.abs(dx) == 3 || Math.abs(dz) == 3;
                        boolean isCorner = Math.abs(dx) == 3 && Math.abs(dz) == 3;
                        if (!isEdge && !isRoofCap)
                            continue;

                        BlockPos pos = new BlockPos(origin.getX() + dx, y, origin.getZ() + dz);
                        if (y == roofY && isCorner) {
                            if (level.getBlockState(pos).isAir()) {
                                level.setBlock(pos, light, 2);
                            }
                            continue;
                        }

                        if (level.getBlockState(pos).isAir() || level.getBlockState(pos).is(Blocks.CRIMSON_FENCE)) {
                            BlockState connectedBars = withPrecomputedConnections(
                                    level, origin, dx, y, dz, roofY, true, ironBars);
                            level.setBlock(pos, connectedBars, 2);
                        }
                    }
                }
            }
        }

        return true;
    }

    /**
     * Rotates a block position based on rotation parameters.
     *
     * @param origin The base block position.
     * @param dx The offset in the X direction.
     * @param y The offset in the Y direction.
     * @param dz The offset in the Z direction.
     * @param rot The rotation value.
     * @return The new BlockPos after rotation.
     */
    private BlockPos rotateOffset(BlockPos origin, int dx, int y, int dz, int rot) {
        return switch (rot & 3) {
            case 1 -> new BlockPos(origin.getX() - dz, y, origin.getZ() + dx);
            case 2 -> new BlockPos(origin.getX() - dx, y, origin.getZ() - dz);
            case 3 -> new BlockPos(origin.getX() + dz, y, origin.getZ() - dx);
            default -> new BlockPos(origin.getX() + dx, y, origin.getZ() + dz);
        };
    }

    /**
     * Rotates a direction based on rotation parameters.
     *
     * @param dir The base direction.
     * @param rot The rotation value.
     * @return The rotated Direction.
     */
    private Direction rotateDir(Direction dir, int rot) {
        Direction result = dir;
        for (int i = 0; i < (rot & 3); i++) {
            result = result.getClockWise();
        }
        return result;
    }

    /**
     * Places a bed structure (foot and head) at the specified position.
     *
     * @param level The world generation level.
     * @param footPos The position for the bed foot.
     * @param facing The facing direction of the bed.
     */
    private void placeBed(WorldGenLevel level, BlockPos footPos, Direction facing) {
        BlockPos headPos = footPos.relative(facing);
        BlockState base = Blocks.BED.lime().defaultBlockState().setValue(BedBlock.FACING, facing);
        level.setBlock(footPos, base.setValue(BedBlock.PART, BedPart.FOOT), 2);
        level.setBlock(headPos, base.setValue(BedBlock.PART, BedPart.HEAD), 2);
    }

    /**
     * Calculates the block state for a given position based on connections to neighboring blocks.
     *
     * @param level The world generation level.
     * @param origin The base position for calculating neighbors.
     * @param dx The offset in X.
     * @param y The offset in Y.
     * @param dz The offset in Z.
     * @param roofY The roof Y level.
     * @param isCursedHouse Whether the house is cursed.
     * @param baseState The base block state to modify.
     * @return The modified BlockState.
     */
    private BlockState withPrecomputedConnections(
            WorldGenLevel level, BlockPos origin, int dx, int y, int dz,
            int roofY, boolean isCursedHouse, BlockState baseState) {
        return baseState
                .setValue(CrossCollisionBlock.NORTH, willConnect(level, origin, dx, y, dz - 1, roofY, isCursedHouse))
                .setValue(CrossCollisionBlock.SOUTH, willConnect(level, origin, dx, y, dz + 1, roofY, isCursedHouse))
                .setValue(CrossCollisionBlock.EAST, willConnect(level, origin, dx + 1, y, dz, roofY, isCursedHouse))
                .setValue(CrossCollisionBlock.WEST, willConnect(level, origin, dx - 1, y, dz, roofY, isCursedHouse));
    }

    /**
     * Checks if a neighboring block should be connected based on the structure's rules.
     *
     * @param level The world generation level.
     * @param origin The base position.
     * @param nx The neighbor's X offset.
     * @param y The neighbor's Y offset.
     * @param nz The neighbor's Z offset.
     * @param roofY The roof Y level.
     * @param isCursedHouse Whether the house is cursed.
     * @return true if the neighbor should be connected, false otherwise.
     */
    private boolean willConnect(
            WorldGenLevel level, BlockPos origin, int nx, int y, int nz,
            int roofY, boolean isCursedHouse) {
        // 1. Check beforehand if an element of our fence, block, or corner light exists at the neighbor coordinate
        if (nx >= -3 && nx <= 3 && nz >= -3 && nz <= 3) {
            boolean isEdge = Math.abs(nx) == 3 || Math.abs(nz) == 3;
            if (!isCursedHouse && y == roofY && isEdge) {
                return true;
            }
            if (isCursedHouse) {
                int cageTopY = roofY + 3;
                if ((y >= roofY && y < cageTopY && isEdge) || y == cageTopY) {
                    return true;
                }
            }
        }

        // 2. If the neighbor is outside the roof (e.g., cave wall) — check the actual block in the world
        BlockPos neighborPos = new BlockPos(origin.getX() + nx, y, origin.getZ() + nz);
        BlockState neighbor = level.getBlockState(neighborPos);
        return neighbor.is(Blocks.CRIMSON_FENCE)
                || neighbor.is(Blocks.IRON_BARS)
                || neighbor.is(Blocks.SHROOMLIGHT)
                || neighbor.isSolidRender();
    }

    /**
     * Determines the appropriate VillagerProfession based on the workstation block type.
     *
     * @param block The block whose type is being checked.
     * @return The corresponding VillagerProfession.
     */
    private ResourceKey<VillagerProfession> getProfessionForBlock(Block block) {
        if (block == Blocks.BLAST_FURNACE)
            return VillagerProfession.ARMORER;
        if (block == Blocks.SMOKER)
            return VillagerProfession.BUTCHER;
        if (block == Blocks.CARTOGRAPHY_TABLE)
            return VillagerProfession.CARTOGRAPHER;
        if (block == Blocks.BREWING_STAND)
            return VillagerProfession.CLERIC;
        if (block == Blocks.COMPOSTER)
            return VillagerProfession.FARMER;
        if (block == Blocks.BARREL)
            return VillagerProfession.FISHERMAN;
        if (block == Blocks.FLETCHING_TABLE)
            return VillagerProfession.FLETCHER;
        if (block == Blocks.CAULDRON)
            return VillagerProfession.LEATHERWORKER;
        if (block == Blocks.LECTERN)
            return VillagerProfession.LIBRARIAN;
        if (block == Blocks.STONECUTTER)
            return VillagerProfession.MASON;
        if (block == Blocks.LOOM)
            return VillagerProfession.SHEPHERD;
        if (block == Blocks.SMITHING_TABLE)
            return VillagerProfession.TOOLSMITH;
        if (block == Blocks.GRINDSTONE)
            return VillagerProfession.WEAPONSMITH;
        return VillagerProfession.CLERIC; // Default for ENCHANTING_TABLE
    }
}
