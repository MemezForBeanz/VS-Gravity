package net.memezforbeanz.gravityapi.mixin.rotation.rail;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.memezforbeanz.gravityapi.rotation.RailFrame;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import net.minecraft.world.level.block.PoweredRailBlock;

/** Power propagation walks rails along the frame's axes; redstone inputs stay at the real cells. */
@Mixin(PoweredRailBlock.class)
public abstract class RotationPoweredRailMixin {
    @WrapMethod(method = "updateState")
    private void gravityapi$updateState(BlockState state, Level level, BlockPos pos, Block block, Operation<Void> original) {
        RailFrame.run(level, pos, () -> original.call(state, level, pos, block));
    }

    @WrapOperation(method = "isSameRailWithPower", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState gravityapi$read(Level level, BlockPos pos, Operation<BlockState> original) {
        BlockPos real = RailFrame.real(pos);
        return RailFrame.read(real, original.call(level, real));
    }

    @WrapOperation(method = {"isSameRailWithPower", "updateState"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;hasNeighborSignal(Lnet/minecraft/core/BlockPos;)Z"))
    private boolean gravityapi$signal(Level level, BlockPos pos, Operation<Boolean> original) {
        return original.call(level, RailFrame.real(pos));
    }

    @WrapOperation(method = "updateState", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"))
    private boolean gravityapi$write(Level level, BlockPos pos, BlockState state, int flags, Operation<Boolean> original) {
        BlockPos real = RailFrame.real(pos);
        return original.call(level, real, RailFrame.write(real, state), flags);
    }

    @WrapOperation(method = "updateState", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;updateNeighborsAt(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/Block;)V"))
    private void gravityapi$notify(Level level, BlockPos pos, Block block, Operation<Void> original) {
        original.call(level, RailFrame.real(pos), block);
    }
}
