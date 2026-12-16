package net.memezforbeanz.gravityapi.mixin.rotation;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.memezforbeanz.gravityapi.placement.CubeRotation;
import net.memezforbeanz.gravityapi.rotation.LocalLogic;
import net.memezforbeanz.gravityapi.rotation.LocalNeighbourView;
import net.memezforbeanz.gravityapi.rotation.RotationLookup;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RedstoneSide;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Dust on a wall or ceiling spreads power and signals along its own plane. */
@Mixin(RedStoneWireBlock.class)
public abstract class RotationWireMixin {
    // Output sides: the wrapped direction is local, so the connections must be too.
    @WrapOperation(method = "getSignal", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/RedStoneWireBlock;getConnectionState(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState gravityapi$localConnections(RedStoneWireBlock wire, BlockGetter level, BlockState state, BlockPos pos, Operation<BlockState> original) {
        CubeRotation r = level instanceof LevelReader reader ? RotationLookup.get(level, pos) : null;
        if (r == null) return original.call(wire, level, state, pos);
        return original.call(wire, new LocalNeighbourView((LevelReader) level, pos.immutable(), r).proxy(), state, pos);
    }

    @WrapMethod(method = "getConnectingSide(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;Z)Lnet/minecraft/world/level/block/state/properties/RedstoneSide;")
    private RedstoneSide gravityapi$connecting(BlockGetter level, BlockPos pos, Direction direction, boolean above, Operation<RedstoneSide> original) {
        return LocalLogic.connecting(level, pos, () -> original.call(level, pos, direction, above));
    }

    @WrapMethod(method = "shouldConnectTo(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/Direction;)Z")
    private static boolean gravityapi$worldHeading(BlockState state, Direction direction, Operation<Boolean> original) {
        return original.call(state, LocalLogic.connectionDirection(direction));
    }

    @WrapOperation(method = {"calculateTargetStrength", "updateNeighborsOfNeighboringWires"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/core/BlockPos;relative(Lnet/minecraft/core/Direction;)Lnet/minecraft/core/BlockPos;"))
    private BlockPos gravityapi$side(BlockPos from, Direction direction, Operation<BlockPos> original, Level level, BlockPos pos) {
        return LocalLogic.offset(level, pos, from, direction);
    }

    @WrapOperation(method = {"calculateTargetStrength", "updateNeighborsOfNeighboringWires"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/core/BlockPos;above()Lnet/minecraft/core/BlockPos;"))
    private BlockPos gravityapi$above(BlockPos from, Operation<BlockPos> original, Level level, BlockPos pos) {
        return LocalLogic.offset(level, pos, from, Direction.UP);
    }

    @WrapOperation(method = {"calculateTargetStrength", "updateNeighborsOfNeighboringWires"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/core/BlockPos;below()Lnet/minecraft/core/BlockPos;"))
    private BlockPos gravityapi$below(BlockPos from, Operation<BlockPos> original, Level level, BlockPos pos) {
        return LocalLogic.offset(level, pos, from, Direction.DOWN);
    }
}
