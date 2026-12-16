package net.memezforbeanz.gravityapi.forge.mixin.rotation;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.memezforbeanz.gravityapi.rotation.CartFrame;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Forge moves a cart along its track here instead of in moveAlongTrack: same virtual-frame translation. */
@Mixin(AbstractMinecart.class)
public abstract class RotationMinecartForgeMixin {
    @WrapOperation(method = "moveMinecartOnRail", remap = false, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/vehicle/AbstractMinecart;getDeltaMovement()Lnet/minecraft/world/phys/Vec3;", remap = true))
    private Vec3 gravityapi$velocity(AbstractMinecart cart, Operation<Vec3> original) {
        Vec3 field = original.call(cart);
        return CartFrame.active(cart) ? CartFrame.toVirtual(cart, field) : field;
    }

    @WrapOperation(method = "moveMinecartOnRail", remap = false, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/vehicle/AbstractMinecart;move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V", remap = true))
    private void gravityapi$move(AbstractMinecart cart, MoverType type, Vec3 movement, Operation<Void> original) {
        original.call(cart, type, CartFrame.active(cart) ? CartFrame.fromVirtual(cart, movement) : movement);
    }
}
