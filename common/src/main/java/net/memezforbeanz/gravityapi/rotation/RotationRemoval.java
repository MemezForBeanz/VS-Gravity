package net.memezforbeanz.gravityapi.rotation;

import net.memezforbeanz.gravityapi.placement.CubeRotation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/** The rotation of the block most recently replaced on this thread, for its onRemove after the chunk write. */
public final class RotationRemoval {
    private record Removed(Level level, BlockPos pos, CubeRotation rotation) {}
    private static final ThreadLocal<Removed> LAST = new ThreadLocal<>();

    private RotationRemoval() {}

    public static void remember(Level level, BlockPos pos, CubeRotation rotation) {
        if (rotation == null) LAST.remove(); else LAST.set(new Removed(level, pos.immutable(), rotation));
    }

    public static CubeRotation recent(Level level, BlockPos pos) {
        Removed removed = LAST.get();
        return removed != null && removed.level() == level && removed.pos().equals(pos) ? removed.rotation() : null;
    }
}
