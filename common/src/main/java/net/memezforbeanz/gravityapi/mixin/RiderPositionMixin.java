package net.memezforbeanz.gravityapi.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.memezforbeanz.gravityapi.api.GravityChangerAPI;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;

/** A minecart under other gravity seats its rider along its own up, not world up (a ceiling rail). */
@Mixin(Entity.class)
public abstract class RiderPositionMixin {
    @WrapMethod(method = "positionRider(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity$MoveFunction;)V")
    private void gravityapi$seatAlongUp(Entity passenger, Entity.MoveFunction callback, Operation<Void> original) {
        Entity self = (Entity) (Object) this;
        if (!(self instanceof net.minecraft.world.entity.vehicle.AbstractMinecart) || !self.hasPassenger(passenger)
                || GravityChangerAPI.getGravityDirection(self) == Direction.DOWN) {
            original.call(passenger, callback);
            return;
        }
        double offset = self.getPassengersRidingOffset() + passenger.getMyRidingOffset();
        Vec3 up = GravityChangerAPI.getGravityDirectionVec(self).getVector().scale(-offset);
        callback.accept(passenger, self.getX() + up.x, self.getY() + up.y, self.getZ() + up.z);
    }
}
