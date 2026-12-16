package net.memezforbeanz.gravityapi.atmosphere;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.memezforbeanz.gravityapi.api.Atmosphere;
import net.memezforbeanz.gravityapi.network.GravityNetwork;
import net.memezforbeanz.gravityapi.network.UpdateAtmospherePacket;

/** Kept separate from gravity so ordinary items need no gravity capability allocation for air queries. */
public final class AtmosphereState {
    public interface Holder { AtmosphereState gravityapi$atmosphere(); }
    private Level level;
    private long nextRefresh = Long.MIN_VALUE;
    private Vec3 position;
    private long revision = Long.MIN_VALUE;
    private boolean vacuum;
    private boolean initialized;
    private Level playerLevel;
    private Vec3 playerPosition;
    private Vec3 playerVelocity = Vec3.ZERO;
    private long playerSample = Long.MIN_VALUE;

    /** Sample once per server tick, independently of how many movement packets arrived. */
    public void tick(Entity entity) {
        if (!(entity instanceof net.minecraft.server.level.ServerPlayer)) return;
        long now = entity.level().getGameTime();
        if (playerLevel != entity.level()) {
            playerPosition = null;
            playerVelocity = Vec3.ZERO;
            playerSample = Long.MIN_VALUE;
            playerLevel = entity.level();
        }
        if (now == playerSample) return;
        if (playerPosition != null && now > playerSample) {
            playerVelocity = entity.position().subtract(playerPosition).scale(1.0 / (now - playerSample));
        }
        playerPosition = entity.position();
        playerSample = now;
    }

    public Vec3 playerVelocity() { return playerVelocity; }

    public void invalidate() { nextRefresh = Long.MIN_VALUE; }

    public void teleport() {
        invalidate();
        playerPosition = null;
        playerVelocity = Vec3.ZERO;
        playerSample = Long.MIN_VALUE;
    }
    public void sync(Level currentLevel, boolean value) { level = currentLevel; vacuum = value; initialized = true; }

    public void sendTo(Entity entity, net.minecraft.server.level.ServerPlayer player) {
        GravityNetwork.sendNonLocal(new UpdateAtmospherePacket(entity.getUUID(), entity.level().dimension().location(), isVacuum(entity)), player);
    }

    public boolean isVacuum(Entity entity) {
        if (entity.level().isClientSide) return initialized && level == entity.level() && vacuum;
        long now = entity.level().getGameTime();
        Vec3 point = entity instanceof net.minecraft.world.entity.LivingEntity ? entity.getEyePosition() : entity.getBoundingBox().getCenter();
        // Exact movement catches small bubbles and moving ship boundaries, even within one block.
        // Requery every tick too: providers and moving volumes need not expose revisions.
        if (!initialized || level != entity.level() || !point.equals(position) || revision != Atmosphere.revision() || now >= nextRefresh) {
            boolean first = !initialized || level != entity.level();
            boolean value = Atmosphere.resolve(entity.level(), point, entity);
            if (first || value != vacuum) {
                GravityNetwork.sendTrackingEntity(entity, new UpdateAtmospherePacket(entity.getUUID(), entity.level().dimension().location(), value));
            }
            vacuum = value;
            initialized = true;
            level = entity.level();
            position = point;
            revision = Atmosphere.revision();
            nextRefresh = now + 1;
        }
        return vacuum;
    }
}
