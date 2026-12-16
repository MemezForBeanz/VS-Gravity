package net.memezforbeanz.gravityapi.mixin.rotation.rail;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.memezforbeanz.gravityapi.placement.CubeRotation;
import net.memezforbeanz.gravityapi.rotation.RotationLookup;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.item.MinecartItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A cart placed on a rotated rail spawns on that rail's own surface, not at vanilla's world-up offset. */
@Mixin(MinecartItem.class)
public abstract class RotationMinecartItemMixin {
    @WrapOperation(method = "useOn", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/vehicle/AbstractMinecart;createMinecart(Lnet/minecraft/world/level/Level;DDDLnet/minecraft/world/entity/vehicle/AbstractMinecart$Type;)Lnet/minecraft/world/entity/vehicle/AbstractMinecart;"))
    private AbstractMinecart gravityapi$onRailSurface(Level level, double x, double y, double z, AbstractMinecart.Type type,
                                                      Operation<AbstractMinecart> original, UseOnContext context) {
        BlockPos rail = context.getClickedPos();
        CubeRotation r = RotationLookup.get(level, rail);
        if (r == null) return original.call(level, x, y, z, type);
        Vec3 centre = Vec3.atCenterOf(rail);
        Vec3 spawn = centre.add(r.apply(new Vec3(x, y, z).subtract(centre)));
        AbstractMinecart cart = original.call(level, spawn.x, spawn.y, spawn.z, type);
        // Into the rail's gravity before it enters the world: one tick of the old gravity puts its body into the support
        net.memezforbeanz.gravityapi.api.GravityChangerAPI.getGravityComponent(cart).applyRailGravity(r.apply(net.minecraft.core.Direction.DOWN));
        net.memezforbeanz.gravityapi.api.GravityChangerAPI.settleGravityNow(cart);
        cart.setPos(spawn.x, spawn.y, spawn.z);
        return cart;
    }
}
