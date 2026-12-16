package net.memezforbeanz.gravityapi.mixin.rotation;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.memezforbeanz.gravityapi.placement.CubeRotation;
import net.memezforbeanz.gravityapi.rotation.RotationLookup;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RedstoneTorchBlock;
import net.minecraft.world.level.block.RedstoneWallTorchBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Torches read the block they hang on through a fixed world offset from their stored state. */
@Mixin({RedstoneTorchBlock.class, RedstoneWallTorchBlock.class})
public abstract class RotationTorchMixin {
    @WrapOperation(method = "hasNeighborSignal", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;hasSignal(Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Z"))
    private boolean gravityapi$localSupportSignal(Level level, BlockPos support, Direction direction, Operation<Boolean> original) {
        BlockPos pos = support.relative(direction.getOpposite());
        CubeRotation r = RotationLookup.get(level, pos);
        if (r == null) return original.call(level, support, direction);
        Direction toSupport = r.apply(direction);
        return original.call(level, pos.relative(toSupport), toSupport);
    }
}
