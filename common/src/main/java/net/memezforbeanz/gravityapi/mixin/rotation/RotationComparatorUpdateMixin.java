package net.memezforbeanz.gravityapi.mixin.rotation;

import net.memezforbeanz.gravityapi.rotation.RotationLookup;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Container changes reach comparators only horizontally; a rotated comparator can read one above or below. */
@Mixin(Level.class)
public abstract class RotationComparatorUpdateMixin {
    @Inject(method = "updateNeighbourForOutputSignal", at = @At("TAIL"))
    private void gravityapi$verticalComparators(BlockPos pos, Block block, CallbackInfo ci) {
        Level level = (Level) (Object) this;
        if (!RotationLookup.anyRotations(level)) return;
        for (Direction direction : new Direction[] {Direction.UP, Direction.DOWN}) {
            BlockPos cell = pos.relative(direction);
            if (!level.hasChunkAt(cell)) continue;
            BlockState state = level.getBlockState(cell);
            if (!(state.getBlock() instanceof ComparatorBlock)) {
                if (!state.isRedstoneConductor(level, cell)) continue;
                cell = cell.relative(direction);
                if (!level.hasChunkAt(cell)) continue;
                state = level.getBlockState(cell);
                if (!(state.getBlock() instanceof ComparatorBlock)) continue;
            }
            if (RotationLookup.get(level, cell) != null) state.neighborChanged(level, cell, block, pos, false);
        }
    }
}
