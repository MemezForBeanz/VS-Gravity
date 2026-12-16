package net.memezforbeanz.gravityapi.mixin.client.scope;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.memezforbeanz.gravityapi.util.VelocityFrames;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** An entity's whole tick (subclass bodies included, not just Entity#tick) runs in a local scope. */
@Mixin(ClientLevel.class)
public abstract class ClientLevelTickScopeMixin {
    @WrapOperation(method = "tickNonPassenger", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;tick()V"))
    private void gravityapi$tickScope(Entity entity, Operation<Void> original) {
        VelocityFrames.enter(entity);
        try {
            original.call(entity);
        } finally {
            VelocityFrames.exit(entity);
        }
    }

    @WrapOperation(method = "tickPassenger", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;rideTick()V"))
    private void gravityapi$rideTickScope(Entity passenger, Operation<Void> original) {
        VelocityFrames.enter(passenger);
        try {
            original.call(passenger);
        } finally {
            VelocityFrames.exit(passenger);
        }
    }
}
