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
 * Client-to-server report of the local player's gravity frame, so the server replays its movement
 * and places its eyes and look ray in the frame the client moved in. Only a claim: the server
 * checks it in {@link GravityCapabilityImpl#getAuthoritativeGravityDirection()}.
 * <p>
 * Adapted for VS Gravity in December 2026 under GPL-3.0.
 */
public final class SyncPlayerFramePacket {
    private final Vec3 gravityVector;
    private final boolean isCardinal;
    @Nullable
    private final Long anchorShipId;
    @Nullable
    private final Vec3 anchorShipLocal;

    public SyncPlayerFramePacket(GravityDirection direction) {
        this.gravityVector = direction.getVector();
        this.isCardinal = direction.isCardinal();
        if (direction.isShipAnchored()) {
            this.anchorShipId = direction.getAnchorShipId();
            this.anchorShipLocal = direction.getShipLocalVector();
        } else {
            this.anchorShipId = null;
            this.anchorShipLocal = null;
        }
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
    }

    /** Finite and long enough to normalize. NaN would make every later overlap test come out false. */
    private static boolean isDirection(Vec3 v) {
        double lengthSqr = v.lengthSqr();
        return Double.isFinite(lengthSqr) && lengthSqr >= 1.0E-6;
    }

    public static final class Handler {
        public static boolean onMessage(SyncPlayerFramePacket message, Supplier<NetworkManager.PacketContext> ctx) {
            ctx.get().queue(() -> {
                if (!(ctx.get().getPlayer() instanceof ServerPlayer player)) {
                    return;
                }
                if (!isDirection(message.gravityVector)
                        || (message.anchorShipLocal != null && !isDirection(message.anchorShipLocal))) {
                    return;
                }
                GravityCapabilityImpl comp = GravityChangerAPI.getGravityComponentEarly(player);
                if (comp == null) {
                    return;
                }
                GravityDirection frame = message.isCardinal
                        ? GravityDirection.fromVector(message.gravityVector)
                        : GravityDirection.shipRelative(message.gravityVector);
                if (message.anchorShipId != null && message.anchorShipLocal != null) {
                    // Without the ship the claim can't be checked or followed: leave the server's own frame
                    frame = VS2Integration.isVS2Loaded() ? VS2Helper.anchorToShipById(
                            player.level(), message.anchorShipId, message.anchorShipLocal) : null;
                    if (frame == null) {
                        return;
                    }
                }
                comp.getFrameState().recordClientFrame(frame, player.level().getGameTime());
            });
            return true;
        }
    }
}
