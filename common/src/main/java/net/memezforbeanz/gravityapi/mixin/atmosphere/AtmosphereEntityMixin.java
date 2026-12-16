package net.memezforbeanz.gravityapi.mixin.atmosphere;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.memezforbeanz.gravityapi.api.Atmosphere;
import net.memezforbeanz.gravityapi.api.GravityChangerAPI;
import net.memezforbeanz.gravityapi.atmosphere.AtmosphereState;
import net.memezforbeanz.gravityapi.util.VelocityFrames;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public abstract class AtmosphereEntityMixin implements AtmosphereState.Holder {
    @Unique private AtmosphereState gravityapi$air;
    @Unique private boolean gravityapi$wasAirborne;
    public AtmosphereState gravityapi$atmosphere() {
        if (gravityapi$air == null) gravityapi$air = new AtmosphereState();
        return gravityapi$air;
    }

    @Inject(method = "baseTick", at = @At("HEAD"))
    private void gravityapi$refreshAir(CallbackInfo ci) {
        Entity entity = (Entity) (Object) this;
        gravityapi$atmosphere().tick(entity);
        if (Atmosphere.isVacuum(entity) && !entity.onGround()) gravityapi$setImpactDistance();
    }

    @Inject(method = "absMoveTo(DDD)V", at = @At("TAIL"))
    private void gravityapi$teleportAir(CallbackInfo ci) {
        gravityapi$atmosphere().invalidate();
    }

    @Inject(method = "teleportTo(DDD)V", at = @At("TAIL"))
    private void gravityapi$teleportMotion(CallbackInfo ci) {
        gravityapi$atmosphere().teleport();
    }

    @Inject(method = "move", at = @At("HEAD"))
    private void gravityapi$beforeMove(net.minecraft.world.entity.MoverType type, net.minecraft.world.phys.Vec3 movement, CallbackInfo ci) {
        gravityapi$wasAirborne = !((Entity) (Object) this).onGround();
    }

    /** Replace orbit length with impact energy before landing damage consumes the distance. */
    @Inject(method = "checkFallDamage", at = @At("HEAD"))
    private void gravityapi$impactDistance(double y, boolean grounded, BlockState state, BlockPos pos, CallbackInfo ci) {
        gravityapi$setImpactDistance(grounded ? pos : null);
    }

    @Inject(method = "checkFallDamage", at = @At("TAIL"))
    private void gravityapi$airborneDistance(double y, boolean grounded, BlockState state, BlockPos pos, CallbackInfo ci) {
        if (!grounded) gravityapi$setImpactDistance();
    }

    @Unique private void gravityapi$setImpactDistance() { gravityapi$setImpactDistance(null); }

    @Unique private void gravityapi$setImpactDistance(BlockPos surface) {
        Entity entity = (Entity) (Object) this;
        if (entity.isInWater() || entity.isInLava() || !Atmosphere.isVacuum(entity)) return;
        double base = entity instanceof net.minecraft.world.entity.LivingEntity ? 0.08
                : entity instanceof net.minecraft.world.entity.ExperienceOrb ? 0.03
                : entity instanceof net.minecraft.world.entity.projectile.Projectile projectile
                    ? net.memezforbeanz.gravityapi.api.ProjectileGravity.baseGravity(projectile) : 0.04;
        double g = base * GravityChangerAPI.getGravityStrength(entity);
        Vec3 velocity = entity instanceof net.minecraft.server.level.ServerPlayer
                ? gravityapi$atmosphere().playerVelocity() : VelocityFrames.worldVelocity(entity);
        if (surface != null) velocity = velocity.subtract(net.memezforbeanz.gravityapi.compat.vs2.VS2Helper.surfaceVelocity(entity, surface));
        double down = Math.max(0, -VelocityFrames.toLocal(entity, velocity).y);
        if (entity.onGround() && !gravityapi$wasAirborne && surface == null) return;
        entity.fallDistance = net.memezforbeanz.gravityapi.atmosphere.AtmospherePhysics.impactDistance(down, g);
    }
}
