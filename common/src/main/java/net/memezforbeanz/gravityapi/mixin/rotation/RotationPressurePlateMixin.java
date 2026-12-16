package net.memezforbeanz.gravityapi.mixin.rotation;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.memezforbeanz.gravityapi.rotation.LocalLogic;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A plate strongly powers the block it is mounted on. */
@Mixin(BasePressurePlateBlock.class)
public abstract class RotationPressurePlateMixin {
    @WrapOperation(method = "updateNeighbours", at = @At(value = "INVOKE", target = "Lnet/minecraft/core/BlockPos;below()Lnet/minecraft/core/BlockPos;"))
    private BlockPos gravityapi$localSupport(BlockPos pos, Operation<BlockPos> original, Level level) {
        return LocalLogic.offset(level, pos, pos, Direction.DOWN);
    }
}
