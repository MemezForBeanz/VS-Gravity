package net.memezforbeanz.gravityapi.rotation;

import net.memezforbeanz.gravityapi.placement.CubeRotation;
import net.memezforbeanz.gravityapi.util.VelocityFrames;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * A minecart following a rotated rail: vanilla's track code runs on virtual coordinates in which the rail lies
 * flat in its own cell (virtual = centre + R⁻¹(real − centre)), and its position, velocity and movement are
 * translated at the call boundary. Rail lookups go through {@link RailFrame} with the same origin.
 */
public final class CartFrame {
    private record Frame(AbstractMinecart cart, Vec3 centre, CubeRotation rotation) {}
    private static final ThreadLocal<Frame> CURRENT = new ThreadLocal<>();

    private CartFrame() {}

    /**
     * The rotated rail a cart at this position rides: in its cell or a neighbouring one, with the cart within a
     * block of that rail's track (so a cart left beside or above its rail, e.g. by an older spawn, snaps back on).
     */
    public static BlockPos rotatedRail(Level level, BlockPos cell, Vec3 position) {
        if (!RotationLookup.anyRotations(level)) return null;
        BlockPos best = null;
        double bestDistance = 1.0;
        for (BlockPos rail : new BlockPos[] {cell, cell.below(), cell.above(), cell.north(), cell.south(), cell.east(), cell.west()}) {
            CubeRotation r = RotationLookup.get(level, rail);
            if (r == null || !BaseRailBlock.isRail(level.getBlockState(rail))) continue;
            Vec3 track = Vec3.atCenterOf(rail).add(r.apply(new Vec3(0, -0.4375, 0)));
            double distance = track.distanceTo(position);
            if (distance < bestDistance) { bestDistance = distance; best = rail; }
        }
        return best;
    }

    /** Whether a cart in this cell can ride the rotated rail at rail: the rail's cell or the one above it in its frame. */
    public static boolean rides(BlockPos cell, BlockPos rail, CubeRotation r) {
        return cell.equals(rail) || cell.equals(rail.relative(r.apply(Direction.UP)));
    }

    public static void run(AbstractMinecart cart, BlockPos rail, CubeRotation r, BlockState state, Runnable track) {
        Frame previous = CURRENT.get();
        CURRENT.set(new Frame(cart, Vec3.atCenterOf(rail), r));
        try { RailFrame.run(cart.level(), rail, track); }
        finally { if (previous == null) CURRENT.remove(); else CURRENT.set(previous); }
    }

    private static Frame of(AbstractMinecart cart) {
        Frame frame = CURRENT.get();
        return frame != null && frame.cart() == cart ? frame : null;
    }

    public static boolean active(AbstractMinecart cart) { return of(cart) != null; }

    public static Vec3 virtualPosition(AbstractMinecart cart) {
        Frame f = of(cart);
        return f.centre().add(f.rotation().inverse(cart.position().subtract(f.centre())));
    }

    public static Vec3 realPosition(AbstractMinecart cart, double x, double y, double z) {
        Frame f = of(cart);
        return f.centre().add(f.rotation().apply(new Vec3(x, y, z).subtract(f.centre())));
    }

    /** Any real point (an interpolated render position) in the virtual frame. */
    public static Vec3 virtualPoint(AbstractMinecart cart, double x, double y, double z) {
        Frame f = of(cart);
        return f.centre().add(f.rotation().inverse(new Vec3(x, y, z).subtract(f.centre())));
    }

    private record Held(BlockPos rail, CubeRotation rotation, long time) {}
    private static final java.util.Map<AbstractMinecart, Held> HELD = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private static final long HOLD_TICKS = 5;

    /** The rotated rail a cart is on, for rendering; a cart in the small gap between two rails keeps the last one. */
    public static CubeRotation railRotation(AbstractMinecart cart, BlockPos[] railOut) {
        CubeRotation found = findRail(cart, railOut);
        long now = cart.level().getGameTime();
        if (railOut[0] != null) {
            HELD.put(cart, new Held(railOut[0], found, now));
            return found;
        }
        Held held = HELD.get(cart);
        if (held != null && now - held.time() <= HOLD_TICKS && held.rotation() != null) {
            railOut[0] = held.rail();
            return held.rotation();
        }
        return null;
    }

    private static CubeRotation findRail(AbstractMinecart cart, BlockPos[] railOut) {
        // The rail vanilla finds first (the cart's cell, or the one below), as the server's tick does
        BlockPos cell = cart.blockPosition();
        for (BlockPos vanilla : new BlockPos[] {cell.below(), cell}) {
            if (BaseRailBlock.isRail(cart.level().getBlockState(vanilla))) {
                CubeRotation r = RotationLookup.get(cart.level(), vanilla);
                if (r == null || rides(cell, vanilla, r)) {
                    railOut[0] = vanilla;
                    return r;
                }
            }
        }
        BlockPos rail = rotatedRail(cart.level(), cell, cart.position());
        if (rail == null) return null;
        railOut[0] = rail;
        return RotationLookup.get(cart.level(), rail);
    }

    /** A velocity held in the cart's field frame, as seen in the virtual frame. */
    public static Vec3 toVirtual(AbstractMinecart cart, Vec3 field) {
        return of(cart).rotation().inverse(VelocityFrames.fromFieldFrame(cart, field));
    }

    public static Vec3 fromVirtual(AbstractMinecart cart, Vec3 virtual) {
        return VelocityFrames.inFieldFrame(cart, of(cart).rotation().apply(virtual));
    }

    /** Another entity's world-space velocity (a passenger's push), as seen in the virtual frame. */
    public static Vec3 worldToVirtual(AbstractMinecart cart, Vec3 world) {
        return of(cart).rotation().inverse(world);
    }
}
