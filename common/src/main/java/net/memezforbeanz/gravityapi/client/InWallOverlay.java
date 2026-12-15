package net.memezforbeanz.gravityapi.client;

import org.apache.commons.lang3.tuple.Pair;
import org.jetbrains.annotations.Nullable;

import net.memezforbeanz.gravityapi.api.GravityDirection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** The in-wall screen overlay's block check, sampled around the eyes in the player's gravity frame. */
public final class InWallOverlay {
    private InWallOverlay() {}

    /** Cardinal overload retained for compatibility. */
    public static @Nullable Pair<BlockState, BlockPos> find(Player player, Direction gravityDirection) {
        return find(player, GravityDirection.fromDirection(gravityDirection));
    }

    /** The view-blocking block and its position under any gravity orientation, or null if none. */
    public static @Nullable Pair<BlockState, BlockPos> find(Player player, GravityDirection gravityDirection) {
        BlockPos.MutableBlockPos mutable = new BlockPos.MutableBlockPos();
        Vec3 eyePos = player.getEyePosition();
        float halfXZ = player.getBbWidth() * 0.4F;
        float halfY = 0.05F;
        for (int i = 0; i < 8; ++i) {
            double lx = ((i & 1) == 0 ? -1.0 : 1.0) * halfXZ;
            double ly = (((i >> 1) & 1) == 0 ? -1.0 : 1.0) * halfY;
            double lz = (((i >> 2) & 1) == 0 ? -1.0 : 1.0) * halfXZ;
            Vec3 worldOffset = gravityDirection.vecPlayerToWorld(new Vec3(lx, ly, lz));
            mutable.set(eyePos.x + worldOffset.x, eyePos.y + worldOffset.y, eyePos.z + worldOffset.z);
            BlockState blockState = player.level().getBlockState(mutable);
            if (blockState.getRenderShape() != RenderShape.INVISIBLE && blockState.isViewBlocking(player.level(), mutable)) {
                return Pair.of(blockState, mutable.immutable());
            }
        }
        return null;
    }
}
