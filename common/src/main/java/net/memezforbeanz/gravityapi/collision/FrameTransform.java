package net.memezforbeanz.gravityapi.collision;

import org.jetbrains.annotations.Nullable;

/**
 * Rigid + uniform-scale coordinate transform between world space and a local obstacle grid
 * (such as a Valkyrien Skies ship's shipyard). {@code null} indicates an identity world frame.
 */
public interface FrameTransform {
    /** Transform a point from world space into this obstacle's local grid space. */
    Vec3d worldToLocalPoint(Vec3d worldPoint);

    /** Transform a unit direction vector from this obstacle's local grid space to world space (normalized). */
    Vec3d localToWorldDirection(Vec3d localDirection);

    /**
     * Number of local grid units per single world unit ({@code 1.0 / shipScale}).
     * For ordinary unscaled ships this is {@code 1.0}.
     */
    default double worldToLocalScale() {
        return 1.0;
    }

    /** Opaque owner token (for example, the VS2 Ship instance) reported back on ground contact. */
    @Nullable
    default Object owner() {
        return null;
    }
}
