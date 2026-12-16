package net.memezforbeanz.gravityapi.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.memezforbeanz.gravityapi.api.GravityChangerAPI;
import net.memezforbeanz.gravityapi.api.GravityDirection;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

@Mixin(EntityCollisionContext.class)
public abstract class EntityCollisionContextMixin {
    @Shadow
    @Final
    private Entity entity;

    @Shadow
    @Final
    private double entityBottom;

    @Redirect(
        method = "<init>(Lnet/minecraft/world/entity/Entity;)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;getY()D",
            ordinal = 0
        )
    )
    private static double redirect_init_getY_0(Entity entity) {
        GravityDirection gravityDirection = GravityChangerAPI.getGravityDirectionVec(entity);
        if (gravityDirection.equals(GravityDirection.DOWN)) {
            return entity.getY();
        }
        // Project the entity's feet position onto its own gravity-frame up axis
        Vec3 up = gravityDirection.vecPlayerToWorld(new Vec3(0.0D, 1.0D, 0.0D)).normalize();
        return entity.position().dot(up);
    }

    @Inject(
        method = "Lnet/minecraft/world/phys/shapes/EntityCollisionContext;isAbove(Lnet/minecraft/world/phys/shapes/VoxelShape;Lnet/minecraft/core/BlockPos;Z)Z",
        at = @At("HEAD"),
        cancellable = true
    )
    private void inject_isAbove(VoxelShape shape, BlockPos pos, boolean defaultValue, CallbackInfoReturnable<Boolean> cir) {
        if (this.entity == null) return;

        GravityDirection gravityDirection = GravityChangerAPI.getGravityDirectionVec(this.entity);
        if (gravityDirection.equals(GravityDirection.DOWN)) return;

        if (shape.isEmpty()) {
            cir.setReturnValue(true);
            return;
        }

        Vec3 up = gravityDirection.vecPlayerToWorld(new Vec3(0.0D, 1.0D, 0.0D)).normalize();
        AABB worldBounds = shape.bounds().move(pos).inflate(-9.999999747378752E-6D);
        // Maximum projection of the shape AABB along the entity's up vector
        double maxProj = (up.x >= 0 ? worldBounds.maxX : worldBounds.minX) * up.x
                + (up.y >= 0 ? worldBounds.maxY : worldBounds.minY) * up.y
                + (up.z >= 0 ? worldBounds.maxZ : worldBounds.minZ) * up.z;
        cir.setReturnValue(this.entityBottom > maxProj);
    }
}
