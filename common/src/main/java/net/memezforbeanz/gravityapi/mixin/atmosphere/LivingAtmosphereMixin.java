package net.memezforbeanz.gravityapi.mixin.atmosphere;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import net.memezforbeanz.gravityapi.util.VelocityFrames;
import net.memezforbeanz.gravityapi.api.Atmosphere;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(LivingEntity.class)
public abstract class LivingAtmosphereMixin {
    @org.spongepowered.asm.mixin.Unique
    private boolean gravityapi$vacuumTravel() {
        LivingEntity entity = (LivingEntity) (Object) this;
        return !entity.isFallFlying() && Atmosphere.dryAirborne(entity);
    }

    /** Keep the pose, but bypass all vanilla elytra lift, steering and damping.
     * Run after the travel HEAD hooks, retaining field acceleration and the resolved gravity local.
     */
    @org.spongepowered.asm.mixin.injection.Inject(method = "travel", at = @org.spongepowered.asm.mixin.injection.At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;isFallFlying()Z"), cancellable = true, require = 1, allow = 1)
    private void gravityapi$ballisticElytra(Vec3 input,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci,
            @com.llamalad7.mixinextras.sugar.Local(ordinal = 0) double gravity) {
        LivingEntity entity = (LivingEntity) (Object) this;
        if (!entity.isFallFlying() || !Atmosphere.dryAirborne(entity)) return;
        Vec3 velocity = VelocityFrames.toLocal(entity, VelocityFrames.worldVelocity(entity));
        if (!entity.isNoGravity()) velocity = velocity.add(0, -gravity, 0);
        VelocityFrames.setWorldVelocity(entity, VelocityFrames.toWorld(entity, velocity));
        entity.move(MoverType.SELF, entity.getDeltaMovement());
        ci.cancel();
    }

    // Read the damping local at its two multiplies, after movement has resolved contact. The block-friction
    // local is float ordinal 0, damping is ordinal 1 on both loaders, despite Forge's extra gravity local.
    @org.spongepowered.asm.mixin.injection.ModifyVariable(method = "travel", at = @org.spongepowered.asm.mixin.injection.At("LOAD"), ordinal = 1,
            slice = @org.spongepowered.asm.mixin.injection.Slice(from = @org.spongepowered.asm.mixin.injection.At(value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/LivingEntity;shouldDiscardFriction()Z")),
            require = 2, expect = 2, allow = 2)
    private float gravityapi$horizontalDrag(float value) { return gravityapi$vacuumTravel() ? 1 : value; }

    @ModifyConstant(method = "travel", constant = @Constant(doubleValue = 0.9800000190734863D),
            slice = @org.spongepowered.asm.mixin.injection.Slice(from = @org.spongepowered.asm.mixin.injection.At(value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/LivingEntity;handleRelativeFrictionAndCalculateMovement(Lnet/minecraft/world/phys/Vec3;F)Lnet/minecraft/world/phys/Vec3;")),
            require = 1, expect = 1, allow = 1)
    private double gravityapi$verticalDrag(double value) { return gravityapi$vacuumTravel() ? 1 : value; }

    @ModifyConstant(method = "aiStep", constant = @Constant(doubleValue = 0.003D), require = 3, expect = 3, allow = 3)
    private double gravityapi$keepSmallMomentum(double value) {
        return Atmosphere.dryAirborne((LivingEntity) (Object) this) ? 0 : value;
    }

}
