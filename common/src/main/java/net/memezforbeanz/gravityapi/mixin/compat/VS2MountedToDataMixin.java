package net.memezforbeanz.gravityapi.mixin.compat;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import org.spongepowered.asm.mixin.Mixin;
import org.valkyrienskies.mod.common.VSGameUtilsKt;
import org.valkyrienskies.mod.common.entity.ShipMountedToData;

/**
 * On the client, a minecart's rider is not "mounted to the ship" for VS2: VS2's mounted camera, eye and rider render are all built
 * along ship +Y, and fight this mod's gravity camera when the cart rides a wall, ceiling or planetoid underside. The
 * rider stays an ordinary world-space player at the seat (VS2 still places it there each tick, through the cart's
 * positionRider), with the cart's gravity (GravityCapabilityImpl#riderFrame) owning its camera, eye and aim.
 */
@Mixin(value = VSGameUtilsKt.class, remap = false)
public abstract class VS2MountedToDataMixin {
    @WrapMethod(method = "getShipMountedToData")
    private static ShipMountedToData gravityapi$minecartRiderInWorld(Entity passenger, Float partialTicks, Operation<ShipMountedToData> original) {
        // Client only: the server's uses (VS core player state, ship chunk tracking, entity tracking distance) need the
        // real mount, or the client can stop receiving the cart and its rider stops ticking with it
        return passenger.getVehicle() instanceof AbstractMinecart && passenger.level().isClientSide() ? null : original.call(passenger, partialTicks);
    }
}
