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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.level.block.DetectorRailBlock;
import net.minecraft.world.phys.AABB;
import java.util.List;
import java.util.function.Predicate;

/** Detection volume, power changes and connected-rail updates in the detector's own frame. */
@Mixin(DetectorRailBlock.class)
public abstract class RotationDetectorRailMixin {
    @WrapMethod(method = "checkPressed")
    private void gravityapi$checkPressed(Level level, BlockPos pos, BlockState state, Operation<Void> original) {
        RailFrame.run(level, pos, () -> original.call(level, pos, state));
    }

    @WrapMethod(method = "updatePowerToConnected")
    private void gravityapi$updatePower(Level level, BlockPos pos, BlockState state, boolean powered, Operation<Void> original) {
        RailFrame.run(level, pos, () -> original.call(level, pos, state, powered));
    }

    @WrapMethod(method = "getInteractingMinecartOfType")
    private <T extends AbstractMinecart> List<T> gravityapi$carts(Level level, BlockPos pos, Class<T> type, Predicate<Entity> filter, Operation<List<T>> original) {
        return RailFrame.with(level, pos, () -> original.call(level, pos, type, filter));
    }

    @WrapMethod(method = "getSearchBB")
    private AABB gravityapi$searchBox(BlockPos pos, Operation<AABB> original) {
        return RailFrame.box(original.call(pos));
    }

    @WrapOperation(method = "checkPressed", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;updateNeighborsAt(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/Block;)V"))
    private void gravityapi$notify(Level level, BlockPos pos, Block block, Operation<Void> original) {
        original.call(level, RailFrame.real(pos), block);
    }

    @WrapOperation(method = "updatePowerToConnected", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState gravityapi$read(Level level, BlockPos pos, Operation<BlockState> original) {
        BlockPos real = RailFrame.real(pos);
        return RailFrame.read(real, original.call(level, real));
    }

    @WrapOperation(method = "updatePowerToConnected", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;neighborChanged(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/Block;Lnet/minecraft/core/BlockPos;Z)V"))
    private void gravityapi$changed(Level level, BlockState state, BlockPos pos, Block block, BlockPos from, boolean moving, Operation<Void> original) {
        BlockPos real = RailFrame.real(pos);
        original.call(level, level.getBlockState(real), real, block, RailFrame.real(from), moving);
    }
}
