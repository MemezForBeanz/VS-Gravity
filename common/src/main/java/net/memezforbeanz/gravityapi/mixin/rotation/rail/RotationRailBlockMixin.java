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
import net.minecraft.world.level.block.RailBlock;

/** Junction switching solves its RailState in the switching rail's frame. */
@Mixin(RailBlock.class)
public abstract class RotationRailBlockMixin {
    @WrapMethod(method = "updateState")
    private void gravityapi$updateState(BlockState state, Level level, BlockPos pos, Block block, Operation<Void> original) {
        RailFrame.run(level, pos, () -> original.call(state, level, pos, block));
    }
}
