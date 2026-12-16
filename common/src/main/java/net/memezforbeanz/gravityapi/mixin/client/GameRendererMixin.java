package net.memezforbeanz.gravityapi.mixin.client;

import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.memezforbeanz.gravityapi.RotationAnimation;
import net.memezforbeanz.gravityapi.api.GravityChangerAPI;
import net.memezforbeanz.gravityapi.api.GravityDirection;
import net.memezforbeanz.gravityapi.client.GravityCameraState;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.entity.Entity;

/**
 * Rotates the view into the camera entity's gravity frame. Injects into renderLevel instead of replacing it,
 * so the loader's camera/render-stage events and other mods' hooks there (shaders, renderers) still run.
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
	@Shadow
	@Final
	private Camera mainCamera;

	@Shadow
	@Final
	Minecraft minecraft;

	/** This frame's gravity rotation, or null while vanilla's camera is left alone. */
	@Unique
	private Quaternionf gravityapi$rotation;

    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void gravityapi$prepare(float partialTick, long finishNanos, PoseStack viewStack, CallbackInfo ci) {
        gravityapi$rotation = null;
        gravityapi$heartbeat();
        if (this.minecraft.player != null && this.minecraft.player.getVehicle() instanceof net.minecraft.world.entity.vehicle.AbstractMinecart
                && net.memezforbeanz.gravityapi.compat.vs2.VS2Integration.isVS2Loaded()) {
            net.memezforbeanz.gravityapi.compat.vs2.VS2RenderSeat.place(this.minecraft.player, partialTick);
        }
        Entity focusedEntity = this.mainCamera.getEntity();
        if (focusedEntity == null) return;
        GravityDirection gravityDirection = GravityChangerAPI.getGravityDirectionVec(focusedEntity);
        RotationAnimation animation = GravityChangerAPI.getRotationAnimation(focusedEntity);

        // Only override vanilla when gravity is not down (either cardinal or arbitrary)
        // A field free fall's visual tilt counts too: it starts from normal (DOWN) gravity
        var gravity = GravityChangerAPI.getGravityComponentEarly(focusedEntity);
        // A minecart rider's frame carries its own twist, even when its down is world down
        boolean hasNonDownGravity = !gravityDirection.equals(GravityDirection.DOWN)
                || GravityChangerAPI.getVisualTilt(focusedEntity, partialTick) != null
                || (gravity != null && gravity.riderCameraRotation(partialTick) != null);
        boolean hasAnimation = animation != null && animation.isInAnimation();

        if (!hasNonDownGravity && !hasAnimation && !GravityCameraState.hasCachedRotation()) {
            // Back to normal gravity and the camera has eased to identity: hand back to vanilla
            return;
        }

        long timeMs = focusedEntity.level().getGameTime() * 50 + (long) (partialTick * 50);
        gravityapi$rotation = GravityCameraState.getSmoothedGravityRotation(focusedEntity, timeMs);

        if (hasAnimation) {
            // make sure that frustum culling updates when running rotation animation
            Minecraft.getInstance().levelRenderer.needsUpdate();
        }
    }

    // Under gravity the view bob is applied to the view matrix in the gravity frame (below), not to the projection
    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;bobHurt(Lcom/mojang/blaze3d/vertex/PoseStack;F)V"))
    private void gravityapi$bobHurt(GameRenderer renderer, PoseStack stack, float partialTick, Operation<Void> original) {
        if (gravityapi$rotation == null) original.call(renderer, stack, partialTick);
    }

    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;bobView(Lcom/mojang/blaze3d/vertex/PoseStack;F)V"))
    private void gravityapi$bobView(GameRenderer renderer, PoseStack stack, float partialTick, Operation<Void> original) {
        if (gravityapi$rotation == null) original.call(renderer, stack, partialTick);
    }

    /** After the camera's pitch/yaw (and the loader's roll), before the inverse view rotation and frustum are taken from it. */
    @Inject(method = "renderLevel", at = @At(value = "NEW", target = "org/joml/Matrix3f", ordinal = 0))
    private void gravityapi$rotateView(float partialTick, long finishNanos, PoseStack viewStack, CallbackInfo ci) {
        if (gravityapi$rotation == null) return;
        this.bobHurt(viewStack, partialTick);
        if (this.minecraft.options.bobView().get()) {
            this.bobView(viewStack, partialTick);
        }
        viewStack.mulPose(gravityapi$rotation);
    }

	/** TEMPORARY: wall-clock rider heartbeat, independent of entity ticking (the frozen-rider report). */
	@Unique private static long gravityapi$lastBeat;
	@Unique
	private void gravityapi$heartbeat() {
		long now = System.currentTimeMillis();
		if (now - gravityapi$lastBeat < 2000 || this.minecraft.player == null) return;
		gravityapi$lastBeat = now;
		var player = this.minecraft.player;
		Entity vehicle = player.getVehicle();
		if (vehicle == null) return;
		org.slf4j.LoggerFactory.getLogger("VSG-heartbeat").info(
				"[VSG-heartbeat] paused={} playerTicks={} vehicle=#{} vehicleTicks={} vehicleRemoved={} vehicleHasPlayer={} vehiclePos={} gravity={}",
				this.minecraft.isPaused(), player.tickCount, vehicle.getId(), vehicle.tickCount, vehicle.isRemoved(),
				vehicle.hasPassenger(player), vehicle.position(), GravityChangerAPI.getGravityDirectionVec(player));
	}

	@Shadow
	private void bobHurt(PoseStack p_109118_, float p_109119_) {

	}

	@Shadow
	private void bobView(PoseStack p_109139_, float p_109140_) {

	}
}
