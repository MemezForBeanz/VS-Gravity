package net.memezforbeanz.gravityapi.mixin.client;

import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Final;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.memezforbeanz.gravityapi.EntityTags;
import net.memezforbeanz.gravityapi.RotationAnimation;
import net.memezforbeanz.gravityapi.api.GravityChangerAPI;
import net.memezforbeanz.gravityapi.api.GravityDirection;
import net.memezforbeanz.gravityapi.util.RotationUtil;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {
    @Shadow
    @Final
    private static RenderType SHADOW_RENDER_TYPE;
    
    @Shadow
    private boolean shouldRenderShadow;
    
    @Shadow
    private static void shadowVertex(PoseStack.Pose entry, VertexConsumer vertices, float alpha, float x, float y, float z, float u, float v) {}
    
    /**
     * The gravity rotation, pushed and popped around the entity renderer's own call. VS2 renders ship-space
     * entities (minecarts on ships) by popping the pose vanilla pushed just before this call and re-translating
     * from the camera; a pose of ours pushed earlier would be the one it pops, leaving vanilla's camera-relative
     * shipyard translation under its world one (the entity drawn far away). Wrapping the call runs after VS2's
     * transform, so ship-space entities turn within the ship.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    @WrapOperation(
        method = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;render(Lnet/minecraft/world/entity/Entity;DDDFFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;render(Lnet/minecraft/world/entity/Entity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"
        )
    )
    private void gravityapi$renderInGravityFrame(net.minecraft.client.renderer.entity.EntityRenderer renderer, Entity entity, float yaw, float tickDelta,
                                                 PoseStack matrices, MultiBufferSource vertexConsumers, int light, Operation<Void> original) {
        // shouldRenderShadow is false for inventory-screen previews, which stay unrotated
        if (entity instanceof Projectile || entity instanceof ExperienceOrb || !EntityTags.allowGravityTransformationInRendering(entity)
                || !this.shouldRenderShadow) {
            original.call(renderer, entity, yaw, tickDelta, matrices, vertexConsumers, light);
            return;
        }
        if (entity instanceof net.minecraft.world.entity.vehicle.AbstractMinecart cart) {
            // A cart on a wall, ceiling or underside rail looks like the rail, never like its gravity: vanilla's
            // renderer runs in the rail's plane (facing, slope tilt and track snap exactly as vanilla) and the
            // result is turned onto the rail.
            BlockPos[] rail = new BlockPos[1];
            net.memezforbeanz.gravityapi.placement.CubeRotation r = net.memezforbeanz.gravityapi.rotation.CartFrame.railRotation(cart, rail);
            if (r == null && rail[0] != null) {
                // An ordinary rail in its grid: plain vanilla, no gravity rotation (or its animation) on the model
                original.call(renderer, entity, yaw, tickDelta, matrices, vertexConsumers, light);
                return;
            }
            if (r != null) {
                matrices.pushPose();
                try {
                    matrices.mulPose(r.quaternion());
                    net.memezforbeanz.gravityapi.rotation.CartFrame.run(cart, rail[0], r, cart.level().getBlockState(rail[0]),
                            () -> original.call(renderer, entity, yaw, tickDelta, matrices, vertexConsumers, light));
                } finally {
                    matrices.popPose();
                }
                return;
            }
        }
        GravityDirection gravityDirection = GravityChangerAPI.getGravityDirectionVec(entity);
        RotationAnimation animation = GravityChangerAPI.getRotationAnimation(entity);
        Entity vehicle = entity.getVehicle();
        Quaternionf riderBody = null;
        if (vehicle instanceof net.minecraft.world.entity.vehicle.AbstractMinecart
                && net.memezforbeanz.gravityapi.compat.vs2.VS2Integration.isVS2Loaded()) {
            // The rider's body turns with the same smooth riding frame as its camera (not the cart's gravity, which
            // switches in one step at a rail change). VS2 already turns a ship-space vehicle's rider by the ship's
            // rotation, so that is taken back out of the world-space frame.
            var gravity = GravityChangerAPI.getGravityComponentEarly(entity);
            Quaternionf riding = gravity == null ? null : gravity.riderCameraRotation(tickDelta);
            Quaternionf ship = net.memezforbeanz.gravityapi.compat.vs2.VS2RenderSeat.renderRotation(vehicle);
            if (riding != null) {
                riderBody = (ship != null ? riding.mul(ship) : riding).conjugate();
            } else if (ship != null) {
                gravityDirection = GravityChangerAPI.getGravityDirectionVec(vehicle);
                animation = null;
            }
        }
        if (entity instanceof net.minecraft.world.entity.vehicle.AbstractMinecart && net.memezforbeanz.gravityapi.util.CartDebug.due(entity)) {
            net.memezforbeanz.gravityapi.util.CartDebug.log(entity, "render", "gravity={} cardinal={} animation={}", gravityDirection,
                    GravityChangerAPI.getGravityDirection(entity), GravityChangerAPI.getRotationAnimation(entity) != null);
        }
        matrices.pushPose();
        try {
            if (riderBody != null) {
                matrices.mulPose(riderBody);
            } else if (animation == null) {
                // No animation, use direct quaternion from gravity direction
                if (!gravityDirection.equals(GravityDirection.DOWN)) {
                    matrices.mulPose(new Quaternionf(gravityDirection.getWorldToPlayerRotation()).conjugate());
                }
            } else {
                long timeMs = entity.level().getGameTime() * 50 + (long) (tickDelta * 50);
                // Always route through the animation so non-cardinal (ship) gravity keeps the
                // smooth interpolated rotation instead of snapping to the raw target quaternion
                matrices.mulPose(new Quaternionf(animation.getCurrentGravityRotation(gravityDirection, timeMs)).conjugate());
            }
            // Field free fall's visual tilt (a player-frame rotation, so inside the gravity one)
            Quaternionf tilt = GravityChangerAPI.getVisualTilt(entity, tickDelta);
            if (tilt != null) {
                // About the body's centre, not the feet
                float halfHeight = entity.getBbHeight() / 2;
                matrices.translate(0, halfHeight, 0);
                matrices.mulPose(tilt);
                matrices.translate(0, -halfHeight, 0);
            }
            original.call(renderer, entity, yaw, tickDelta, matrices, vertexConsumers, light);
        } finally {
            matrices.popPose();
        }
    }

    @Inject(
        method = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;render(Lnet/minecraft/world/entity/Entity;DDDFFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
        at = @At(
            value = "INVOKE",
            target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(DDD)V",
            ordinal = 1,
            shift = At.Shift.AFTER
        )
    )
    private void inject_render_2(Entity entity, double x, double y, double z, float yaw, float tickDelta, PoseStack matrices, MultiBufferSource vertexConsumers, int light, CallbackInfo ci) {
        if (!(entity instanceof Projectile) && !(entity instanceof ExperienceOrb) && EntityTags.allowGravityTransformationInRendering(entity)) {
            GravityDirection gravityDirection = GravityChangerAPI.getGravityDirectionVec(entity);
            if (gravityDirection.equals(GravityDirection.DOWN)) return;
            if (!this.shouldRenderShadow) return;
            
            matrices.mulPose(RotationUtil.getCameraRotationQuaternion(gravityDirection));
        }
    }
    
    @Inject(
        method = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;renderShadow(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/entity/Entity;FFLnet/minecraft/world/level/LevelReader;F)V",
        at = @At("HEAD"),
        cancellable = true
    )
    private static void inject_renderShadow(PoseStack matrices, MultiBufferSource vertexConsumers, Entity entity, float opacity, float tickDelta, LevelReader world, float radius, CallbackInfo ci) {
        GravityDirection gravityDirection = GravityChangerAPI.getGravityDirectionVec(entity);
        if (gravityDirection.equals(GravityDirection.DOWN)) return;

        ci.cancel();
        
        double x = Mth.lerp(tickDelta, entity.xOld, entity.getX());
        double y = Mth.lerp(tickDelta, entity.yOld, entity.getY());
        double z = Mth.lerp(tickDelta, entity.zOld, entity.getZ());
        Vec3 minShadowPos = RotationUtil.vecPlayerToWorld(new Vec3((double) -radius, (double) -radius, (double) -radius), gravityDirection).add(x, y, z);
        Vec3 maxShadowPos = RotationUtil.vecPlayerToWorld(new Vec3((double) radius, 0.0D, (double) radius), gravityDirection).add(x, y, z);
        PoseStack.Pose entry = matrices.last();
        VertexConsumer vertexConsumer = vertexConsumers.getBuffer(SHADOW_RENDER_TYPE);
        
        for (BlockPos blockPos : BlockPos.betweenClosed(BlockPos.containing(minShadowPos), BlockPos.containing(maxShadowPos))) {
            gravitychanger$renderShadowPartPlayer(entry, vertexConsumer, world, blockPos, x, y, z, radius, opacity, gravityDirection);
        }
    }
    
    private static void gravitychanger$renderShadowPartPlayer(PoseStack.Pose entry, VertexConsumer vertices, LevelReader world, BlockPos pos, double x, double y, double z, float radius, float opacity, GravityDirection gravityDirection) {
        Direction nearestDir = gravityDirection.getNearestDirection();
        BlockPos posBelow = pos.relative(nearestDir);
        BlockState blockStateBelow = world.getBlockState(posBelow);
        if (blockStateBelow.getRenderShape() != RenderShape.INVISIBLE && world.getMaxLocalRawBrightness(pos) > 3) {
            if (blockStateBelow.isCollisionShapeFullBlock(world, posBelow)) {
                VoxelShape voxelShape = blockStateBelow.getShape(world, posBelow);
                if (!voxelShape.isEmpty()) {
                    Vec3 playerPos = RotationUtil.vecWorldToPlayer(new Vec3(x, y, z), gravityDirection);
                    float alpha = (float) (((double) opacity - (playerPos.y - (RotationUtil.vecWorldToPlayer(Vec3.atCenterOf(pos), gravityDirection).y - 0.5D)) / 2.0D) * 0.5D * (double) world.getLightLevelDependentMagicValue(pos));
                    if (alpha >= 0.0F) {
                        if (alpha > 1.0F) {
                            alpha = 1.0F;
                        }
                        
                        Vec3 centerPos = Vec3.atCenterOf(pos);
                        Vec3 playerCenterPos = RotationUtil.vecWorldToPlayer(centerPos, gravityDirection);
                        
                        Vec3 playerRelNN = playerCenterPos.add(-0.5D, -0.5D, -0.5D).subtract(playerPos);
                        Vec3 playerRelPP = playerCenterPos.add(0.5D, -0.5D, 0.5D).subtract(playerPos);
                        
                        Vec3 relNN = RotationUtil.vecWorldToPlayer(centerPos.add(RotationUtil.vecPlayerToWorld(new Vec3(-0.5D, -0.5D, -0.5D), gravityDirection)).subtract(x, y, z), gravityDirection);
                        Vec3 relNP = RotationUtil.vecWorldToPlayer(centerPos.add(RotationUtil.vecPlayerToWorld(new Vec3(-0.5D, -0.5D, 0.5D), gravityDirection)).subtract(x, y, z), gravityDirection);
                        Vec3 relPN = RotationUtil.vecWorldToPlayer(centerPos.add(RotationUtil.vecPlayerToWorld(new Vec3(0.5D, -0.5D, -0.5D), gravityDirection)).subtract(x, y, z), gravityDirection);
                        Vec3 relPP = RotationUtil.vecWorldToPlayer(centerPos.add(RotationUtil.vecPlayerToWorld(new Vec3(0.5D, -0.5D, 0.5D), gravityDirection)).subtract(x, y, z), gravityDirection);

                        float minU = -(float) playerRelNN.x / 2.0F / radius + 0.5F;
                        float maxU = -(float) playerRelPP.x / 2.0F / radius + 0.5F;
                        float minV = -(float) playerRelNN.z / 2.0F / radius + 0.5F;
                        float maxV = -(float) playerRelPP.z / 2.0F / radius + 0.5F;
                        
                        shadowVertex(entry, vertices, alpha, (float) relNN.x, (float) relNN.y, (float) relNN.z, minU, minV);
                        shadowVertex(entry, vertices, alpha, (float) relNP.x, (float) relNP.y, (float) relNP.z, minU, maxV);
                        shadowVertex(entry, vertices, alpha, (float) relPP.x, (float) relPP.y, (float) relPP.z, maxU, maxV);
                        shadowVertex(entry, vertices, alpha, (float) relPN.x, (float) relPN.y, (float) relPN.z, maxU, minV);
                    }
                }
            }
        }
    }
    
    @ModifyVariable(
        method = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;renderHitbox(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/world/entity/Entity;F)V",
        at = @At(
            value = "INVOKE_ASSIGN",
            target = "Lnet/minecraft/world/phys/AABB;move(DDD)Lnet/minecraft/world/phys/AABB;",
            ordinal = 0
        ),
        ordinal = 0
    )
    private static AABB modify_renderHitbox_Box_0(AABB box, PoseStack matrices, VertexConsumer vertices, Entity entity, float tickDelta) {
        GravityDirection gravityDirection = GravityChangerAPI.getGravityDirectionVec(entity);
        if (gravityDirection.equals(GravityDirection.DOWN)) {
            return box;
        }
        // Under capsule collision render the true local-space entity body dimensions rather than the
        // rotated world-aligned envelope, so F3+B matches the tilted entity silhouette.
        if (GravityChangerAPI.useCapsuleCollision(entity)) {
            double hw = entity.getBbWidth() * 0.5D;
            return new AABB(-hw, 0.0D, -hw, hw, entity.getBbHeight(), hw);
        }
        if (GravityChangerAPI.isArbitraryGravity(entity)) {
            return box;
        }
        return RotationUtil.boxWorldToPlayer(box, gravityDirection);
    }
    
    @Redirect(
        method = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;renderHitbox(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/world/entity/Entity;F)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;getViewVector(F)Lnet/minecraft/world/phys/Vec3;",
            ordinal = 0
        )
    )
    private static Vec3 redirectViewVector(Entity instance, float partialTicks) {
        Vec3 viewVector = instance.getViewVector(partialTicks);
        GravityDirection gravityDirection = GravityChangerAPI.getGravityDirectionVec(instance);
        if (gravityDirection.equals(GravityDirection.DOWN)) {
            return viewVector;
        }
        return gravityDirection.vecWorldToPlayer(viewVector);
    }
}
