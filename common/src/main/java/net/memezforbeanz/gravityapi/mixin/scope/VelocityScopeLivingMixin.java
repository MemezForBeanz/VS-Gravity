package net.memezforbeanz.gravityapi.mixin.scope;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.memezforbeanz.gravityapi.util.VelocityFrames;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Knockback halves horizontal velocity and lifts along +Y: gravity-frame maths, but it usually runs
 * from the attacker's side, outside the victim's own tick. Its direction arguments are already in the
 * victim's gravity plane (LivingEntityMixin, MobMixin, PlayerMixin).
 */
@Mixin(LivingEntity.class)
public abstract class VelocityScopeLivingMixin {
    @WrapMethod(method = "knockback")
    private void gravityapi$knockbackScope(double strength, double x, double z, Operation<Void> original) {
        Entity self = (Entity) (Object) this;
        VelocityFrames.enter(self);
        try {
            original.call(strength, x, z);
        } finally {
            VelocityFrames.exit(self);
        }
    }
}
