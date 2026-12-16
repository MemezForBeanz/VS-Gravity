package net.memezforbeanz.gravityapi.rotation;

import net.memezforbeanz.gravityapi.placement.CubeRotation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.function.Supplier;

/**
 * Vanilla rail logic (connections, slopes, power, detection) run in the frame of the rail it starts at.
 * Positions inside are virtual: real = origin + R(virtual - origin), so the rail's own cell is unchanged
 * and its neighbours lie along its own axes. Only the world calls inside the rail classes are remapped;
 * neighbouring rails' shapes are re-expressed between their frames, and rails on another plane are hidden.
 */
public final class RailFrame {
    private record Frame(Level level, BlockPos origin, CubeRotation rotation) {}
    private static final ThreadLocal<Frame> CURRENT = new ThreadLocal<>();
    private static final CubeRotation IDENTITY = CubeRotation.of(Rotation.NONE);

    private RailFrame() {}

    /** An entry point of rail logic at a real cell; a level that never stored a rotation costs nothing. */
    public static <T> T with(Level level, BlockPos pos, Supplier<T> body) {
        Frame previous = CURRENT.get();
        Frame next = null;
        if (RotationLookup.anyRotations(level)) {
            CubeRotation r = RotationLookup.get(level, pos);
            if (r == null && !(level.getBlockState(pos).getBlock() instanceof BaseRailBlock)) r = RotationRemoval.recent(level, pos);
            next = new Frame(level, pos.immutable(), r == null ? IDENTITY : r);
        }
        if (next == null && previous == null) return body.get();
        CURRENT.set(next);
        try { return body.get(); } finally { if (previous == null) CURRENT.remove(); else CURRENT.set(previous); }
    }

    public static void run(Level level, BlockPos pos, Runnable body) {
        with(level, pos, () -> { body.run(); return null; });
    }

    public static boolean active() { return CURRENT.get() != null; }

    public static BlockPos real(BlockPos virtual) {
        Frame frame = CURRENT.get();
        if (frame == null || frame.rotation().isIdentity()) return virtual;
        Vec3 offset = frame.rotation().apply(Vec3.atLowerCornerOf(virtual.subtract(frame.origin())));
        return frame.origin().offset((int) Math.round(offset.x), (int) Math.round(offset.y), (int) Math.round(offset.z));
    }

    public static Direction realDirection(Direction virtual) {
        Frame frame = CURRENT.get();
        return frame == null ? virtual : frame.rotation().apply(virtual);
    }

    /** The neighbour's frame relative to ours, or null when its rail lies on another plane. */
    private static Rotation relative(Frame frame, BlockPos real) {
        CubeRotation other = RotationLookup.get(frame.level(), real);
        CubeRotation rel = frame.rotation().inverse().compose(other == null ? IDENTITY : other);
        if (rel.y() != Direction.UP) return null;
        for (Rotation yaw : Rotation.values()) if (CubeRotation.of(yaw).equals(rel)) return yaw;
        return null;
    }

    /** A real cell's state as seen from the frame: rails re-expressed, rails on an unconnectable plane hidden. */
    public static BlockState read(BlockPos real, BlockState state) {
        Frame frame = CURRENT.get();
        if (frame == null || !BaseRailBlock.isRail(state)) return state;
        Rotation yaw = relative(frame, real);
        if (yaw != null) return state.rotate(yaw);
        BlockState edge = acrossEdge(frame, real, state);
        return edge != null ? edge : Blocks.AIR.defaultBlockState();
    }

    /** A state chosen in the frame, written back in the real cell's own frame. */
    public static BlockState write(BlockPos real, BlockState state) {
        Frame frame = CURRENT.get();
        if (frame == null || !BaseRailBlock.isRail(state)) return state;
        Rotation yaw = relative(frame, real);
        if (yaw != null) return state.rotate(inverse(yaw));
        return fromAcrossEdge(frame, real, state);
    }

    /**
     * A rail on the next face over an outside edge (its up is horizontal in this frame, along d) lies one cell down
     * and along d, and sees this rail the same way. Vanilla joins a flat rail to the top of a slope, so it is shown as
     * a slope rising back toward the edge when its own track runs to the edge; both rails then point at each other.
     */
    private static BlockState acrossEdge(Frame frame, BlockPos real, BlockState state) {
        CubeRotation rel = relativeRotation(frame, real);
        Direction d = rel.apply(Direction.UP);
        if (!d.getAxis().isHorizontal() || !(state.getBlock() instanceof BaseRailBlock rail)) return null;
        var property = rail.getShapeProperty();
        Direction toEdge = rel.inverse(Direction.UP);
        if (!exits(state.getValue(property), toEdge)) return null;
        RailShape rising = ascending(d.getOpposite());
        return property.getPossibleValues().contains(rising) ? state.setValue(property, rising) : null;
    }

    /** Vanilla reshaped the rail over the edge to join this one: in its own plane, a straight run to the edge. */
    private static BlockState fromAcrossEdge(Frame frame, BlockPos real, BlockState state) {
        BlockState current = frame.level().getBlockState(real);
        CubeRotation rel = relativeRotation(frame, real);
        Direction d = rel.apply(Direction.UP);
        if (!d.getAxis().isHorizontal() || !(state.getBlock() instanceof BaseRailBlock rail) || !current.is(state.getBlock())) return current;
        var property = rail.getShapeProperty();
        if (state.getValue(property) != ascending(d.getOpposite())) return current;
        Direction toEdge = rel.inverse(Direction.UP);
        if (exits(current.getValue(property), toEdge)) return current;
        RailShape straight = toEdge.getAxis() == Direction.Axis.X ? RailShape.EAST_WEST : RailShape.NORTH_SOUTH;
        return property.getPossibleValues().contains(straight) ? current.setValue(property, straight) : current;
    }

    private static CubeRotation relativeRotation(Frame frame, BlockPos real) {
        CubeRotation other = RotationLookup.get(frame.level(), real);
        return frame.rotation().inverse().compose(other == null ? IDENTITY : other);
    }

    private static RailShape ascending(Direction toward) {
        return switch (toward) {
            case NORTH -> RailShape.ASCENDING_NORTH;
            case SOUTH -> RailShape.ASCENDING_SOUTH;
            case EAST -> RailShape.ASCENDING_EAST;
            default -> RailShape.ASCENDING_WEST;
        };
    }

    /** Whether a rail shape leads out of its cell toward a horizontal direction. */
    private static boolean exits(RailShape shape, Direction direction) {
        return switch (shape) {
            case NORTH_SOUTH, ASCENDING_NORTH, ASCENDING_SOUTH -> direction.getAxis() == Direction.Axis.Z;
            case EAST_WEST, ASCENDING_EAST, ASCENDING_WEST -> direction.getAxis() == Direction.Axis.X;
            case SOUTH_EAST -> direction == Direction.SOUTH || direction == Direction.EAST;
            case SOUTH_WEST -> direction == Direction.SOUTH || direction == Direction.WEST;
            case NORTH_WEST -> direction == Direction.NORTH || direction == Direction.WEST;
            case NORTH_EAST -> direction == Direction.NORTH || direction == Direction.EAST;
        };
    }

    private static Rotation inverse(Rotation yaw) {
        return switch (yaw) {
            case CLOCKWISE_90 -> Rotation.COUNTERCLOCKWISE_90;
            case COUNTERCLOCKWISE_90 -> Rotation.CLOCKWISE_90;
            default -> yaw;
        };
    }

    /** Support under a virtual cell: the real cell along the frame's down, sturdy on its face toward us. */
    public static boolean rigidSupport(BlockGetter level, BlockPos virtual) {
        BlockPos real = real(virtual);
        Direction up = realDirection(Direction.UP);
        return level.getBlockState(real).isFaceSturdy(level, real, up, SupportType.RIGID);
    }

    /** A box in the origin cell's local space, in the real world. */
    public static AABB box(AABB local) {
        Frame frame = CURRENT.get();
        return frame == null || frame.rotation().isIdentity() ? local : LocalLogic.box(local, frame.origin(), frame.rotation());
    }
}
