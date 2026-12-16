package net.memezforbeanz.gravityapi.mixin.client.rotation;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.memezforbeanz.gravityapi.api.GravityChangerAPI;
import net.minecraft.client.renderer.entity.MinecartRenderer;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.phys.Vec3;
import net.memezforbeanz.gravityapi.rotation.CartFrame;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The renderer re-snaps the model onto the track with world-up path maths, applied after the gravity rotation.
 * A cart under other gravity is already on its track (the server places it there), so render it where it is.
 */
@Mixin(MinecartRenderer.class)
public abstract class RotationMinecartRenderMixin {
    @WrapOperation(method = "render(Lnet/minecraft/world/entity/vehicle/AbstractMinecart;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/vehicle/AbstractMinecart;getPos(DDD)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 gravityapi$onTrack(AbstractMinecart cart, double x, double y, double z, Operation<Vec3> original) {
        // On a rotated rail the renderer runs in the rail's plane (EntityRenderDispatcherMixin): vanilla path maths apply
        if (CartFrame.active(cart)) return original.call(cart, x, y, z);
        return GravityChangerAPI.getGravityDirection(cart) == Direction.DOWN ? original.call(cart, x, y, z) : null;
    }

    private static final String RENDER = "render(Lnet/minecraft/world/entity/vehicle/AbstractMinecart;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V";

    @WrapOperation(method = RENDER, at = @At(value = "FIELD", opcode = Opcodes.GETFIELD, target = "Lnet/minecraft/world/entity/vehicle/AbstractMinecart;xOld:D"))
    private double gravityapi$xOld(AbstractMinecart cart, Operation<Double> original) {
        return CartFrame.active(cart) ? CartFrame.virtualPoint(cart, cart.xOld, cart.yOld, cart.zOld).x : original.call(cart);
    }

    @WrapOperation(method = RENDER, at = @At(value = "FIELD", opcode = Opcodes.GETFIELD, target = "Lnet/minecraft/world/entity/vehicle/AbstractMinecart;yOld:D"))
    private double gravityapi$yOld(AbstractMinecart cart, Operation<Double> original) {
        return CartFrame.active(cart) ? CartFrame.virtualPoint(cart, cart.xOld, cart.yOld, cart.zOld).y : original.call(cart);
    }

    @WrapOperation(method = RENDER, at = @At(value = "FIELD", opcode = Opcodes.GETFIELD, target = "Lnet/minecraft/world/entity/vehicle/AbstractMinecart;zOld:D"))
    private double gravityapi$zOld(AbstractMinecart cart, Operation<Double> original) {
        return CartFrame.active(cart) ? CartFrame.virtualPoint(cart, cart.xOld, cart.yOld, cart.zOld).z : original.call(cart);
    }

    @WrapOperation(method = RENDER, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/vehicle/AbstractMinecart;getX()D"))
    private double gravityapi$x(AbstractMinecart cart, Operation<Double> original) {
        return CartFrame.active(cart) ? CartFrame.virtualPosition(cart).x : original.call(cart);
    }

    @WrapOperation(method = RENDER, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/vehicle/AbstractMinecart;getY()D"))
    private double gravityapi$y(AbstractMinecart cart, Operation<Double> original) {
        return CartFrame.active(cart) ? CartFrame.virtualPosition(cart).y : original.call(cart);
    }

    @WrapOperation(method = RENDER, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/vehicle/AbstractMinecart;getZ()D"))
    private double gravityapi$z(AbstractMinecart cart, Operation<Double> original) {
        return CartFrame.active(cart) ? CartFrame.virtualPosition(cart).z : original.call(cart);
    }
}
