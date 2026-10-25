package net.memezforbeanz.gravityapi.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import net.memezforbeanz.gravityapi.api.GravityChangerAPI;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.level.Level;

@Mixin(AbstractMinecart.class)
public abstract class AbstractMinecartMixin extends Entity {
    public AbstractMinecartMixin(EntityType<?> type, Level world) {
        super(type, world);
    }
    
    @ModifyArg(
        method = "tick",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/phys/Vec3;add(DDD)Lnet/minecraft/world/phys/Vec3;"
        ),
        index = 1
    )
    private double multiplyGravity(double x) {
        return x * GravityChangerAPI.getGravityStrength(this);
    }

    /** Cart-on-cart collisions average both carts' velocities: do it with both in world space. */
    @com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod(method = "push(Lnet/minecraft/world/entity/Entity;)V")
    private void gravityapi$pushInWorldSpace(net.minecraft.world.entity.Entity other,
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> original) {
        net.memezforbeanz.gravityapi.util.VelocityFrames.inWorldSpace(() -> {
            original.call(other);
            return null;
        }, (net.minecraft.world.entity.Entity) (Object) this, other);
    }
}
