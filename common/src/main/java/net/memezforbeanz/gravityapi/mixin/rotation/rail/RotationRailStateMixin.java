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
import net.minecraft.world.level.block.RailState;

/** Connections, slopes and shape writes of a rail and its neighbours, in the frame of the rail being solved. */
@Mixin(RailState.class)
public abstract class RotationRailStateMixin {
    @WrapOperation(method = {"getRail", "place"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState gravityapi$read(Level level, BlockPos pos, Operation<BlockState> original) {
        BlockPos real = RailFrame.real(pos);
        return RailFrame.read(real, original.call(level, real));
    }

    @WrapOperation(method = {"connectTo", "place"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"))
    private boolean gravityapi$write(Level level, BlockPos pos, BlockState state, int flags, Operation<Boolean> original) {
        BlockPos real = RailFrame.real(pos);
        return original.call(level, real, RailFrame.write(real, state), flags);
    }

    @WrapOperation(method = {"hasRail", "connectTo", "place"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/BaseRailBlock;isRail(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)Z"))
    private boolean gravityapi$isRail(Level level, BlockPos pos, Operation<Boolean> original) {
        if (!RailFrame.active()) return original.call(level, pos);
        BlockPos real = RailFrame.real(pos);
        return BaseRailBlock.isRail(RailFrame.read(real, level.getBlockState(real)));
    }
}
