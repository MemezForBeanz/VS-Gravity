package net.memezforbeanz.gravityapi.mixin.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.valkyrienskies.mod.common.entity.handling.WorldEntityHandler;

/**
 * VS2 dismounts a world-space rider, every tick, whenever its shipyard vehicle's ship lookup comes back empty. On the
 * client that dismount is local only: a momentary miss (a cart jittering over the gap between differently oriented
 * rails) left the client unmounted while the server kept the player riding, so it could neither move nor get out.
 * A minecart's rider is only dismounted by the server.
 */
@Mixin(value = WorldEntityHandler.class, remap = false)
public abstract class VS2RiderDismountMixin {
    @WrapOperation(method = "positionSetFromVehicle", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;stopRiding()V", remap = true))
    private void gravityapi$serverDismountsCartRiders(Entity rider, Operation<Void> original, Entity self, Entity vehicle) {
        if (vehicle instanceof AbstractMinecart && rider.level().isClientSide()) return;
        original.call(rider);
    }
}
