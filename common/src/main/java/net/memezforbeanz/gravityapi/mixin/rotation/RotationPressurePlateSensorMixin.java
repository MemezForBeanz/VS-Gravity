package net.memezforbeanz.gravityapi.mixin.rotation;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.memezforbeanz.gravityapi.placement.CubeRotation;
import net.memezforbeanz.gravityapi.rotation.LocalLogic;
import net.memezforbeanz.gravityapi.rotation.RotationLookup;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.PressurePlateBlock;
import net.minecraft.world.level.block.WeightedPressurePlateBlock;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The touch box lies on the plate's own surface. */
@Mixin({PressurePlateBlock.class, WeightedPressurePlateBlock.class})
public abstract class RotationPressurePlateSensorMixin {
    @WrapOperation(method = "getSignalStrength", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/AABB;move(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/AABB;"))
    private AABB gravityapi$localTouch(AABB box, BlockPos pos, Operation<AABB> original, Level level) {
        AABB moved = original.call(box, pos);
        CubeRotation r = RotationLookup.get(level, pos);
        return r == null ? moved : LocalLogic.box(moved, pos, r);
    }
}
