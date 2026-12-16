package net.memezforbeanz.gravityapi.mixin.rotation;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.memezforbeanz.gravityapi.rotation.LocalLogic;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The container or item frame a comparator reads lies behind its rotated heading. */
@Mixin(ComparatorBlock.class)
public abstract class RotationComparatorMixin {
    @WrapMethod(method = "getInputSignal")
    private int gravityapi$input(Level level, BlockPos pos, BlockState state, Operation<Integer> original) {
        return LocalLogic.in(level, pos, state, () -> original.call(level, pos, state));
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    @WrapOperation(method = "getInputSignal", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;getValue(Lnet/minecraft/world/level/block/state/properties/Property;)Ljava/lang/Comparable;"))
    private Comparable gravityapi$heading(BlockState state, Property property, Operation<Comparable> original) {
        return (Comparable) LocalLogic.facing(state, property, original.call(state, property));
    }
}
