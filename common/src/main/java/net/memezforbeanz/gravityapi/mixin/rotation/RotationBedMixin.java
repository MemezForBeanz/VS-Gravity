package net.memezforbeanz.gravityapi.mixin.rotation;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.memezforbeanz.gravityapi.placement.CubeRotation;
import net.memezforbeanz.gravityapi.rotation.LocalLogic;
import net.memezforbeanz.gravityapi.rotation.RotationLookup;
import net.memezforbeanz.gravityapi.rotation.RotationScope;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.network.chat.Component;
import java.util.Optional;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** A rotated bed's other half lies along its rotated heading, and shares its rotation. */
@Mixin(BedBlock.class)
public abstract class RotationBedMixin {
    @WrapOperation(method = "setPlacedBy", at = @At(value = "INVOKE", target = "Lnet/minecraft/core/BlockPos;relative(Lnet/minecraft/core/Direction;)Lnet/minecraft/core/BlockPos;"))
    private BlockPos gravityapi$placedHead(BlockPos from, Direction direction, Operation<BlockPos> original, Level level, BlockPos pos) {
        return LocalLogic.offset(level, pos, from, direction);
    }

    @WrapOperation(method = "setPlacedBy", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"))
    private boolean gravityapi$writeHead(Level level, BlockPos head, BlockState state, int flags, Operation<Boolean> original, Level owner, BlockPos pos) {
        CubeRotation r = RotationLookup.get(level, pos);
        return r == null ? original.call(level, head, state, flags) : RotationScope.with(level, head, r, () -> original.call(level, head, state, flags));
    }

    @WrapOperation(method = "playerWillDestroy", at = @At(value = "INVOKE", target = "Lnet/minecraft/core/BlockPos;relative(Lnet/minecraft/core/Direction;)Lnet/minecraft/core/BlockPos;"))
    private BlockPos gravityapi$otherHalf(BlockPos from, Direction direction, Operation<BlockPos> original, Level level, BlockPos pos) {
        return LocalLogic.offset(level, pos, from, direction);
    }

    /** Pinned on entry: an exploding bed removes one half before it looks for the other. */
    @Unique private static final ThreadLocal<CubeRotation> gravityapi$useRotation = new ThreadLocal<>();

    @WrapMethod(method = "use")
    private InteractionResult gravityapi$use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit, Operation<InteractionResult> original) {
        CubeRotation r = RotationLookup.get(level, pos);
        if (r != null && !LocalLogic.upright(player, level, pos, r)) {
            // Lying down would put the sleeper across the mattress; a matching gravity is needed.
            if (!level.isClientSide) player.displayClientMessage(Component.translatable("block.gravityapi.bed.wrong_gravity"), true);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        CubeRotation previous = gravityapi$useRotation.get();
        gravityapi$useRotation.set(r);
        try { return original.call(state, level, pos, player, hand, hit); }
        finally { if (previous == null) gravityapi$useRotation.remove(); else gravityapi$useRotation.set(previous); }
    }

    @WrapOperation(method = "use", at = @At(value = "INVOKE", target = "Lnet/minecraft/core/BlockPos;relative(Lnet/minecraft/core/Direction;)Lnet/minecraft/core/BlockPos;"))
    private BlockPos gravityapi$useOtherHalf(BlockPos from, Direction direction, Operation<BlockPos> original) {
        CubeRotation r = gravityapi$useRotation.get();
        return original.call(from, r == null ? direction : r.apply(direction));
    }

    /** Wake-up and respawn: the mattress top, else beside either half, along the bed's own up and checked for room. */
    @WrapMethod(method = "findStandUpPosition")
    private static Optional<Vec3> gravityapi$standUp(EntityType<?> type, CollisionGetter level, BlockPos pos, Direction facing, float yaw, Operation<Optional<Vec3>> original) {
        CubeRotation r = RotationLookup.get(level, pos);
        // A player respawning with normal gravity stands world-up: vanilla's search is the right one.
        if (r == null || LocalLogic.respawnResetsGravity()) return original.call(type, level, pos, facing, yaw);
        if (gravityapi$room(type, level, pos, r, 0.0625, false)) return Optional.of(gravityapi$feet(pos, r, 0.0625));
        BlockPos foot = pos.relative(r.apply(facing).getOpposite());
        for (BlockPos half : new BlockPos[] {pos, foot}) {
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                Vec3 offset = r.apply(new Vec3(dx, 0, dz));
                BlockPos cell = half.offset((int) Math.round(offset.x), (int) Math.round(offset.y), (int) Math.round(offset.z));
                if (gravityapi$room(type, level, cell, r, -0.5, true)) return Optional.of(gravityapi$feet(cell, r, -0.5));
            }
        }
        // Respawn reports an unusable bed; waking falls back to the mattress top, never vanilla's world-up cell.
        return LocalLogic.respawning() ? Optional.empty() : Optional.of(gravityapi$feet(pos, r, 0.0625));
    }

    @Unique
    private static Vec3 gravityapi$feet(BlockPos cell, CubeRotation r, double height) {
        return Vec3.atCenterOf(cell).add(r.apply(new Vec3(0, height, 0)));
    }

    /** Clear standing volume in the bed's frame, with solid footing when standing beside it. */
    @Unique
    private static boolean gravityapi$room(EntityType<?> type, CollisionGetter level, BlockPos cell, CubeRotation r, double feet, boolean footing) {
        float half = type.getWidth() / 2;
        Vec3 c = Vec3.atCenterOf(cell);
        net.minecraft.world.phys.AABB local = new net.minecraft.world.phys.AABB(c.x - half, c.y + feet, c.z - half, c.x + half, c.y + feet + type.getHeight(), c.z + half);
        if (!level.noCollision(LocalLogic.box(local, cell, r))) return false;
        if (!footing) return true;
        BlockPos support = cell.relative(r.apply(Direction.DOWN));
        return level.getBlockState(support).isFaceSturdy(level, support, r.apply(Direction.UP));
    }
}
