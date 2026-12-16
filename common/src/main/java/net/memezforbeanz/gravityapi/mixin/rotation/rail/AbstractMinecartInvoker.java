package net.memezforbeanz.gravityapi.mixin.rotation.rail;

import net.minecraft.world.entity.vehicle.AbstractMinecart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(AbstractMinecart.class)
public interface AbstractMinecartInvoker {
    @Invoker("comeOffTrack") void gravityapi$comeOffTrack();
}
