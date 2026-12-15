package net.memezforbeanz.gravityapi.capabilities;

import net.memezforbeanz.gravityapi.api.GravityDirection;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Per-entity capsule collision, ship-render attachment, and client-frame sync state.
 * Kept separate from {@link GravityCapabilityImpl} to avoid monolithic state growth.
 */
public final class GravityFrameState {
    /** Ticks before an unrefreshed client-reported player frame expires on the server. */
    public static final int CLIENT_FRAME_TTL_TICKS = 40;
    /** Rate at which ship-render attachment weight eases in/out per tick (5 ticks = 0.25s). */
    private static final float ATTACH_WEIGHT_STEP = 0.2f;

    // Capsule collision results from the most recent Entity.collide()
    private boolean capsuleGrounded;
    private boolean capsuleFrameGrounded;
    @Nullable
    private Vec3 capsuleGroundNormal;
    @Nullable
    private Vec3 capsuleFrameGroundNormal;
    @Nullable
    private Object capsuleGroundShip;

    // Shipyard-space idle anchor: pins a stationary grounded entity's feet to the deck
    @Nullable
    private Object idleAnchorShip;
    @Nullable
    private Vec3 idleAnchorShipFeet;

    // Smooth 0..1 easing for render-time ship-frame reconstruction (prevents 1-tick camera pops)
    private float attachWeight;
    private float prevAttachWeight;
    @Nullable
    private GravityDirection renderAttachDirection;

    // Server-side: authoritative frame reported by the controlling local player
    @Nullable
    private GravityDirection clientReportedFrame;
    private boolean clientReportedGrounded;
    private long clientReportedGameTime = -1000L;

    // Client-side: throttling state for SyncPlayerFramePacket
    @Nullable
    private Vec3 lastSentVector;
    private long lastSentShipId = Long.MIN_VALUE;
    private boolean lastSentGrounded;
    private long lastSentGameTime = -1000L;

    public void updateCollisionResult(
            boolean grounded,
            boolean frameGrounded,
            @Nullable Vec3 groundNormal,
            @Nullable Vec3 frameGroundNormal,
            @Nullable Object groundShip
    ) {
        this.capsuleGrounded = grounded;
        this.capsuleFrameGrounded = frameGrounded;
        this.capsuleGroundNormal = groundNormal;
        this.capsuleFrameGroundNormal = frameGroundNormal;
        this.capsuleGroundShip = groundShip;
    }

    public void clearCollisionState() {
        this.capsuleGrounded = false;
        this.capsuleFrameGrounded = false;
        this.capsuleGroundNormal = null;
        this.capsuleFrameGroundNormal = null;
        this.capsuleGroundShip = null;
        clearIdleAnchor();
    }

    public boolean isCapsuleGrounded() {
        return capsuleGrounded;
    }

    public boolean isCapsuleFrameGrounded() {
        return capsuleFrameGrounded;
    }

    @Nullable
    public Vec3 getCapsuleGroundNormal() {
        return capsuleGroundNormal;
    }

    @Nullable
    public Vec3 getCapsuleFrameGroundNormal() {
        return capsuleFrameGroundNormal;
    }

    @Nullable
    public Object getCapsuleGroundShip() {
        return capsuleGroundShip;
    }

    @Nullable
    public Object getIdleAnchorShip() {
        return idleAnchorShip;
    }

    @Nullable
    public Vec3 getIdleAnchorShipFeet() {
        return idleAnchorShipFeet;
    }

    public void setIdleAnchor(Object ship, Vec3 shipLocalFeet) {
        this.idleAnchorShip = ship;
        this.idleAnchorShipFeet = shipLocalFeet;
    }

    public void clearIdleAnchor() {
        this.idleAnchorShip = null;
        this.idleAnchorShipFeet = null;
    }

    public void tickAttachWeight(@Nullable GravityDirection currentDirection) {
        this.prevAttachWeight = this.attachWeight;
        boolean anchored = currentDirection != null && currentDirection.isShipAnchored();
        if (anchored) {
            this.renderAttachDirection = currentDirection;
            this.attachWeight = Math.min(1.0f, this.attachWeight + ATTACH_WEIGHT_STEP);
        } else {
            this.attachWeight = Math.max(0.0f, this.attachWeight - ATTACH_WEIGHT_STEP);
            if (this.attachWeight <= 0.0f) {
                this.renderAttachDirection = null;
            }
        }
    }

    public float getAttachWeight(float partialTick) {
        return Mth.lerp(Mth.clamp(partialTick, 0.0f, 1.0f), prevAttachWeight, attachWeight);
    }

    @Nullable
    public GravityDirection getRenderAttachDirection() {
        return renderAttachDirection;
    }

    public void recordClientFrame(GravityDirection frame, boolean grounded, long gameTime) {
        this.clientReportedFrame = frame;
        this.clientReportedGrounded = grounded;
        this.clientReportedGameTime = gameTime;
    }

    @Nullable
    public GravityDirection getActiveClientFrame(long currentGameTime) {
        if (clientReportedFrame == null) {
            return null;
        }
        if (currentGameTime - clientReportedGameTime > CLIENT_FRAME_TTL_TICKS) {
            clientReportedFrame = null;
            return null;
        }
        return clientReportedFrame;
    }

    public boolean isClientReportedGrounded(long currentGameTime) {
        return clientReportedFrame != null
                && currentGameTime - clientReportedGameTime <= CLIENT_FRAME_TTL_TICKS
                && clientReportedGrounded;
    }

    public boolean shouldSendClientFrame(GravityDirection current, boolean grounded, long gameTime) {
        Vec3 vec = current.getVector();
        long shipId = current.isShipAnchored() ? current.getAnchorShipId() : Long.MIN_VALUE;
        boolean isDown = current.equals(GravityDirection.DOWN) && shipId == Long.MIN_VALUE;
        if (isDown && lastSentVector == null) {
            return false;
        }
        boolean changed = lastSentVector == null
                || lastSentVector.dot(vec) < 0.9995
                || lastSentShipId != shipId
                || lastSentGrounded != grounded;
        boolean heartbeat = !isDown && (gameTime - lastSentGameTime >= 20L);
        if (!changed && !heartbeat) {
            return false;
        }
        lastSentVector = isDown ? null : vec;
        lastSentShipId = shipId;
        lastSentGrounded = grounded;
        lastSentGameTime = gameTime;
        return true;
    }
}
