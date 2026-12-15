package net.memezforbeanz.gravityapi.network;

import java.util.function.Supplier;
import dev.architectury.networking.NetworkManager;
import net.memezforbeanz.gravityapi.api.GravityChangerAPI;
import net.memezforbeanz.gravityapi.api.GravityDirection;
import net.memezforbeanz.gravityapi.capabilities.GravityCapabilityImpl;
import net.memezforbeanz.gravityapi.compat.vs2.VS2Helper;
import net.memezforbeanz.gravityapi.compat.vs2.VS2Integration;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Client-to-server report of the local player's active continuous gravity frame and grounded state,
 * keeping server-side movement replay, look rays, and eye position aligned on tilted/spinning ships.
 */
public final class SyncPlayerFramePacket {
    private final Vec3 gravityVector;
    private final boolean isCardinal;
    @Nullable
    private final Long anchorShipId;
    @Nullable
    private final Vec3 anchorShipLocal;
    private final boolean grounded;

    public SyncPlayerFramePacket(GravityDirection direction, boolean grounded) {
        this.gravityVector = direction.getVector();
        this.isCardinal = direction.isCardinal();
        if (direction.isShipAnchored()) {
            this.anchorShipId = direction.getAnchorShipId();
            this.anchorShipLocal = direction.getShipLocalVector();
        } else {
            this.anchorShipId = null;
            this.anchorShipLocal = null;
        }
        this.grounded = grounded;
    }

    public SyncPlayerFramePacket(FriendlyByteBuf buf) {
        this.gravityVector = new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
        this.isCardinal = buf.readBoolean();
        if (buf.readBoolean()) {
            this.anchorShipId = buf.readLong();
            this.anchorShipLocal = new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
        } else {
            this.anchorShipId = null;
            this.anchorShipLocal = null;
        }
        this.grounded = buf.readBoolean();
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeDouble(gravityVector.x);
        buf.writeDouble(gravityVector.y);
        buf.writeDouble(gravityVector.z);
        buf.writeBoolean(isCardinal);
        buf.writeBoolean(anchorShipId != null && anchorShipLocal != null);
        if (anchorShipId != null && anchorShipLocal != null) {
            buf.writeLong(anchorShipId);
            buf.writeDouble(anchorShipLocal.x);
            buf.writeDouble(anchorShipLocal.y);
            buf.writeDouble(anchorShipLocal.z);
        }
        buf.writeBoolean(grounded);
    }

    public static final class Handler {
        public static boolean onMessage(SyncPlayerFramePacket message, Supplier<NetworkManager.PacketContext> ctx) {
            ctx.get().queue(() -> {
                if (!(ctx.get().getPlayer() instanceof ServerPlayer player)) {
                    return;
                }
                if (!Double.isFinite(message.gravityVector.x)
                        || !Double.isFinite(message.gravityVector.y)
                        || !Double.isFinite(message.gravityVector.z)
                        || message.gravityVector.lengthSqr() < 1.0E-6) {
                    return;
                }
                GravityCapabilityImpl comp = GravityChangerAPI.getGravityComponentEarly(player);
                if (comp == null) {
                    return;
                }
                GravityDirection frame = message.isCardinal
                        ? GravityDirection.fromVector(message.gravityVector)
                        : GravityDirection.shipRelative(message.gravityVector);
                if (message.anchorShipId != null && message.anchorShipLocal != null && VS2Integration.isVS2Loaded()) {
                    GravityDirection anchored = VS2Helper.anchorToShipById(
                            player.level(), message.anchorShipId, message.anchorShipLocal
                    );
                    if (anchored != null) {
                        frame = anchored;
                    }
                }
                comp.getFrameState().recordClientFrame(frame, message.grounded, player.level().getGameTime());
            });
            return true;
        }
    }
}
