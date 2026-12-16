package net.memezforbeanz.gravityapi.mixin.rotation;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.memezforbeanz.gravityapi.placement.CubeRotation;
import net.memezforbeanz.gravityapi.rotation.RotationLookup;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;

/** Reach and headroom for a rotated bed are measured along its own frame, not world up. */
@Mixin(ServerPlayer.class)
public abstract class RotationServerSleepMixin {
    @WrapMethod(method = "bedInRange")
    private boolean gravityapi$inRange(BlockPos head, Direction facing, Operation<Boolean> original) {
        ServerPlayer self = (ServerPlayer) (Object) this;
        CubeRotation r = RotationLookup.get(self.level(), head);
        if (r == null) return original.call(head, facing);
        BlockPos foot = head.relative(r.apply(facing).getOpposite());
        return gravityapi$reachable(self, head) || gravityapi$reachable(self, foot);
    }

    @WrapMethod(method = "bedBlocked")
    private boolean gravityapi$blocked(BlockPos head, Direction facing, Operation<Boolean> original) {
        ServerPlayer self = (ServerPlayer) (Object) this;
        Level level = self.level();
        CubeRotation r = RotationLookup.get(level, head);
        if (r == null) return original.call(head, facing);
        BlockPos above = head.relative(r.apply(Direction.UP));
        BlockPos aboveFoot = above.relative(r.apply(facing).getOpposite());
        return level.getBlockState(above).isSuffocating(level, above) || level.getBlockState(aboveFoot).isSuffocating(level, aboveFoot);
    }

    @org.spongepowered.asm.mixin.Unique
    private static boolean gravityapi$reachable(ServerPlayer player, BlockPos pos) {
        Vec3 offset = player.position().subtract(Vec3.atCenterOf(pos));
        return Math.abs(offset.x) <= 3 && Math.abs(offset.y) <= 3 && Math.abs(offset.z) <= 3;
    }
}
