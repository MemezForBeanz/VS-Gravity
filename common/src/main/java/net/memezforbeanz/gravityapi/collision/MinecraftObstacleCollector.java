package net.memezforbeanz.gravityapi.collision;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.memezforbeanz.gravityapi.compat.vs2.VS2Helper;
import net.memezforbeanz.gravityapi.compat.vs2.VS2Integration;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Bridges Minecraft's {@link Level} and optional Valkyrien Skies ships into unified
 * {@link CollisionObstacle} lists for {@link CapsuleCollider}.
 */
public final class MinecraftObstacleCollector {
    private static final Logger LOGGER = LoggerFactory.getLogger(MinecraftObstacleCollector.class);

    /** Above this many cells, a ship is searched along the capsule's path instead of in one box. */
    private static final long SINGLE_BOX_CELLS = 8192L;
    /** Non-air cells one entity may look up on one ship per move; reaching it is logged. */
    private static final int MAX_SHIP_CELLS = 1 << 18;
    private static boolean cellBudgetWarned = false;

    private static final int[][] FACE_OFFSETS = {
            {-1, 0, 0}, {1, 0, 0},
            {0, -1, 0}, {0, 1, 0},
            {0, 0, -1}, {0, 0, 1}
    };

    private MinecraftObstacleCollector() {
    }

    public static Vec3d toVec3d(Vec3 v) {
        return new Vec3d(v.x, v.y, v.z);
    }

    public static Vec3 toMcVec(Vec3d v) {
        return new Vec3(v.x(), v.y(), v.z());
    }

    public static Box3d toBox3d(AABB aabb) {
        return new Box3d(aabb.minX, aabb.minY, aabb.minZ, aabb.maxX, aabb.maxY, aabb.maxZ);
    }

    public static AABB toMcBox(Box3d box) {
        return new AABB(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ());
    }

    public static AABB makeCapsuleEnvelope(Vec3 feetPos, Vec3 up, double width, double height) {
        return toMcBox(CapsuleGeometry.worldEnvelope(toVec3d(feetPos), toVec3d(up).normalize(), width, height));
    }

    /**
     * Gather all world block boxes, intersecting VS2 ship block boxes (in each ship's shipyard
     * space), and hard-collision entity boxes along the swept capsule path.
     */
    public static List<CollisionObstacle> collect(
            @Nullable Entity mover,
            Level level,
            Vec3 start,
            Vec3 movement,
            Vec3 up,
            double width,
            double height,
            double stepHeight,
            boolean includeEntities
    ) {
        Vec3d startD = toVec3d(start);
        Vec3d moveD = toVec3d(movement);
        Vec3d upD = toVec3d(up).normalize();

        double radius = CapsuleGeometry.radius(width);
        double effHeight = CapsuleGeometry.effectiveHeight(height, radius);
        double bodyScale = CapsuleGeometry.bodyScale(effHeight);
        double margin = Math.max(0.25, radius * 0.5) * bodyScale;

        Box3d startEnv = CapsuleGeometry.worldEnvelope(startD, upD, width, effHeight);
        Box3d swept = startEnv
                .expandTowards(moveD)
                .expandTowards(upD.scale(Math.max(0.0, stepHeight * bodyScale)))
                .inflate(margin);
        AABB worldQuery = toMcBox(swept);

        List<CollisionObstacle> obstacles = new ArrayList<>(32);
        CollisionContext context = mover != null ? CollisionContext.of(mover) : CollisionContext.empty();
        collectBlocksInBox(level, worldQuery, null, context, obstacles);

        if (VS2Integration.isVS2Loaded()) {
            for (AffineFrame ship : VS2Helper.collisionFramesIntersecting(level, worldQuery)) {
                AABB shipQuery = toMcBox(ship.worldToLocalBox(swept));
                if (boxCellCount(shipQuery) <= SINGLE_BOX_CELLS) {
                    collectBlocksInBox(level, shipQuery, ship, CollisionContext.empty(), obstacles);
                } else {
                    collectShipBlocksAlongPath(level, SweptCapsuleQuery.localBoxes(
                            startD, moveD, upD, radius, effHeight, stepHeight * bodyScale, margin, ship
                    ), ship, obstacles);
                }
            }
        }

        if (includeEntities && mover != null) {
            List<VoxelShape> entityShapes = level.getEntityCollisions(mover, worldQuery);
            for (VoxelShape shape : entityShapes) {
                if (shape.isEmpty()) {
                    continue;
                }
                for (AABB part : shape.toAabbs()) {
                    Box3d box = toBox3d(part);
                    // Ignore entity boxes the capsule already sits deep inside at move start,
                    // matching vanilla's swept collision semantics.
                    if (!CapsuleCollider.overlapsBox(startD, upD, width, effHeight, box, 0.05)) {
                        obstacles.add(CollisionObstacle.worldSolid(box));
                    }
                }
            }
        }

        return obstacles;
    }

    /** Pose-fit test against world and ship blocks (excludes solid entity obstacles). */
    public static boolean fits(Entity entity, Vec3 feetPos, Vec3 up, double width, double height) {
        List<CollisionObstacle> obstacles = collect(
                null, entity.level(), feetPos, Vec3.ZERO, up, width, height, 0.0, false
        );
        return CapsuleCollider.fits(toVec3d(feetPos), toVec3d(up), width, height, obstacles);
    }

    /** Pose-fit test against world blocks and solid entities, which vanilla's server movement checks look at. */
    public static boolean fitsInWorld(Entity entity, Vec3 feetPos, Vec3 up, double width, double height) {
        return CapsuleCollider.fits(toVec3d(feetPos), toVec3d(up), width, height,
                worldObstaclesAt(entity, feetPos, up, width, height));
    }

    /**
     * Capsule version of the server's {@code isPlayerCollidingWithAnythingNew}: whether standing at
     * {@code to} overlaps a world block or solid entity that standing at {@code from} didn't. The
     * vanilla check uses the bounding box, which here is the loose envelope of a tilted capsule and
     * reaches into blocks the capsule never touches.
     */
    public static boolean collidesWithAnythingNew(Entity entity, Vec3 from, Vec3 to, Vec3 up) {
        double width = entity.getBbWidth();
        double height = entity.getBbHeight();
        List<CollisionObstacle> obstacles = worldObstaclesAt(entity, to, up, width, height);
        return CapsuleCollider.overlapsAnythingNew(toVec3d(from), toVec3d(to), toVec3d(up), width, height, obstacles);
    }

    private static List<CollisionObstacle> worldObstaclesAt(
            Entity entity, Vec3 feetPos, Vec3 up, double width, double height
    ) {
        List<CollisionObstacle> obstacles = new ArrayList<>();
        AABB envelope = makeCapsuleEnvelope(feetPos, up, width, height);
        collectBlocksInBox(entity.level(), envelope, null, CollisionContext.of(entity), obstacles);
        for (VoxelShape shape : entity.level().getEntityCollisions(entity, envelope)) {
            for (AABB part : shape.toAabbs()) {
                obstacles.add(CollisionObstacle.worldSolid(toBox3d(part)));
            }
        }
        return obstacles;
    }

    /**
     * Check whether solid ground (world terrain, VS2 ships, or solid entities) supports the
     * entity within {@code probeDepth} below {@code feetPos} along {@code -up}. Used for sneak
     * edge-protection under arbitrary/ship gravity.
     */
    public static boolean hasSupportBelow(Entity entity, Vec3 feetPos, Vec3 up, double probeDepth) {
        Vec3 normUp = up.normalize();
        Vec3 probeMove = normUp.scale(-probeDepth);
        List<CollisionObstacle> obstacles = collect(
                entity, entity.level(), feetPos, probeMove, normUp,
                entity.getBbWidth(), entity.getBbHeight(), 0.0, true
        );
        CapsuleSweepResult res = CapsuleCollider.collide(
                toVec3d(feetPos), toVec3d(probeMove), toVec3d(normUp), toVec3d(normUp),
                entity.getBbWidth(), entity.getBbHeight(), 0.0, false, obstacles
        );
        return res.grounded();
    }

    /**
     * True if the entity's rotated eye sphere intersects a suffocating world or ship block.
     */
    public static boolean isEyeInWall(Entity entity) {
        Vec3 eye = entity.getEyePosition();
        double eyeRadius = Math.max(0.05, entity.getBbWidth() * 0.4);
        AABB eyeQuery = new AABB(
                eye.x - eyeRadius, eye.y - eyeRadius, eye.z - eyeRadius,
                eye.x + eyeRadius, eye.y + eyeRadius, eye.z + eyeRadius
        );
        Level level = entity.level();
        if (anySuffocatingInBox(level, eyeQuery, toVec3d(eye), eyeRadius)) {
            return true;
        }
        if (VS2Integration.isVS2Loaded()) {
            for (AffineFrame ship : VS2Helper.collisionFramesIntersecting(level, eyeQuery)) {
                AABB shipBox = toMcBox(ship.worldToLocalBox(toBox3d(eyeQuery)));
                Vec3d localEye = ship.worldToLocalPoint(toVec3d(eye));
                if (boxCellCount(shipBox) <= MAX_SHIP_CELLS
                        && anySuffocatingInBox(level, shipBox, localEye, eyeRadius * ship.worldToLocalScale())) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * World block positions actually overlapped by the entity's capsule spheres (replaces vanilla's
     * loose AABB scan in {@code Entity#checkInsideBlocks}).
     */
    public static Set<BlockPos> collectOverlappingWorldBlocks(Entity entity, Vec3 up) {
        Set<BlockPos> positions = new LinkedHashSet<>();
        Vec3d feet = toVec3d(entity.position());
        Vec3d normUp = toVec3d(up).normalize();
        double radius = CapsuleGeometry.radius(entity.getBbWidth());
        double effHeight = CapsuleGeometry.effectiveHeight(entity.getBbHeight(), radius);
        double[] offsets = CapsuleGeometry.sphereOffsets(effHeight, radius);
        // Slightly shrunk to match vanilla checkInsideBlocks's 1e-3 deflation
        double r = Math.max(0.005, radius - 1.0E-3);
        double rSq = r * r;

        for (double offset : offsets) {
            Vec3d c = feet.add(normUp.scale(offset));
            int minX = Mth.floor(c.x() - r);
            int minY = Mth.floor(c.y() - r);
            int minZ = Mth.floor(c.z() - r);
            int maxX = Mth.floor(c.x() + r);
            int maxY = Mth.floor(c.y() + r);
            int maxZ = Mth.floor(c.z() + r);
            for (int x = minX; x <= maxX; x++) {
                for (int y = minY; y <= maxY; y++) {
                    for (int z = minZ; z <= maxZ; z++) {
                        Box3d cell = new Box3d(x, y, z, x + 1, y + 1, z + 1);
                        if (c.sub(cell.clampPoint(c)).lengthSq() < rSq) {
                            positions.add(new BlockPos(x, y, z));
                        }
                    }
                }
            }
        }
        return positions;
    }

    private static boolean anySuffocatingInBox(
            Level level, AABB box, Vec3d center, double radius
    ) {
        int minX = Mth.floor(box.minX);
        int minY = Math.max(level.getMinBuildHeight(), Mth.floor(box.minY));
        int minZ = Mth.floor(box.minZ);
        int maxX = Mth.floor(box.maxX);
        int maxY = Math.min(level.getMaxBuildHeight() - 1, Mth.floor(box.maxY));
        int maxZ = Mth.floor(box.maxZ);
        double rSq = radius * radius;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    pos.set(x, y, z);
                    if (!level.hasChunkAt(pos)) {
                        continue;
                    }
                    BlockState state = level.getBlockState(pos);
                    if (state.isAir() || !state.isSuffocating(level, pos)) {
                        continue;
                    }
                    VoxelShape shape = state.getCollisionShape(level, pos);
                    if (shape.isEmpty()) {
                        continue;
                    }
                    for (AABB part : shape.toAabbs()) {
                        Box3d b = new Box3d(
                                part.minX + x, part.minY + y, part.minZ + z,
                                part.maxX + x, part.maxY + y, part.maxZ + z
                        );
                        if (center.sub(b.clampPoint(center)).lengthSq() < rSq) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    private static void collectBlocksInBox(
            Level level,
            AABB queryBox,
            @Nullable FrameTransform transform,
            CollisionContext context,
            List<CollisionObstacle> out
    ) {
        int minX = Mth.floor(queryBox.minX);
        int minY = Math.max(level.getMinBuildHeight(), Mth.floor(queryBox.minY));
        int minZ = Mth.floor(queryBox.minZ);
        int maxX = Mth.floor(queryBox.maxX);
        int maxY = Math.min(level.getMaxBuildHeight() - 1, Mth.floor(queryBox.maxY));
        int maxZ = Mth.floor(queryBox.maxZ);

        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos neighborPos = new BlockPos.MutableBlockPos();

        // Fences and walls stand taller than their cell: look one cell lower for those
        int lowestY = Math.max(level.getMinBuildHeight(), minY - 1);
        for (int x = minX; x <= maxX; x++) {
            for (int y = lowestY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    pos.set(x, y, z);
                    if (level.hasChunkAt(pos) && (y >= minY || level.getBlockState(pos).hasLargeCollisionShape())) {
                        addBlock(level, pos, neighborPos, transform, context, out);
                    }
                }
            }
        }
    }

    private static void addBlock(
            Level level,
            BlockPos pos,
            BlockPos.MutableBlockPos neighborPos,
            @Nullable FrameTransform transform,
            CollisionContext context,
            List<CollisionObstacle> out
    ) {
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) {
            return;
        }
        VoxelShape shape = state.getCollisionShape(level, pos, context);
        if (shape.isEmpty()) {
            return;
        }
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        int exposedMask = computeExposedMask(level, pos, neighborPos, state);
        for (AABB part : shape.toAabbs()) {
            Box3d box = new Box3d(
                    part.minX + x, part.minY + y, part.minZ + z,
                    part.maxX + x, part.maxY + y, part.maxZ + z
            );
            out.add(new CollisionObstacle(box, transform, exposedMask));
        }
    }

    /**
     * Collect a ship's blocks from overlapping boxes, each block once. Works chunk section by
     * section: most of a small-scale ship's surroundings are empty sections, skipped whole.
     */
    private static void collectShipBlocksAlongPath(
            Level level,
            List<Box3d> boxes,
            FrameTransform transform,
            List<CollisionObstacle> out
    ) {
        LongOpenHashSet seen = new LongOpenHashSet();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos neighborPos = new BlockPos.MutableBlockPos();
        for (Box3d box : boxes) {
            int minX = Mth.floor(box.minX()), maxX = Mth.floor(box.maxX());
            // One cell lower: fences and walls stand taller than their cell
            int minY = Math.max(level.getMinBuildHeight(), Mth.floor(box.minY()) - 1);
            int maxY = Math.min(level.getMaxBuildHeight() - 1, Mth.floor(box.maxY()));
            int minZ = Mth.floor(box.minZ()), maxZ = Mth.floor(box.maxZ());
            for (int cx = minX >> 4; cx <= maxX >> 4; cx++) {
                for (int cz = minZ >> 4; cz <= maxZ >> 4; cz++) {
                    if (!level.hasChunk(cx, cz)) {
                        continue;
                    }
                    ChunkAccess chunk = level.getChunk(cx, cz);
                    for (int cy = minY >> 4; cy <= maxY >> 4; cy++) {
                        LevelChunkSection section = chunk.getSection(chunk.getSectionIndexFromSectionY(cy));
                        if (section.hasOnlyAir()) {
                            continue;
                        }
                        for (int x = Math.max(minX, cx << 4); x <= Math.min(maxX, (cx << 4) + 15); x++) {
                            for (int y = Math.max(minY, cy << 4); y <= Math.min(maxY, (cy << 4) + 15); y++) {
                                for (int z = Math.max(minZ, cz << 4); z <= Math.min(maxZ, (cz << 4) + 15); z++) {
                                    if (!seen.add(BlockPos.asLong(x, y, z))) {
                                        continue;
                                    }
                                    if (seen.size() > MAX_SHIP_CELLS) {
                                        warnCellBudget(transform);
                                        return;
                                    }
                                    pos.set(x, y, z);
                                    addBlock(level, pos, neighborPos, transform, CollisionContext.empty(), out);
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private static void warnCellBudget(FrameTransform transform) {
        if (!cellBudgetWarned) {
            cellBudgetWarned = true;
            LOGGER.warn("[Capsule] An entity's move covers over {} blocks of a ship at 1/{} scale; collision with it "
                    + "stops at the blocks nearest the entity (logged once)", MAX_SHIP_CELLS, transform.worldToLocalScale());
        }
    }

    private static int computeExposedMask(
            Level level,
            BlockPos pos,
            BlockPos.MutableBlockPos neighborPos,
            BlockState state
    ) {
        // Non-full shapes (slabs, stairs, fences) keep all faces exposed so step edges work cleanly.
        if (!state.isCollisionShapeFullBlock(level, pos)) {
            return CollisionObstacle.ALL_FACES_EXPOSED;
        }
        int mask = 0;
        for (int i = 0; i < 6; i++) {
            int[] off = FACE_OFFSETS[i];
            neighborPos.set(pos.getX() + off[0], pos.getY() + off[1], pos.getZ() + off[2]);
            BlockState neighbor = level.getBlockState(neighborPos);
            if (!neighbor.isCollisionShapeFullBlock(level, neighborPos)) {
                mask |= (1 << i);
            }
        }
        return mask;
    }

    private static long boxCellCount(AABB box) {
        long dx = (long) Mth.floor(box.maxX) - Mth.floor(box.minX) + 1L;
        long dy = (long) Mth.floor(box.maxY) - Mth.floor(box.minY) + 1L;
        long dz = (long) Mth.floor(box.maxZ) - Mth.floor(box.minZ) + 1L;
        if (dx <= 0 || dy <= 0 || dz <= 0) {
            return 0L;
        }
        return dx * dy * dz;
    }
}
