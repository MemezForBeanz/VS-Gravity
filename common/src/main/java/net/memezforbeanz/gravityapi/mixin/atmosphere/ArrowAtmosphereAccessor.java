package net.memezforbeanz.gravityapi.mixin.atmosphere;

import net.minecraft.world.entity.projectile.AbstractArrow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Aiming must retain modded water inertia while matching vacuum inertia in air. */
@Mixin(AbstractArrow.class)
public interface ArrowAtmosphereAccessor {
    @Invoker("getWaterInertia")
    float gravityapi$waterInertia();
}
