package net.memezforbeanz.gravityapi.mixin.client.scope;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.memezforbeanz.gravityapi.util.VelocityFrames;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Attacks and item use/release (riptide, bows) run from the keybind pass, before the player's tick. */
@Mixin(Minecraft.class)
public abstract class VelocityScopeKeybindsMixin {
    @Shadow public LocalPlayer player;

    @WrapMethod(method = "handleKeybinds")
    private void gravityapi$keybindScope(Operation<Void> original) {
        LocalPlayer self = this.player;
        if (self == null) {
            original.call();
            return;
        }
        VelocityFrames.enter(self);
        try {
            original.call();
        } finally {
            VelocityFrames.exit(self);
        }
    }
}
