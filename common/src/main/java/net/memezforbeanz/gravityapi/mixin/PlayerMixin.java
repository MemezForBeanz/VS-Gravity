package net.memezforbeanz.gravityapi.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.memezforbeanz.gravityapi.api.GravityChangerAPI;
import net.memezforbeanz.gravityapi.api.GravityDirection;
import net.memezforbeanz.gravityapi.capabilities.GravityFrameState;
import net.memezforbeanz.gravityapi.collision.MinecraftObstacleCollector;
import net.memezforbeanz.gravityapi.platform.PlatformHooks;
import net.memezforbeanz.gravityapi.util.RotationUtil;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

@Mixin(value = Player.class, priority = 1001)
public abstract class PlayerMixin extends LivingEntity {
    @Shadow
    @Final
    private Abilities abilities;
    
    @Shadow
    public abstract EntityDimensions getDimensions(Pose pose);
    
    @Shadow
    protected abstract boolean isStayingOnGroundSurface();
    
    @Shadow
    protected abstract boolean isAboveGround();
    
    protected PlayerMixin(EntityType<? extends LivingEntity> entityType, Level world) {
        super(entityType, world);
    }
    
    @WrapOperation(
        method = "travel",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;getLookAngle()Lnet/minecraft/world/phys/Vec3;"
        )
    )
    private Vec3 wrapOperation_travel_getRotationVector_0(Player playerEntity, Operation<Vec3> original) {
        GravityDirection gravityDirection = GravityChangerAPI.getGravityDirectionVec(playerEntity);
        if (gravityDirection.equals(GravityDirection.DOWN)) {
            return original.call(playerEntity);
        }
        
        return RotationUtil.vecWorldToPlayer(original.call(playerEntity), gravityDirection);
    }
    
    
    @WrapOperation(
        method = "travel",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/core/BlockPos;containing(DDD)Lnet/minecraft/core/BlockPos;"
        )
    )
    private BlockPos modify_move_multiply_0(double x, double y, double z, Operation<BlockPos> original) {
        Vec3 rotate = new Vec3(0.0D, 1.0D - 0.1D, 0.0D);
        rotate = RotationUtil.vecPlayerToWorld(rotate, GravityChangerAPI.getGravityDirectionVec(this));
        return original.call((double) x - rotate.x, (double) y - rotate.y + (1.0D - 0.1D), (double) z - rotate.z);
    }
    
    @Redirect(
        method = "Lnet/minecraft/world/entity/player/Player;drop(Lnet/minecraft/world/item/ItemStack;ZZ)Lnet/minecraft/world/entity/item/ItemEntity;",
        at = @At(
            value = "NEW",
            target = "(Lnet/minecraft/world/level/Level;DDDLnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/entity/item/ItemEntity;",
            ordinal = 0
        )
    )
    private ItemEntity redirect_dropItem_new_0(
        Level world, double x, double y, double z, ItemStack stack
    ) {
        GravityDirection gravityDirection = GravityChangerAPI.getGravityDirectionVec((Entity) (Object) this);
        if (gravityDirection.equals(GravityDirection.DOWN)) {
            return new ItemEntity(world, x, y, z, stack);
        }
        
        Vec3 vec3d = this.getEyePosition()
            .subtract(RotationUtil.vecPlayerToWorld(new Vec3(0.0D, 0.3D, 0.0D), gravityDirection));

        ItemEntity itemEntity = new ItemEntity(world, vec3d.x, vec3d.y, vec3d.z, stack);

        // the item entity calculates position both on client and server separately
        // if gravity is not down, the client and server will desync (the reason is not yet known)
        // don't let item change gravity for now
        
        return itemEntity;
    }
    
    @WrapOperation(
        method = "Lnet/minecraft/world/entity/player/Player;drop(Lnet/minecraft/world/item/ItemStack;ZZ)Lnet/minecraft/world/entity/item/ItemEntity;",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/entity/item/ItemEntity;setDeltaMovement(DDD)V"
        )
    )
    private void wrapOperation_dropItem_setVelocity(ItemEntity itemEntity, double x, double y, double z, Operation<Void> original) {
        GravityDirection gravityDirection = GravityChangerAPI.getGravityDirectionVec((Entity) (Object) this);
        if (gravityDirection.equals(GravityDirection.DOWN)) {
            original.call(itemEntity, x, y, z);
            return;
        }
        
        Vec3 world = RotationUtil.vecPlayerToWorld(new Vec3(x, y, z), gravityDirection);
        GravityChangerAPI.setWorldVelocity(itemEntity, world);
    }
    
    @Inject(
        method = "Lnet/minecraft/world/entity/player/Player;maybeBackOffFromEdge(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/entity/MoverType;)Lnet/minecraft/world/phys/Vec3;",
        at = @At("HEAD"),
        cancellable = true
    )
    private void inject_adjustMovementForSneaking(Vec3 movement, MoverType type, CallbackInfoReturnable<Vec3> cir) {
        Entity this_ = (Entity) (Object) this;

        if (GravityChangerAPI.useCapsuleCollision(this_)) {
            GravityFrameState state = GravityChangerAPI.getFrameState(this_);
            boolean grounded = (state != null && state.isCapsuleFrameGrounded()) || this_.onGround();
            if (!this.abilities.flying && (type == MoverType.SELF || type == MoverType.PLAYER)
                    && this.isStayingOnGroundSurface() && grounded) {
                GravityDirection gravityDirection = GravityChangerAPI.getGravityDirectionVec(this_);
                Vec3 frameUp = gravityDirection.vecPlayerToWorld(new Vec3(0.0D, 1.0D, 0.0D)).normalize();
                double probeDepth = PlatformHooks.stepHeight(this_) + 0.15D;

                // Only back off if we actually stand on something right now (world or ship)
                if (!MinecraftObstacleCollector.hasSupportBelow(this_, this_.position(), frameUp, probeDepth)) {
                    cir.setReturnValue(movement);
                    return;
                }

                Vec3 localMove = gravityDirection.vecWorldToPlayer(movement);
                double dx = localMove.x;
                double dz = localMove.z;
                double step = 0.05D;

                while (dx != 0.0D && !MinecraftObstacleCollector.hasSupportBelow(
                        this_, this_.position().add(gravityDirection.vecPlayerToWorld(new Vec3(dx, 0.0D, 0.0D))),
                        frameUp, probeDepth)) {
                    dx = Math.abs(dx) < step ? 0.0D : (dx > 0.0D ? dx - step : dx + step);
                }
                while (dz != 0.0D && !MinecraftObstacleCollector.hasSupportBelow(
                        this_, this_.position().add(gravityDirection.vecPlayerToWorld(new Vec3(0.0D, 0.0D, dz))),
                        frameUp, probeDepth)) {
                    dz = Math.abs(dz) < step ? 0.0D : (dz > 0.0D ? dz - step : dz + step);
                }
                while (dx != 0.0D && dz != 0.0D && !MinecraftObstacleCollector.hasSupportBelow(
                        this_, this_.position().add(gravityDirection.vecPlayerToWorld(new Vec3(dx, 0.0D, dz))),
                        frameUp, probeDepth)) {
                    dx = Math.abs(dx) < step ? 0.0D : (dx > 0.0D ? dx - step : dx + step);
                    dz = Math.abs(dz) < step ? 0.0D : (dz > 0.0D ? dz - step : dz + step);
                }

                cir.setReturnValue(gravityDirection.vecPlayerToWorld(new Vec3(dx, localMove.y, dz)));
            } else {
                cir.setReturnValue(movement);
            }
            return;
        }

        // Legacy fallback when capsuleCollision is disabled
        if (GravityChangerAPI.isShipGravityPhysics(this_)) {
            cir.setReturnValue(movement);
            return;
        }

        Direction gravityDirection = GravityChangerAPI.getGravityDirection(this_);
        if (gravityDirection == Direction.DOWN) {
            // Same for cardinal gravity standing on ship blocks
            if (this_.onGround() && !this_.level().noCollision(this, this.getBoundingBox().move(0.0D, -this.maxUpStep(), 0.0D))) {
                return; // world can see the ground; vanilla back-off behaves correctly
            }
            if (this_.onGround() && this.isStayingOnGroundSurface()) {
                cir.setReturnValue(movement);
            }
            return;
        }

        Vec3 playerMovement = RotationUtil.vecWorldToPlayer(movement, gravityDirection);

        if (!this.abilities.flying && (type == MoverType.SELF || type == MoverType.PLAYER) && this.isStayingOnGroundSurface() && this.isAboveGround()) {
            // onGround but the world probe sees nothing beneath (ship blocks): keep the movement
            if (this_.onGround() && this_.level().noCollision(this, this.getBoundingBox().move(RotationUtil.vecPlayerToWorld(new Vec3(0.0D, (double) (-this.maxUpStep()), 0.0D), gravityDirection)))) {
                cir.setReturnValue(movement);
                return;
            }
            double d = playerMovement.x;
            double e = playerMovement.z;
            double var7 = 0.05D;
            
            while (d != 0.0D && this_.level().noCollision(this, this.getBoundingBox().move(RotationUtil.vecPlayerToWorld(new Vec3(d, (double) (-this.maxUpStep()), 0.0D), gravityDirection)))) {
                if (d < 0.05D && d >= -0.05D) {
                    d = 0.0D;
                }
                else if (d > 0.0D) {
                    d -= 0.05D;
                }
                else {
                    d += 0.05D;
                }
            }
            
            while (e != 0.0D && this_.level().noCollision(this, this.getBoundingBox().move(RotationUtil.vecPlayerToWorld(new Vec3(0.0D, (double) (-this.maxUpStep()), e), gravityDirection)))) {
                if (e < 0.05D && e >= -0.05D) {
                    e = 0.0D;
                }
                else if (e > 0.0D) {
                    e -= 0.05D;
                }
                else {
                    e += 0.05D;
                }
            }
            
            while (d != 0.0D && e != 0.0D && this_.level().noCollision(this, this.getBoundingBox().move(RotationUtil.vecPlayerToWorld(new Vec3(d, (double) (-this.maxUpStep()), e), gravityDirection)))) {
                if (d < 0.05D && d >= -0.05D) {
                    d = 0.0D;
                }
                else if (d > 0.0D) {
                    d -= 0.05D;
                }
                else {
                    d += 0.05D;
                }
                
                if (e < 0.05D && e >= -0.05D) {
                    e = 0.0D;
                }
                else if (e > 0.0D) {
                    e -= 0.05D;
                }
                else {
                    e += 0.05D;
                }
            }
            
            cir.setReturnValue(RotationUtil.vecPlayerToWorld(new Vec3(d, playerMovement.y, e), gravityDirection));
        }
        else {
            cir.setReturnValue(movement);
        }
    }
    
    @WrapOperation(
        method = "isAboveGround",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/phys/AABB;move(DDD)Lnet/minecraft/world/phys/AABB;"
        )
    )
    private AABB wrapOperation_method_30263_offset_0(AABB box, double x, double y, double z, Operation<AABB> original) {
        GravityDirection gravityDirection = GravityChangerAPI.getGravityDirectionVec((Entity) (Object) this);
        if (gravityDirection.equals(GravityDirection.DOWN)) {
            return original.call(box, x, y, z);
        }
        
        Vec3 world = RotationUtil.vecPlayerToWorld(new Vec3(x, y, z), gravityDirection);
        return original.call(box, world.x, world.y, world.z);
    }
    
    @WrapOperation(
        method = "attack",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;getYRot()F",
            ordinal = 0
        )
    )
    private float wrapOperation_attack_getYaw_0(Player attacker, Operation<Float> original, Entity target) {
        GravityDirection targetGravityDirection = GravityChangerAPI.getGravityDirectionVec(target);
        GravityDirection attackerGravityDirection = GravityChangerAPI.getGravityDirectionVec(attacker);
        if (targetGravityDirection.equals(attackerGravityDirection)) {
            return original.call(attacker);
        }
        
        // Use nearest cardinal direction for rotation transformation (Vec2 operations)
        Direction targetNearest = targetGravityDirection.getNearestDirection();
        Direction attackerNearest = attackerGravityDirection.getNearestDirection();
        return RotationUtil.rotWorldToPlayer(RotationUtil.rotPlayerToWorld(original.call(attacker), attacker.getXRot(), attackerNearest), targetNearest).x;
    }
    
    @WrapOperation(
        method = "attack",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;getYRot()F",
            ordinal = 1
        )
    )
    private float wrapOperation_attack_getYaw_1(Player attacker, Operation<Float> original, Entity target) {
        GravityDirection targetGravityDirection = GravityChangerAPI.getGravityDirectionVec(target);
        GravityDirection attackerGravityDirection = GravityChangerAPI.getGravityDirectionVec(attacker);
        if (targetGravityDirection.equals(attackerGravityDirection)) {
            return original.call(attacker);
        }
        
        // Use nearest cardinal direction for rotation transformation (Vec2 operations)
        Direction targetNearest = targetGravityDirection.getNearestDirection();
        Direction attackerNearest = attackerGravityDirection.getNearestDirection();
        return RotationUtil.rotWorldToPlayer(RotationUtil.rotPlayerToWorld(original.call(attacker), attacker.getXRot(), attackerNearest), targetNearest).x;
    }

    /** The non-living target's push is built in its gravity plane (yaw above); push takes the field's frame. */
    @WrapOperation(
        method = "attack",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;push(DDD)V"
        )
    )
    private void wrapOperation_attack_push(Entity target, double x, double y, double z, Operation<Void> original) {
        Vec3 push = net.memezforbeanz.gravityapi.util.VelocityFrames.localInFieldFrame(target, new Vec3(x, y, z));
        original.call(target, push.x, push.y, push.z);
    }
    
    @WrapOperation(
        method = "attack",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;getYRot()F",
            ordinal = 2
        )
    )
    private float wrapOperation_attack_getYaw_2(Player attacker, Operation<Float> original) {
        GravityDirection gravityDirection = GravityChangerAPI.getGravityDirectionVec(attacker);
        if (gravityDirection.equals(GravityDirection.DOWN)) {
            return original.call(attacker);
        }
        
        return RotationUtil.rotPlayerToWorld(original.call(attacker), attacker.getXRot(), gravityDirection.getNearestDirection()).x;
    }
    
    @WrapOperation(
        method = "attack",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;getYRot()F",
            ordinal = 3
        )
    )
    private float wrapOperation_attack_getYaw_3(Player attacker, Operation<Float> original) {
        GravityDirection gravityDirection = GravityChangerAPI.getGravityDirectionVec(attacker);
        if (gravityDirection.equals(GravityDirection.DOWN)) {
            return original.call(attacker);
        }
        
        return RotationUtil.rotPlayerToWorld(original.call(attacker), attacker.getXRot(), gravityDirection.getNearestDirection()).x;
    }
    
    @WrapOperation(
        method = "addParticlesAroundSelf",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"
        )
    )
    private void modify_addDeathParticless_addParticle_0(Level instance, ParticleOptions particle, double x, double y, double z, double dx, double dy, double dz, Operation<Void> original) {
        GravityDirection gravityDirection = GravityChangerAPI.getGravityDirectionVec((Entity) (Object) this);

        if (gravityDirection.equals(GravityDirection.DOWN)) {
            original.call(instance, particle, x, y, z, dx, dy, dz);
        }
        else {
            Vec3 vec3d = this.position().subtract(RotationUtil.vecPlayerToWorld(this.position().subtract(x, y, z), gravityDirection));
            original.call(instance, particle, vec3d.x, vec3d.y, vec3d.z, dx, dy, dz);
        }
    }
    
    @WrapOperation(
        method = "aiStep",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/phys/AABB;inflate(DDD)Lnet/minecraft/world/phys/AABB;"
        )
    )
    private AABB modify_tickMovement_expand_0(AABB instance, double x, double y, double z, Operation<AABB> original) {
        GravityDirection gravityDirection = GravityChangerAPI.getGravityDirectionVec((Entity) (Object) this);
        if (gravityDirection.equals(GravityDirection.DOWN)) return original.call(instance, x, y, z);

        Direction nearestDir = gravityDirection.getNearestDirection();
        Vec3 vec3d = RotationUtil.maskPlayerToWorld(x, y, z, nearestDir);
        return original.call(instance, vec3d.x, vec3d.y, vec3d.z);
    }
}
