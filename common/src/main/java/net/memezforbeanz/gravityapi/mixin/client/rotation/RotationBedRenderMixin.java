package net.memezforbeanz.gravityapi.mixin.client.rotation;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.memezforbeanz.gravityapi.placement.CubeRotation;
import net.memezforbeanz.gravityapi.rotation.RotationLookup;
import net.minecraft.client.renderer.blockentity.BedRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.DoubleBlockCombiner;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import java.util.function.BiPredicate;
import java.util.function.Function;

/** Shared lighting comes from the actual other half of a rotated bed. */
@Mixin(BedRenderer.class)
public abstract class RotationBedRenderMixin {
    @WrapOperation(method = "render(Lnet/minecraft/world/level/block/entity/BedBlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/DoubleBlockCombiner;combineWithNeigbour(Lnet/minecraft/world/level/block/entity/BlockEntityType;Ljava/util/function/Function;Ljava/util/function/Function;Lnet/minecraft/world/level/block/state/properties/DirectionProperty;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/core/BlockPos;Ljava/util/function/BiPredicate;)Lnet/minecraft/world/level/block/DoubleBlockCombiner$NeighborCombineResult;"))
    private <S extends net.minecraft.world.level.block.entity.BlockEntity> DoubleBlockCombiner.NeighborCombineResult<? extends S> gravityapi$partner(
            BlockEntityType<S> type, Function<BlockState, DoubleBlockCombiner.BlockType> part, Function<BlockState, Direction> connected,
            DirectionProperty facing, BlockState state, LevelAccessor level, BlockPos pos, BiPredicate<LevelAccessor, BlockPos> blocked,
            Operation<DoubleBlockCombiner.NeighborCombineResult<? extends S>> original) {
        CubeRotation r = RotationLookup.get(level, pos);
        Function<BlockState, Direction> mapped = r == null ? connected : s -> r.apply(connected.apply(s));
        return original.call(type, part, mapped, facing, state, level, pos, blocked);
    }
}
