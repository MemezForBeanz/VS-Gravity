package net.memezforbeanz.gravityapi.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityTickList;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The client ticks a passenger only through its vehicle, and a vehicle only while its section is ticking. A minecart
 * riding round the outside of a VS2 planetoid crosses into shipyard chunks the client never marks ticking; the server
 * keeps it running, but on the client the cart, and so the local player in it, stopped (frozen in place, unable to
 * move or dismount). The local player's own vehicle is always ticked.
 */
@Mixin(ClientLevel.class)
public abstract class ClientLevelRiderTickMixin {
    @Shadow @Final EntityTickList tickingEntities;

    @Shadow public abstract void tickNonPassenger(Entity entity);

    @Inject(method = "tickEntities", at = @At("TAIL"))
    private void gravityapi$tickLocalVehicle(CallbackInfo ci) {
        var player = Minecraft.getInstance().player;
        if (player == null || player.level() != (Object) this || !player.isPassenger()) return;
        Entity vehicle = player.getRootVehicle();
        if (vehicle == player || vehicle.isRemoved() || tickingEntities.contains(vehicle)) return;
        ((Level) (Object) this).guardEntityTick(this::tickNonPassenger, vehicle);
    }
}
