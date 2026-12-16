package net.memezforbeanz.gravityapi.mixin.scope;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.memezforbeanz.gravityapi.util.VelocityFrames;
import net.memezforbeanz.gravityapi.api.GravityChangerAPI;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * A server player's actions arrive as packets, outside its tick, yet run its own +Y-up physics (jumping,
 * riptide, attack recoil, bow inheritance): each handler is a local scope for the player. The first call
 * comes on the network thread and only re-queues itself onto the server thread, so it gets no scope.
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class VelocityScopePacketMixin {
    @Shadow public ServerPlayer player;

    @WrapMethod(method = "handleMovePlayer")
    private void gravityapi$move(ServerboundMovePlayerPacket packet, Operation<Void> original) {
        ServerPlayer self = this.player;
        if (self == null || !self.server.isSameThread()) {
            original.call(packet);
            return;
        }
        // Select the replay frame before enter() captures the velocity basis.
        var gravity = GravityChangerAPI.getGravityComponentEarly(self);
        try {
            if (gravity != null) gravity.beginMovementReplay();
            gravityapi$scoped(() -> original.call(packet));
        } finally {
            if (gravity != null) gravity.endMovementReplay();
        }
    }

    @WrapMethod(method = "handlePlayerAction")
    private void gravityapi$action(ServerboundPlayerActionPacket packet, Operation<Void> original) {
        gravityapi$scoped(() -> original.call(packet));
    }

    @WrapMethod(method = "handleUseItemOn")
    private void gravityapi$useOn(ServerboundUseItemOnPacket packet, Operation<Void> original) {
        gravityapi$scoped(() -> original.call(packet));
    }

    @WrapMethod(method = "handleUseItem")
    private void gravityapi$use(ServerboundUseItemPacket packet, Operation<Void> original) {
        gravityapi$scoped(() -> original.call(packet));
    }

    @WrapMethod(method = "handleInteract")
    private void gravityapi$interact(ServerboundInteractPacket packet, Operation<Void> original) {
        gravityapi$scoped(() -> original.call(packet));
    }

    private void gravityapi$scoped(Runnable handler) {
        ServerPlayer self = this.player;
        if (self == null || !self.server.isSameThread()) {
            handler.run();
            return;
        }
        VelocityFrames.enter(self);
        try {
            handler.run();
        } finally {
            VelocityFrames.exit(self);
        }
    }
}
