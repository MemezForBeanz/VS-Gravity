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
    
    /** Minecarts replace Entity.tick without calling it, which is where the gravity capability ticks. */
    @org.spongepowered.asm.mixin.injection.Inject(method = "tick", at = @At("HEAD"))
    private void gravityapi$tickGravity(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        var gravity = GravityChangerAPI.getGravityComponentEarly(this);
        if (gravity != null) gravity.tick();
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

    /**
     * A cart in a VS2 shipyard pushed by a world-space entity (a player walking into it): vanilla subtracts positions in
     * two different spaces. The pusher's position is brought into the ship grid, and the push worked out in the cart's
     * own surface plane (its gravity frame), so a cart on a wall or ceiling rail can be pushed along it. Vanilla's
     * non-cart branch otherwise.
     */
    @org.spongepowered.asm.mixin.Unique
    private boolean gravityapi$pushAcrossShipyard(net.minecraft.world.entity.Entity other) {
        if (level().isClientSide || other instanceof net.minecraft.world.entity.vehicle.AbstractMinecart || noPhysics || other.noPhysics
                || hasPassenger(other)) return false;
        net.minecraft.core.BlockPos at = blockPosition();
        if (net.memezforbeanz.gravityapi.compat.vs2.VS2Helper.getShipAtBlock(level(), at) == null
                || net.memezforbeanz.gravityapi.compat.vs2.VS2Helper.getShipAtBlock(level(), other.blockPosition()) != null) return false;
        net.minecraft.world.phys.Vec3 grid = net.memezforbeanz.gravityapi.compat.vs2.VS2Helper.worldToShipPosition(level(), at, other.position());
        if (grid == null) return false;
        net.minecraft.world.phys.Vec3 local = net.memezforbeanz.gravityapi.util.VelocityFrames.toLocal(this, grid.subtract(position()));
        double d0 = local.x, d1 = local.z, d2 = d0 * d0 + d1 * d1;
        if (d2 >= 1.0E-4F) {
            d2 = Math.sqrt(d2);
            double d3 = Math.min(1.0, 1.0 / d2);
            d0 = d0 / d2 * d3 * 0.1F * 0.5;
            d1 = d1 / d2 * d3 * 0.1F * 0.5;
            net.minecraft.world.phys.Vec3 cartPush = net.memezforbeanz.gravityapi.util.VelocityFrames.toWorld(this, new net.minecraft.world.phys.Vec3(-d0, 0, -d1));
            net.memezforbeanz.gravityapi.util.VelocityFrames.setWorldVelocity(this,
                    net.memezforbeanz.gravityapi.util.VelocityFrames.worldVelocity(this).add(cartPush));
            this.hasImpulse = true;
            net.minecraft.world.phys.Vec3 back = net.memezforbeanz.gravityapi.compat.vs2.VS2Helper.shipToWorldDirectionFromBlock(level(), at,
                    net.memezforbeanz.gravityapi.util.VelocityFrames.toWorld(this, new net.minecraft.world.phys.Vec3(d0 / 4.0, 0, d1 / 4.0)));
            if (back != null && !other.isVehicle()) {
                net.memezforbeanz.gravityapi.util.VelocityFrames.setWorldVelocity(other,
                        net.memezforbeanz.gravityapi.util.VelocityFrames.worldVelocity(other).add(back));
                other.hasImpulse = true;
            }
        }
        return true;
    }

    /** Cart-on-cart collisions average both carts' velocities: do it with both in world space. */
    @com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod(method = "push(Lnet/minecraft/world/entity/Entity;)V")
    private void gravityapi$pushInWorldSpace(net.minecraft.world.entity.Entity other,
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> original) {
        if (gravityapi$pushAcrossShipyard(other)) return;
        net.memezforbeanz.gravityapi.util.VelocityFrames.inWorldSpace(() -> {
            original.call(other);
            return null;
        }, (net.minecraft.world.entity.Entity) (Object) this, other);
    }
}
