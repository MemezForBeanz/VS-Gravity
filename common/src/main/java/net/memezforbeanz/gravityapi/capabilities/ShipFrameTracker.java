package net.memezforbeanz.gravityapi.capabilities;

import net.memezforbeanz.gravityapi.api.GravityDirection;
import net.memezforbeanz.gravityapi.compat.vs2.VS2Helper;
import net.memezforbeanz.gravityapi.compat.vs2.VS2Integration;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/**
 * Coordinates Valkyrien Skies ship-anchored gravity frames: anchoring directions to ships,
 * re-resolving anchored frames from live transforms, and rotating unanchored ship directions
 * by each tick's ship delta.
 */
public final class ShipFrameTracker {
    private ShipFrameTracker() {
    }

    /** Anchor a ship-relative direction to the entity's ship; returns {@code direction} unchanged if cardinal/off-ship. */
    public static GravityDirection anchorToShip(Entity entity, GravityDirection direction, boolean prevTick) {
        if (direction.isCardinal() || direction.isShipAnchored() || !VS2Integration.isVS2Loaded()) {
            return direction;
        }
        GravityDirection anchored = VS2Helper.anchorToEntityShip(entity, direction, prevTick);
        return anchored != null ? anchored : direction;
    }

    /** Re-resolve an anchored direction from its ship's current transform, or return it unchanged. */
    public static GravityDirection resolveAnchored(GravityDirection direction) {
        if (!direction.isShipAnchored() || !VS2Integration.isVS2Loaded()) {
            return direction;
        }
        Quaterniond shipToWorld = VS2Helper.anchoredShipToWorld(direction, false);
        return shipToWorld != null ? direction.withShipRotation(shipToWorld) : direction;
    }

    /** Rotate an unanchored ship-relative direction by a tick's ship rotation delta. */
    public static GravityDirection rotatedBy(GravityDirection direction, Quaterniond rotation) {
        Vec3 v = direction.getVector();
        Vector3d rotated = rotation.transform(new Vector3d(v.x, v.y, v.z));
        return GravityDirection.shipRelative(new Vec3(rotated.x, rotated.y, rotated.z));
    }

    @Nullable
    public static Quaterniond shipRotationDeltaThisTick(Entity entity) {
        if (!VS2Integration.isVS2Loaded()) {
            return null;
        }
        return VS2Helper.getShipRotationDeltaThisTick(entity);
    }
}
