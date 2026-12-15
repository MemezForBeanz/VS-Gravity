package net.memezforbeanz.gravityapi.mixin.compat;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.memezforbeanz.gravityapi.api.GravityChangerAPI;
import net.memezforbeanz.gravityapi.compat.vs2.ShipCollisionDebug;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Disables VS2's world-space entity-vs-ship polygon collision whenever the capsule collider (or
 * legacy ship-gravity physics) owns collision. Our capsule already resolves exact contacts against
 * every intersecting ship's real shipyard blocks, whereas VS2 would collide our loose world-aligned
 * envelope AABB against the ship and push entities off tilted decks.
 * <p>
 * Priority 500 ensures this skip runs before VLib's cancellable HEAD injection on the same method.
 */
@Pseudo
@Mixin(targets = "org.valkyrienskies.mod.common.util.EntityShipCollisionUtils", priority = 500, remap = false)
public class VS2EntityShipCollisionUtilsMixin {

    @Inject(method = "adjustEntityMovementForShipCollisions", at = @At("HEAD"), cancellable = true, remap = false)
    private void gravityapi$skipShipCollisionForArbitraryGravity(
            Entity entity, Vec3 movement, AABB entityBoundingBox, Level world,
            CallbackInfoReturnable<Vec3> cir
    ) {
        if (entity != null && (GravityChangerAPI.useCapsuleCollision(entity)
                || GravityChangerAPI.isShipGravityPhysics(entity))) {
            if (entity instanceof Player && ShipCollisionDebug.shouldLog(entity)) {
                ShipCollisionDebug.log("[vs2skip] {} skipped VS2 ship polygon collision, movement={}",
                        entity.level().isClientSide() ? "C" : "S", movement);
            }
            cir.setReturnValue(movement);
        }
    }
}
