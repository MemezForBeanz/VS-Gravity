package net.memezforbeanz.gravityapi.collision;

import org.jetbrains.annotations.Nullable;

/**
 * A single solid collision box in either world space ({@code transform == null}) or an obstacle
 * grid's local space (such as a VS2 ship's shipyard).
 * <p>
 * {@code exposedFaceMask} encodes which faces border non-solid space, using bits:
 * {@code 0 = -X, 1 = +X, 2 = -Y, 3 = +Y, 4 = -Z, 5 = +Z}.
 */
public record CollisionObstacle(
        Box3d localBox,
        @Nullable FrameTransform transform,
        int exposedFaceMask
) {
    public static final int FACE_NEG_X = 1 << 0;
    public static final int FACE_POS_X = 1 << 1;
    public static final int FACE_NEG_Y = 1 << 2;
    public static final int FACE_POS_Y = 1 << 3;
    public static final int FACE_NEG_Z = 1 << 4;
    public static final int FACE_POS_Z = 1 << 5;
    public static final int ALL_FACES_EXPOSED = 0x3F;

    public static CollisionObstacle world(Box3d box, int exposedFaceMask) {
        return new CollisionObstacle(box, null, exposedFaceMask);
    }

    public static CollisionObstacle worldSolid(Box3d box) {
        return new CollisionObstacle(box, null, ALL_FACES_EXPOSED);
    }
}
