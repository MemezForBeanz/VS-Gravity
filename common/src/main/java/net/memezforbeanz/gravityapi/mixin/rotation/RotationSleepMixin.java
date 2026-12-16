package net.memezforbeanz.gravityapi.mixin.rotation;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.memezforbeanz.gravityapi.placement.CubeRotation;
import net.memezforbeanz.gravityapi.rotation.LocalLogic;
import net.memezforbeanz.gravityapi.rotation.RotationLookup;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;

/** Lying in a rotated bed: on its mattress, along its rotated heading. */
@Mixin(LivingEntity.class)
public abstract class RotationSleepMixin {
    @WrapMethod(method = "setPosToBed")
    private void gravityapi$lieDown(BlockPos pos, Operation<Void> original) {
        Entity self = (Entity) (Object) this;
        CubeRotation r = RotationLookup.get(self.level(), pos);
        if (r == null) { original.call(pos); return; }
        Vec3 mattress = Vec3.atCenterOf(pos).add(r.apply(new Vec3(0, 0.6875 - 0.5, 0)));
        self.setPos(mattress.x, mattress.y, mattress.z);
    }

    /** The heading in the sleeper's own frame, which is where the renderer and camera use it. */
    @WrapMethod(method = "getBedOrientation")
    private Direction gravityapi$orientation(Operation<Direction> original) {
        LivingEntity self = (LivingEntity) (Object) this;
        BlockPos pos = self.getSleepingPos().orElse(null);
        CubeRotation r = pos == null ? null : RotationLookup.get(self.level(), pos);
        if (r == null) return original.call();
        BlockState state = self.level().getBlockState(pos);
        if (!(state.getBlock() instanceof BedBlock)) return original.call();
        Direction heading = r.apply(state.getValue(BedBlock.FACING));
        Vector3f local = LocalLogic.gridFrame(self, self.level(), pos).conjugate().transform(heading.step());
        Direction nearest = Direction.getNearest(local.x, local.y, local.z);
        return nearest.getAxis() == Direction.Axis.Y ? null : nearest;
    }
}
