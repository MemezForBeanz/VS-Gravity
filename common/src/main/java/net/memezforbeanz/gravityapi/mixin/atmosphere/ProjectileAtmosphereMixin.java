package net.memezforbeanz.gravityapi.mixin.atmosphere;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.memezforbeanz.gravityapi.api.Atmosphere;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin({AbstractArrow.class, ThrowableProjectile.class})
public abstract class ProjectileAtmosphereMixin {
    @ModifyConstant(method = "tick", constant = @Constant(floatValue = 0.99F))
    private float gravityapi$dryInertia(float value) {
        return Atmosphere.dryAirborne((Entity) (Object) this) ? 1 : value;
    }
}
