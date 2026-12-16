package net.memezforbeanz.gravityapi.forge.mixin.compat;

import net.memezforbeanz.gravityapi.rotation.RotationLookup;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Create's track connections (curve solving, generated track blocks, the train graph) assume world-up tracks. Until
 * they work in a rotated track's plane, connecting from or to a wall/ceiling track is refused instead of producing
 * world-up track in the wrong place. Placing single tracks on any surface is unaffected.
 */
@Pseudo
@Mixin(targets = "com.simibubi.create.content.trains.track.TrackBlockItem", remap = false)
public abstract class CreateTrackItemMixin {
    @Unique private static final TagKey<Block> gravityapi$TRACKS = TagKey.create(Registries.BLOCK, ResourceLocation.tryBuild("create", "tracks"));

    // Create is not on the compile classpath, so the inherited Minecraft name is not remapped: name both forms
    @Inject(method = {"useOn", "m_6225_"}, at = @At("HEAD"), cancellable = true)
    private void gravityapi$refuseRotatedConnections(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
        Level level = context.getLevel();
        BlockPos clicked = context.getClickedPos();
        boolean rotatedTrack = level.getBlockState(clicked).is(gravityapi$TRACKS) && RotationLookup.get(level, clicked) != null;
        CompoundTag tag = context.getItemInHand().getTag();
        if (!rotatedTrack && tag != null && tag.contains("ConnectingFrom")) {
            CompoundTag from = tag.getCompound("ConnectingFrom");
            if (from.contains("Pos")) {
                BlockPos start = NbtUtils.readBlockPos(from.getCompound("Pos"));
                rotatedTrack = RotationLookup.get(level, start) != null || RotationLookup.get(level, clicked) != null
                        && level.getBlockState(clicked).is(gravityapi$TRACKS);
            }
        }
        // TEMPORARY diagnostic
        org.slf4j.LoggerFactory.getLogger("VSG-create").info("[VSG-create] useOn side={} clicked={} state={} rotation={} connecting={} refused={}",
                level.isClientSide() ? "CLIENT" : "SERVER", clicked, level.getBlockState(clicked), RotationLookup.get(level, clicked),
                tag != null && tag.contains("ConnectingFrom"), rotatedTrack);
        if (!rotatedTrack) return;
        if (context.getPlayer() != null && level.isClientSide()) {
            context.getPlayer().displayClientMessage(Component.translatable("gravityapi.create.rotated_track_connection"), true);
        }
        cir.setReturnValue(InteractionResult.FAIL);
    }
}
