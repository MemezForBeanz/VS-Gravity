package net.memezforbeanz.gravityapi.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.memezforbeanz.gravityapi.util.VelocityFrames;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The golem's toss lifts the victim along its own up, not world up (the victim is outside its tick). */
@Mixin(IronGolem.class)
public abstract class IronGolemMixin {
    @WrapOperation(method = "doHurtTarget", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V"))
    private void gravityapi$tossAlongVictimUp(Entity victim, Vec3 tossed, Operation<Void> original) {
        Vec3 current = victim.getDeltaMovement();
        Vec3 launch = tossed.subtract(current);
        original.call(victim, current.add(VelocityFrames.localInFieldFrame(victim, launch)));
    }
}
