package net.memezforbeanz.gravityapi.mixin.rotation;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.memezforbeanz.gravityapi.config.GravityConfig;
import net.memezforbeanz.gravityapi.rotation.LocalLogic;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import java.util.Optional;

/** Marks bed exit searches made for respawning, and whether the player arrives with reset gravity. */
@Mixin(Player.class)
public abstract class RotationRespawnMixin {
    @WrapMethod(method = "findRespawnPositionAndUseSpawnBlock")
    private static Optional<Vec3> gravityapi$respawn(ServerLevel level, BlockPos pos, float angle, boolean forced, boolean alive, Operation<Optional<Vec3>> original) {
        boolean resets = !alive && GravityConfig.resetGravityOnRespawn.get();
        return LocalLogic.respawning(resets, () -> original.call(level, pos, angle, forced, alive));
    }
}
