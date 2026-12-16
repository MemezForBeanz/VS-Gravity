package net.memezforbeanz.gravityapi.forge.mixin.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.memezforbeanz.gravityapi.placement.CubeRotation;
import net.memezforbeanz.gravityapi.rotation.RotationLookup;
import net.minecraft.client.Minecraft;
import net.minecraftforge.client.event.RenderHighlightEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Create draws its own track selection outline from the unrotated track shape: turn it with the track's stored rotation. */
@Pseudo
@Mixin(targets = "com.simibubi.create.content.trains.track.TrackBlockOutline", remap = false)
public abstract class CreateTrackOutlineMixin {
    @WrapOperation(method = "drawCustomBlockSelection", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(DDD)V", ordinal = 0, remap = true))
    private static void gravityapi$rotateOutline(PoseStack stack, double x, double y, double z, Operation<Void> original, RenderHighlightEvent.Block event) {
        original.call(stack, x, y, z);
        var level = Minecraft.getInstance().level;
        CubeRotation r = level == null ? null : RotationLookup.get(level, event.getTarget().getBlockPos());
        // TEMPORARY diagnostic
        if (level != null && level.getGameTime() % 40 == 0) org.slf4j.LoggerFactory.getLogger("VSG-create").info("[VSG-create] outline pos={} rotation={}", event.getTarget().getBlockPos(), r);
        if (r == null) return;
        stack.translate(0.5, 0.5, 0.5);
        stack.mulPose(r.quaternion());
        stack.translate(-0.5, -0.5, -0.5);
    }
}
