package net.memezforbeanz.gravityapi.mixin.atmosphere;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.memezforbeanz.gravityapi.atmosphere.AtmosphereState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class AtmospherePlayerTeleportMixin {
    @Shadow public ServerPlayer player;

    // absMoveTo also handles ordinary movement packets, which must retain the tick sample.
    @Inject(method = "teleport(DDDFFLjava/util/Set;)V", at = @At("TAIL"))
    private void gravityapi$teleport(CallbackInfo ci) {
        ((AtmosphereState.Holder) player).gravityapi$atmosphere().teleport();
    }
}
