package net.memezforbeanz.gravityapi.mixin.atmosphere;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.Vec3;
import net.memezforbeanz.gravityapi.api.Atmosphere;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

@Mixin({ItemEntity.class, ExperienceOrb.class})
public abstract class LooseAtmosphereMixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;multiply(DDD)Lnet/minecraft/world/phys/Vec3;", ordinal = 0))
    private Vec3 gravityapi$dryDrag(Vec3 velocity, double x, double y, double z, Operation<Vec3> original) {
        return Atmosphere.dryAirborne((Entity) (Object) this) ? original.call(velocity, 1.0, 1.0, 1.0) : original.call(velocity, x, y, z);
    }
}
