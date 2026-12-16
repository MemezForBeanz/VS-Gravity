package net.memezforbeanz.gravityapi.mixin.rotation;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.memezforbeanz.gravityapi.rotation.LocalLogic;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.SignalGetter;
import net.minecraft.world.level.block.DiodeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Repeater and comparator input, side and output neighbours follow the rotated heading. */
@Mixin(DiodeBlock.class)
public abstract class RotationDiodeMixin {
    @WrapMethod(method = "getInputSignal")
    private int gravityapi$input(Level level, BlockPos pos, BlockState state, Operation<Integer> original) {
        return LocalLogic.in(level, pos, state, () -> original.call(level, pos, state));
    }

    @WrapMethod(method = "getAlternateSignal")
    private int gravityapi$sides(SignalGetter level, BlockPos pos, BlockState state, Operation<Integer> original) {
        return LocalLogic.in(level, pos, state, () -> original.call(level, pos, state));
    }

    @WrapMethod(method = "updateNeighborsInFront")
    private void gravityapi$front(Level level, BlockPos pos, BlockState state, Operation<Void> original) {
        LocalLogic.in(level, pos, state, () -> original.call(level, pos, state));
    }

    // Reads its own heading, then the output neighbour's: each comes from its own cell's rotation.
    @SuppressWarnings({"rawtypes", "unchecked"})
    @WrapOperation(method = "shouldPrioritize", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/world/level/block/state/BlockState;getValue(Lnet/minecraft/world/level/block/state/properties/Property;)Ljava/lang/Comparable;"))
    private Comparable gravityapi$ownHeading(BlockState state, Property property, Operation<Comparable> original, BlockGetter level, BlockPos pos) {
        Comparable value = original.call(state, property);
        return value instanceof Direction stored ? LocalLogic.heading(level, pos, stored) : value;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    @WrapOperation(method = "shouldPrioritize", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraft/world/level/block/state/BlockState;getValue(Lnet/minecraft/world/level/block/state/properties/Property;)Ljava/lang/Comparable;"))
    private Comparable gravityapi$outputHeading(BlockState neighbour, Property property, Operation<Comparable> original, BlockGetter level, BlockPos pos, BlockState state) {
        Comparable value = original.call(neighbour, property);
        if (!(value instanceof Direction stored)) return value;
        Direction front = LocalLogic.heading(level, pos, state.getValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING)).getOpposite();
        return LocalLogic.heading(level, pos.relative(front), stored);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    @WrapOperation(method = {"getInputSignal", "getAlternateSignal", "updateNeighborsInFront"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;getValue(Lnet/minecraft/world/level/block/state/properties/Property;)Ljava/lang/Comparable;"))
    private Comparable gravityapi$heading(BlockState state, Property property, Operation<Comparable> original) {
        return (Comparable) LocalLogic.facing(state, property, original.call(state, property));
    }

    @WrapOperation(method = "getAlternateSignal", at = @At(value = "INVOKE", target = "Lnet/minecraft/core/Direction;getClockWise()Lnet/minecraft/core/Direction;"))
    private Direction gravityapi$right(Direction heading, Operation<Direction> original) {
        return LocalLogic.side(heading, true, () -> original.call(heading));
    }

    @WrapOperation(method = "getAlternateSignal", at = @At(value = "INVOKE", target = "Lnet/minecraft/core/Direction;getCounterClockWise()Lnet/minecraft/core/Direction;"))
    private Direction gravityapi$left(Direction heading, Operation<Direction> original) {
        return LocalLogic.side(heading, false, () -> original.call(heading));
    }
}
