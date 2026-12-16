package net.memezforbeanz.gravityapi.mixin.atmosphere;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.phys.Vec3;
import net.memezforbeanz.gravityapi.api.Atmosphere;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

@Mixin({FallingBlockEntity.class, PrimedTnt.class})
public abstract class FallingAtmosphereMixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;scale(D)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 gravityapi$dryDrag(Vec3 velocity, double factor, Operation<Vec3> original) {
        return original.call(velocity, Atmosphere.dryAirborne((Entity) (Object) this) ? 1.0 : factor);
    }
}
