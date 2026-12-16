package net.memezforbeanz.gravityapi.rotation;

import net.memezforbeanz.gravityapi.placement.CubeRotation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.function.Supplier;

/** Block logic that reads its own heading and offsets in world space, run for a rotated block. */
public final class LocalLogic {
    private record Frame(CubeRotation rotation, BlockState state) {}
    private static final ThreadLocal<Frame> FRAME = new ThreadLocal<>();
    private record Connecting(BlockGetter level, BlockPos pos) {}
    private static final ThreadLocal<Connecting> CONNECTING = new ThreadLocal<>();

    /** Set while finding a respawn spot for a player whose gravity resets to normal on arrival. */
    private static final ThreadLocal<Boolean> RESPAWN_RESETS_GRAVITY = new ThreadLocal<>();
    /** Set while finding any respawn spot, as opposed to waking up in place. */
    private static final ThreadLocal<Boolean> RESPAWNING = new ThreadLocal<>();

    private LocalLogic() {}

    public static <T> T respawning(boolean resetsGravity, Supplier<T> body) {
        Boolean previousReset = RESPAWN_RESETS_GRAVITY.get(), previous = RESPAWNING.get();
        RESPAWN_RESETS_GRAVITY.set(resetsGravity);
        RESPAWNING.set(true);
        try { return body.get(); } finally {
            if (previousReset == null) RESPAWN_RESETS_GRAVITY.remove(); else RESPAWN_RESETS_GRAVITY.set(previousReset);
            if (previous == null) RESPAWNING.remove(); else RESPAWNING.set(previous);
        }
    }
    public static boolean respawning() { return Boolean.TRUE.equals(RESPAWNING.get()); }
    public static boolean respawnResetsGravity() { return Boolean.TRUE.equals(RESPAWN_RESETS_GRAVITY.get()); }

    /** Runs a diode method with the block's true heading; a local neighbour view is already in the block's frame. */
    public static <T> T in(BlockGetter level, BlockPos pos, BlockState state, Supplier<T> body) {
        CubeRotation r = RotationLookup.get(level, pos);
        Frame previous = FRAME.get();
        if (r == null && previous == null) return body.get();
        FRAME.set(r == null ? null : new Frame(r, state));
        try { return body.get(); } finally { if (previous == null) FRAME.remove(); else FRAME.set(previous); }
    }

    public static Object facing(BlockState state, Property<?> property, Object value) {
        Frame frame = FRAME.get();
        if (frame == null || state != frame.state() || property != HorizontalDirectionalBlock.FACING || !(value instanceof Direction d)) return value;
        return frame.rotation().apply(d);
    }

    /** The side of a true heading, turned within the block's own plane. */
    public static Direction side(Direction heading, boolean clockwise, Supplier<Direction> original) {
        Frame frame = FRAME.get();
        if (frame == null) return original.get();
        Direction local = frame.rotation().inverse(heading);
        if (local.getAxis() == Direction.Axis.Y) return original.get();
        return frame.rotation().apply(clockwise ? local.getClockWise() : local.getCounterClockWise());
    }

    /** Wire connection checks compare a direction against the neighbour's heading; both must be in the neighbour's frame. */
    public static <T> T connecting(BlockGetter level, BlockPos pos, Supplier<T> body) {
        Connecting previous = CONNECTING.get();
        boolean relevant = LocalNeighbourView.of(level) != null || RotationLookup.anyRotations(level);
        if (!relevant && previous == null) return body.get();
        CONNECTING.set(relevant ? new Connecting(level, pos.immutable()) : null);
        try { return body.get(); } finally { if (previous == null) CONNECTING.remove(); else CONNECTING.set(previous); }
    }

    /** The wire's direction toward its neighbour, expressed in that neighbour's own frame. */
    public static Direction connectionDirection(Direction direction) {
        Connecting context = CONNECTING.get();
        if (context == null || direction == null) return direction;
        LocalNeighbourView view = LocalNeighbourView.of(context.level());
        BlockGetter level = view != null ? view.level() : context.level();
        Direction world = view != null ? view.rotation().apply(direction) : direction;
        BlockPos neighbour = view != null ? view.world(context.pos().relative(direction)) : context.pos().relative(direction);
        CubeRotation r = RotationLookup.get(level, neighbour);
        return r == null ? world : r.inverse(world);
    }

    /** The true heading of the diode at a cell, from its stored horizontal facing. */
    public static Direction heading(BlockGetter level, BlockPos pos, Direction stored) {
        CubeRotation r = RotationLookup.get(level, pos);
        return r == null ? stored : r.apply(stored);
    }

    public static BlockPos offset(BlockGetter level, BlockPos origin, BlockPos from, Direction direction) {
        CubeRotation r = RotationLookup.get(level, origin);
        return from.relative(r == null ? direction : r.apply(direction));
    }

    /** The entity's gravity frame expressed in the block grid that owns pos: a ship's grid, or the world's. */
    public static org.joml.Quaternionf gridFrame(net.minecraft.world.entity.Entity entity, net.minecraft.world.level.Level level, BlockPos pos) {
        var gravity = net.memezforbeanz.gravityapi.api.GravityChangerAPI.getGravityDirectionVec(entity);
        var anchor = net.memezforbeanz.gravityapi.compat.vs2.VS2Helper.anchoredShipToWorld(gravity, false);
        if (anchor != null) gravity = gravity.withShipRotation(anchor);
        org.joml.Quaternionf frame = new org.joml.Quaternionf(gravity.getPlayerToWorldRotation());
        Object ship = net.memezforbeanz.gravityapi.compat.vs2.VS2Helper.getShipAtBlock(level, pos);
        org.joml.Quaterniond shipRotation = ship == null ? null : net.memezforbeanz.gravityapi.compat.vs2.VS2Helper.getPlacementShipRotation(ship);
        if (shipRotation != null) frame = new org.joml.Quaternionf(shipRotation).conjugate().mul(frame);
        return frame.normalize();
    }

    /** Whether the entity stands upright in a rotated block's frame (its up is the block's up). */
    public static boolean upright(net.minecraft.world.entity.Entity entity, net.minecraft.world.level.Level level, BlockPos pos, CubeRotation r) {
        org.joml.Vector3f up = gridFrame(entity, level, pos).transform(new org.joml.Vector3f(0, 1, 0));
        return up.dot(r.apply(Direction.UP).step()) > 0.7f;
    }

    /** A box in block-local space, rotated about the cell centre. */
    public static AABB box(AABB box, BlockPos pos, CubeRotation r) {
        Vec3 centre = Vec3.atCenterOf(pos);
        Vec3 a = r.apply(new Vec3(box.minX, box.minY, box.minZ).subtract(centre));
        Vec3 b = r.apply(new Vec3(box.maxX, box.maxY, box.maxZ).subtract(centre));
        return new AABB(centre.add(a), centre.add(b));
    }
}
