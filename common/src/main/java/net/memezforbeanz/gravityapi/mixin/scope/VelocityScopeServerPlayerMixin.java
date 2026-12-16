package net.memezforbeanz.gravityapi.mixin.scope;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.memezforbeanz.gravityapi.util.VelocityFrames;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;

/** Server players tick from their connection (doTick), not the level's entity loop. */
@Mixin(ServerPlayer.class)
public abstract class VelocityScopeServerPlayerMixin {
    @WrapMethod(method = "doTick")
    private void gravityapi$doTickScope(Operation<Void> original) {
        ServerPlayer self = (ServerPlayer) (Object) this;
        VelocityFrames.enter(self);
        try {
            original.call();
        } finally {
            VelocityFrames.exit(self);
        }
    }
}
