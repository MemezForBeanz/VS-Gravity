package net.memezforbeanz.gravityapi.util;

import net.memezforbeanz.gravityapi.api.GravityDirection;
import net.memezforbeanz.gravityapi.capabilities.GravityCapabilityImpl;
import net.memezforbeanz.gravityapi.api.GravityChangerAPI;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.LlamaSpit;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.phys.Vec3;

import java.util.function.Supplier;

/**
 * World-space velocity. {@code Entity#deltaMovement} is stored in world space; only inside a
 * <b>local scope</b> (the entity's own tick, {@code Entity#move}, and the few vanilla methods with
 * +Y-up velocity maths) is it held in the entity's gravity frame, so vanilla physics runs unmodified.
 * <p>
 * Scope entry converts the field world to local with the current frame and remembers that frame; exit
 * converts back with the remembered one. The capability changes the remembered frame only when it
 * actually re-expresses the velocity ({@link #reframeField}, {@link #setFieldFromWorld}), so a gravity
 * change whose velocity transition is still pending can't make exit use the wrong frame.
 * Plain down gravity converts nothing.
 */
public final class VelocityFrames {
    private VelocityFrames() {}

    /** Per-entity scope state, held on the entity by VelocityScopeEntityMixin. */
    public interface Scoped {
        int gravityapi$scopeDepth();
        void gravityapi$scopeDepth(int depth);
        /** The frame the field is held in during a scope; null for identity (down gravity). */
        GravityDirection gravityapi$fieldFrame();
        void gravityapi$fieldFrame(GravityDirection frame);
    }

    /**
     * Whether the entity's velocity is currently held in its gravity frame (identity under down gravity,
     * which is why a gravity change inside a scope re-expresses it). Never for world-physics projectiles.
     */
    public static boolean isLocal(Entity entity) {
        return ((Scoped) entity).gravityapi$scopeDepth() > 0 && !worldPhysics(entity);
    }

    /**
     * Projectiles that fly in world space: their gravity is a world vector (ProjectileGravity) and they
     * integrate position from velocity directly, so they have no gravity frame. Fishing hooks and fireworks
     * use vanilla's +Y-up move physics and keep theirs.
     */
    public static boolean worldPhysics(Entity entity) {
        return entity instanceof ThrowableProjectile || entity instanceof AbstractArrow
                || entity instanceof AbstractHurtingProjectile || entity instanceof LlamaSpit
                || entity instanceof ShulkerBullet;
    }

    /** Enters a local scope; true if this call converted the field (outermost scope with a non-down frame). */
    public static boolean enter(Entity entity) {
        Scoped scoped = (Scoped) entity;
        int depth = scoped.gravityapi$scopeDepth();
        scoped.gravityapi$scopeDepth(depth + 1);
        if (depth != 0) return false;
        GravityDirection frame = frame(entity);
        scoped.gravityapi$fieldFrame(frame);
        if (frame == null) return false;
        entity.setDeltaMovement(toLocal(entity.getDeltaMovement(), frame));
        return true;
    }

    public static void exit(Entity entity) {
        Scoped scoped = (Scoped) entity;
        int depth = scoped.gravityapi$scopeDepth() - 1;
        scoped.gravityapi$scopeDepth(Math.max(depth, 0));
        if (depth != 0) return;
        GravityDirection frame = scoped.gravityapi$fieldFrame();
        scoped.gravityapi$fieldFrame(null);
        if (frame != null && !worldPhysics(entity)) entity.setDeltaMovement(toWorld(entity.getDeltaMovement(), frame));
    }

    /** The frame the field is in right now: the scope's remembered frame, or null (world / identity). */
    private static GravityDirection fieldFrame(Entity entity) {
        return isLocal(entity) ? ((Scoped) entity).gravityapi$fieldFrame() : null;
    }

    /**
     * Velocity across a gravity frame change (capability transitions). {@code keepWorld}: world momentum is
     * preserved. Otherwise the velocity turns with the frame (local components kept), e.g. a ship rotating.
     * Inside a scope the field is re-expressed from the frame it is actually in and the scope adopts {@code to}.
     */
    public static void reframeField(Entity entity, GravityDirection from, GravityDirection to, boolean keepWorld) {
        if (to == null || worldPhysics(entity)) return;
        // Recover world velocity from the frame the field is really in, apply the physical turn (if any),
        // then store it: the same result whenever the transition runs, in or out of a scope
        Vec3 world = worldVelocity(entity);
        if (!keepWorld && from != null) {
            world = toWorldFrame(toLocalFrame(world, identity(from)), identity(to));
        }
        setFieldFromWorld(entity, world, to);
    }

    /**
     * Runs vanilla code that combines several entities' velocities (or reads one as a world displacement)
     * with all of their fields temporarily in world space; each goes back to its scope frame afterwards.
     */
    public static <T> T inWorldSpace(Supplier<T> body, Entity... entities) {
        GravityDirection[] frames = new GravityDirection[entities.length];
        for (int i = 0; i < entities.length; i++) {
            Entity e = entities[i];
            if (e == null || (frames[i] = fieldFrame(e)) == null) continue;
            e.setDeltaMovement(toWorld(e.getDeltaMovement(), frames[i]));
            ((Scoped) e).gravityapi$fieldFrame(null);
        }
        try {
            return body.get();
        } finally {
            for (int i = 0; i < entities.length; i++) {
                if (frames[i] == null) continue;
                ((Scoped) entities[i]).gravityapi$fieldFrame(frames[i]);
                entities[i].setDeltaMovement(toLocal(entities[i].getDeltaMovement(), frames[i]));
            }
        }
    }

    /** Stores a world-space velocity, in {@code to} inside a scope (which then adopts it), as is outside one. */
    public static void setFieldFromWorld(Entity entity, Vec3 world, GravityDirection to) {
        if (isLocal(entity)) {
            GravityDirection target = identity(to);
            entity.setDeltaMovement(toLocalFrame(world, target));
            ((Scoped) entity).gravityapi$fieldFrame(target);
        } else {
            entity.setDeltaMovement(world);
        }
    }

    private static GravityDirection identity(GravityDirection frame) {
        return frame == null || frame.equals(GravityDirection.DOWN) ? null : frame;
    }

    private static Vec3 toLocalFrame(Vec3 world, GravityDirection frame) {
        return frame == null ? world : toLocal(world, frame);
    }

    private static Vec3 toWorldFrame(Vec3 local, GravityDirection frame) {
        return frame == null ? local : toWorld(local, frame);
    }

    /** The entity's velocity in world space, whichever frame the field is in now. */
    public static Vec3 worldVelocity(Entity entity) {
        return toWorldFrame(entity.getDeltaMovement(), fieldFrame(entity));
    }

    /** Sets the entity's velocity from a world-space vector, whichever frame the field is in now. */
    public static void setWorldVelocity(Entity entity, Vec3 world) {
        entity.setDeltaMovement(toLocalFrame(world, fieldFrame(entity)));
    }

    /** A world-space vector expressed in the frame the field is in right now (for setDeltaMovement or a move argument). */
    public static Vec3 inFieldFrame(Entity entity, Vec3 world) {
        return toLocalFrame(world, fieldFrame(entity));
    }

    /** A vector in the field's current frame (e.g. read from getDeltaMovement) as world space. */
    public static Vec3 fromFieldFrame(Entity entity, Vec3 field) {
        return toWorldFrame(field, fieldFrame(entity));
    }

    /** A gravity-frame (local) vector expressed in the frame the field is in right now. */
    public static Vec3 localInFieldFrame(Entity entity, Vec3 local) {
        // Built in the entity's current gravity plane; held in that frame or world space
        Vec3 world = toWorld(entity, local);
        return toLocalFrame(world, fieldFrame(entity));
    }

    /** World to local for a vector in the entity's current frame (identity under down gravity). */
    public static Vec3 toLocal(Entity entity, Vec3 world) {
        GravityDirection frame = frame(entity);
        return frame == null ? world : toLocal(world, frame);
    }

    /** Local to world for a vector in the entity's current frame (identity under down gravity). */
    public static Vec3 toWorld(Entity entity, Vec3 local) {
        GravityDirection frame = frame(entity);
        return frame == null ? local : toWorld(local, frame);
    }

    /** The entity's gravity frame, or null when it is plain down gravity (no conversion). */
    private static GravityDirection frame(Entity entity) {
        if (worldPhysics(entity)) return null;
        GravityCapabilityImpl gravity = GravityChangerAPI.getGravityComponentEarly(entity);
        if (gravity == null) return null;
        GravityDirection frame = gravity.getCurrentGravityDirection();
        return frame == null || frame.equals(GravityDirection.DOWN) ? null : frame;
    }

    // The six canonical frames use exact double maths; anything else (arbitrary or ship-twisted) the quaternion
    private static Vec3 toLocal(Vec3 world, GravityDirection frame) {
        Direction cardinal = canonical(frame);
        return cardinal != null ? RotationUtil.vecWorldToPlayer(world, cardinal) : frame.vecWorldToPlayer(world);
    }

    private static Vec3 toWorld(Vec3 local, GravityDirection frame) {
        Direction cardinal = canonical(frame);
        return cardinal != null ? RotationUtil.vecPlayerToWorld(local, cardinal) : frame.vecPlayerToWorld(local);
    }

    private static final Direction[] DIRECTIONS = Direction.values();

    private static Direction canonical(GravityDirection frame) {
        if (!frame.isCardinal()) return null;
        for (Direction d : DIRECTIONS) {
            if (frame.equals(GravityDirection.fromDirection(d))) return d;
        }
        return null;
    }
}
