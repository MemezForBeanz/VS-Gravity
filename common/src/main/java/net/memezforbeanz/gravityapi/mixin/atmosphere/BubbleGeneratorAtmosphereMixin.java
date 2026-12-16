package net.memezforbeanz.gravityapi.mixin.atmosphere;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.memezforbeanz.gravityapi.atmosphere.BubbleAtmosphere;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Beyond Oxygen 0.12.8: consumeOxygen is reached only after both resource checks pass. */
@Pseudo
@Mixin(targets = "com.sierravanguard.beyond_oxygen.blocks.entity.BubbleGeneratorBlockEntity", remap = false)
public abstract class BubbleGeneratorAtmosphereMixin {
    @Inject(method = "tick", at = @At("HEAD"), remap = false)
    private static void gravityapi$clear(Level level, BlockPos pos, BlockState state, BlockEntity generator, CallbackInfo ci) {
        if (!level.isClientSide) BubbleAtmosphere.tick(generator, false);
    }

    @Inject(method = "tick", at = @At(value = "INVOKE", target = "Lcom/sierravanguard/beyond_oxygen/blocks/entity/BubbleGeneratorBlockEntity;consumeOxygen(I)Z", shift = At.Shift.AFTER), remap = false)
    private static void gravityapi$oxygen(Level level, BlockPos pos, BlockState state, BlockEntity generator, CallbackInfo ci) {
        BubbleAtmosphere.tick(generator, true);
    }
}
