package net.memezforbeanz.gravityapi.mixin;

import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.memezforbeanz.gravityapi.api.GravityChangerAPI;
import net.memezforbeanz.gravityapi.api.GravityDirection;
import net.memezforbeanz.gravityapi.capabilities.GravityCapabilityImpl;
import net.memezforbeanz.gravityapi.collision.MinecraftObstacleCollector;

import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerImplMixin {
    @Shadow
    public ServerPlayer player;

    /** Where the player stood before the movement packet being handled. */
    @Unique
    private @Nullable Vec3 gravityapi$moveStart = null;

    // After the hop to the server thread: until then this runs on the network thread
    @Inject(
        method = "handleMovePlayer",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V",
            shift = At.Shift.AFTER
        )
    )
    private void gravityapi$beginReplay(ServerboundMovePlayerPacket packet, CallbackInfo ci) {
        GravityCapabilityImpl comp = GravityChangerAPI.getGravityComponentEarly(this.player);
        if (comp != null) {
            comp.beginMovementReplay();
        }
        this.gravityapi$moveStart = this.player.position();
    }

    @Inject(method = "handleMovePlayer", at = @At("RETURN"))
    private void gravityapi$endReplay(ServerboundMovePlayerPacket packet, CallbackInfo ci) {
        this.gravityapi$moveStart = null;
        GravityCapabilityImpl comp = GravityChangerAPI.getGravityComponentEarly(this.player);
        if (comp != null) {
            comp.endMovementReplay();
        }
    }

    // Entity#move takes local movement and turns it back to world space: both in the replay's frame
    @ModifyArg(
        method = "handleMovePlayer",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V"
        )
    )
    private Vec3 modify_onPlayerMove_move_1(Vec3 vec3d) {
        return gravityapi$toLocal(this.player, vec3d);
    }

    /**
     * Relax the "moved wrongly" check around gravity flips and under non-down/ship gravity, where
     * client and server briefly disagree on the gravity frame and the teleport-back rubber-bands.
     * Normal DOWN gravity keeps the vanilla threshold.
     */
    @ModifyConstant(
        method = "handleMovePlayer",
        constant = @Constant(doubleValue = 0.0625D)
    )
    private double gravitychanger$relaxMovedWronglyCheck(double original) {
        GravityCapabilityImpl comp = GravityChangerAPI.getGravityComponentEarly(this.player);
        return comp != null && comp.shouldRelaxMoveValidation() ? Double.MAX_VALUE : original;
    }

    /**
     * Vanilla rejects a move whose end box touches a block the start box didn't. A capsule's box is
     * only its loose envelope and reaches into blocks beside a slope, so test the capsule itself.
     */
    @Inject(method = "isPlayerCollidingWithAnythingNew", at = @At("HEAD"), cancellable = true)
    private void gravityapi$capsuleCollidingWithAnythingNew(LevelReader level, AABB startBox, double x, double y, double z,
                                                            CallbackInfoReturnable<Boolean> cir) {
        if (this.gravityapi$moveStart != null && GravityChangerAPI.useCapsuleCollision(this.player)) {
            cir.setReturnValue(MinecraftObstacleCollector.collidesWithAnythingNew(
                    this.player, this.gravityapi$moveStart, new Vec3(x, y, z), gravityapi$up(this.player)));
        }
    }

    // The vehicle turns the movement back to world space in its own frame, not the driver's
    @ModifyArg(
        method = "handleMoveVehicle",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V"
        ),
        index = 1
    )
    private Vec3 modify_onVehicleMove_move_0(Vec3 vec3d) {
        return gravityapi$toLocal(this.player.getRootVehicle(), vec3d);
    }

    /** {@link #gravityapi$capsuleCollidingWithAnythingNew} for vehicles, whose check compares before and after. */
    @WrapOperation(
        method = "handleMoveVehicle",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;noCollision(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Z"
        )
    )
    private boolean gravityapi$vehicleCapsuleNoCollision(ServerLevel level, Entity vehicle, AABB box, Operation<Boolean> original) {
        if (!GravityChangerAPI.useCapsuleCollision(vehicle)) {
            return original.call(level, vehicle, box);
        }
        return MinecraftObstacleCollector.fitsInWorld(vehicle, vehicle.position(), gravityapi$up(vehicle),
                vehicle.getBbWidth(), vehicle.getBbHeight());
    }

    // The "floating" check looks for blocks below the feet, which is down in the entity's frame
    @WrapOperation(
        method = "noBlocksAround",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/phys/AABB;expandTowards(DDD)Lnet/minecraft/world/phys/AABB;"
        )
    )
    private AABB gravityapi$noBlocksAround_expandTowardsFeet(AABB instance, double x, double y, double z,
                                                             Operation<AABB> original, Entity entity) {
        GravityDirection gravityDirection = GravityChangerAPI.getGravityDirectionVec(entity);
        if (gravityDirection.equals(GravityDirection.DOWN)) {
            return original.call(instance, x, y, z);
        }
        Vec3 below = gravityDirection.vecPlayerToWorld(new Vec3(x, y, z));
        return original.call(instance, below.x, below.y, below.z);
    }

    @Unique
    private static Vec3 gravityapi$toLocal(Entity entity, Vec3 world) {
        GravityDirection gravityDirection = GravityChangerAPI.getGravityDirectionVec(entity);
        return gravityDirection.equals(GravityDirection.DOWN) ? world : gravityDirection.vecWorldToPlayer(world);
    }

    @Unique
    private static Vec3 gravityapi$up(Entity entity) {
        return GravityChangerAPI.getGravityDirectionVec(entity).vecPlayerToWorld(new Vec3(0.0D, 1.0D, 0.0D)).normalize();
    }
}
