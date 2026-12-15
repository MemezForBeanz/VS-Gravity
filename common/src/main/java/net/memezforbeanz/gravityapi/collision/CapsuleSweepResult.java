package net.memezforbeanz.gravityapi.collision;

import org.jetbrains.annotations.Nullable;

/**
 * Output of a single swept capsule collision query.
 *
 * @param movement          resolved world-space displacement (bit-identical to requested movement when unobstructed)
 * @param grounded          true if any contact normal aligned with either the current frame's up or the target field's up
 * @param frameGrounded     true if a contact normal aligned strictly with the current frame's up (gates step-assist)
 * @param groundNormal      world-space normal of the strongest up-facing contact, or null if airborne
 * @param frameGroundNormal world-space normal of the strongest contact aligned with the frame's up, or null
 * @param groundShip        opaque owner token of the ship stood on (from {@link FrameTransform#owner()}), or null
 */
public record CapsuleSweepResult(
        Vec3d movement,
        boolean grounded,
        boolean frameGrounded,
        @Nullable Vec3d groundNormal,
        @Nullable Vec3d frameGroundNormal,
        @Nullable Object groundShip
) {
    public static CapsuleSweepResult unobstructed(Vec3d movement) {
        return new CapsuleSweepResult(movement, false, false, null, null, null);
    }
}
