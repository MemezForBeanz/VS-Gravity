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

/** Rail survival, removal and neighbour notifications along the rail's own axes. */
@Mixin(BaseRailBlock.class)
public abstract class RotationRailMixin {
    @WrapMethod(method = "onPlace")
    private void gravityapi$onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving, Operation<Void> original) {
        RailFrame.run(level, pos, () -> original.call(state, level, pos, old, moving));
    }

    @WrapMethod(method = "onRemove")
    private void gravityapi$onRemove(BlockState state, Level level, BlockPos pos, BlockState replacement, boolean moving, Operation<Void> original) {
        RailFrame.run(level, pos, () -> original.call(state, level, pos, replacement, moving));
    }

    @WrapMethod(method = "neighborChanged")
    private void gravityapi$neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moving, Operation<Void> original) {
        RailFrame.run(level, pos, () -> original.call(state, level, pos, block, from, moving));
    }

    @WrapMethod(method = "updateDir")
    private BlockState gravityapi$updateDir(Level level, BlockPos pos, BlockState state, boolean placing, Operation<BlockState> original) {
        return RailFrame.with(level, pos, () -> original.call(level, pos, state, placing));
    }

    /** Direct calls (Forge's detector checkPressed) bypass the block-state survival wrapper. */
    @WrapMethod(method = "canSurvive")
    private boolean gravityapi$canSurvive(BlockState state, net.minecraft.world.level.LevelReader level, BlockPos pos, Operation<Boolean> original) {
        if (net.memezforbeanz.gravityapi.rotation.LocalNeighbourView.of(level) != null) return original.call(state, level, pos);
        var r = net.memezforbeanz.gravityapi.rotation.RotationLookup.get(level, pos);
        if (r == null) return original.call(state, level, pos);
        return original.call(state, new net.memezforbeanz.gravityapi.rotation.LocalNeighbourView(level, pos.immutable(), r).proxy(), pos);
    }

    @WrapOperation(method = "shouldBeRemoved", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/BaseRailBlock;canSupportRigidBlock(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Z"))
    private static boolean gravityapi$support(BlockGetter level, BlockPos pos, Operation<Boolean> original) {
        return RailFrame.active() ? RailFrame.rigidSupport(level, pos) : original.call(level, pos);
    }

    @WrapOperation(method = "neighborChanged", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState gravityapi$read(Level level, BlockPos pos, Operation<BlockState> original) {
        BlockPos real = RailFrame.real(pos);
        return RailFrame.read(real, original.call(level, real));
    }

    @WrapOperation(method = "neighborChanged", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;removeBlock(Lnet/minecraft/core/BlockPos;Z)Z"))
    private boolean gravityapi$remove(Level level, BlockPos pos, boolean moving, Operation<Boolean> original) {
        return original.call(level, RailFrame.real(pos), moving);
    }

    @WrapOperation(method = "onRemove", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;updateNeighborsAt(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/Block;)V"))
    private void gravityapi$notify(Level level, BlockPos pos, Block block, Operation<Void> original) {
        original.call(level, RailFrame.real(pos), block);
    }

    @WrapOperation(method = "updateDir", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;hasNeighborSignal(Lnet/minecraft/core/BlockPos;)Z"))
    private boolean gravityapi$signal(Level level, BlockPos pos, Operation<Boolean> original) {
        return original.call(level, RailFrame.real(pos));
    }

    @WrapOperation(method = "updateState(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Z)Lnet/minecraft/world/level/block/state/BlockState;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;neighborChanged(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/Block;Lnet/minecraft/core/BlockPos;Z)V"))
    private void gravityapi$changed(Level level, BlockState state, BlockPos pos, Block block, BlockPos from, boolean moving, Operation<Void> original) {
        BlockPos real = RailFrame.real(pos);
        original.call(level, level.getBlockState(real), real, block, RailFrame.real(from), moving);
    }
}
