package net.memezforbeanz.gravityapi.mixin;


import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import net.memezforbeanz.gravityapi.api.GravityChangerAPI;
import net.memezforbeanz.gravityapi.util.RotationUtil;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

@Mixin(FireworkRocketEntity.class)
public abstract class FireworkRocketMixin extends Entity {
    
    @Shadow
    private @Nullable LivingEntity attachedToEntity;
    
    
    public FireworkRocketMixin(EntityType<?> type, Level world) {
        super(type, world);
    }
    
    @ModifyVariable(
        method = "Lnet/minecraft/world/entity/projectile/FireworkRocketEntity;tick()V",
        at = @At(
            value = "STORE"
        )
        , ordinal = 0
    )
    public Vec3 tick(Vec3 value) {
        if (attachedToEntity != null) {
            // The boost mixes this world look with the entity's velocity: same frame as the field
            value = net.memezforbeanz.gravityapi.util.VelocityFrames.inFieldFrame(attachedToEntity, value);
        }
        return value;
    }

    /** Riding the attached entity's motion: copy it through world space, the two fields can be in different frames. */
    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(
        method = "tick",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/projectile/FireworkRocketEntity;setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V", ordinal = 0)
    )
    private void gravityapi$copyAttachedVelocity(FireworkRocketEntity rocket, Vec3 attachedField,
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> original) {
        Vec3 world = attachedToEntity != null
            ? net.memezforbeanz.gravityapi.util.VelocityFrames.fromFieldFrame(attachedToEntity, attachedField) : attachedField;
        original.call(rocket, net.memezforbeanz.gravityapi.util.VelocityFrames.inFieldFrame(rocket, world));
    }

    /** The hit query traces the velocity as a world displacement. */
    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(
        method = "tick",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/projectile/ProjectileUtil;getHitResultOnMoveVector(Lnet/minecraft/world/entity/Entity;Ljava/util/function/Predicate;)Lnet/minecraft/world/phys/HitResult;")
    )
    private net.minecraft.world.phys.HitResult gravityapi$hitQueryInWorldSpace(Entity rocket,
            java.util.function.Predicate<Entity> canHit,
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<net.minecraft.world.phys.HitResult> original) {
        return net.memezforbeanz.gravityapi.util.VelocityFrames.inWorldSpace(() -> original.call(rocket, canHit), rocket);
    }
}
