package net.memezforbeanz.gravityapi.collision;

import java.util.ArrayList;
import java.util.List;

/**
 * Splits a capsule's move into small local-space boxes that together cover everything its spheres
 * can touch, step-up path included. On a small-scale ship one box around the whole move would hold
 * far too many cells; these follow the path instead.
 */
public final class SweptCapsuleQuery {
    private SweptCapsuleQuery() {
    }

    /**
     * @param lift   step-up height in world units (0 for none)
     * @param margin extra reach around each sphere in world units
     * @return boxes in {@code frame}'s local space, those nearest the start of the move first
     */
    public static List<Box3d> localBoxes(
            Vec3d start, Vec3d movement, Vec3d up, double radius, double effectiveHeight,
            double lift, double margin, FrameTransform frame
    ) {
        double[] offsets = CapsuleGeometry.sphereOffsets(effectiveHeight, radius);
        double reach = (radius + margin) * frame.worldToLocalScale();
        List<Box3d> boxes = new ArrayList<>();

        Vec3d liftVec = up.scale(Math.max(0.0, lift));
        // Standing start and the lift come first, then the move at both ends of the lift
        addSegment(boxes, start, liftVec, up, offsets, radius, reach, frame);
        // The lift's whole height is swept along the move: the step's settle comes down through it
        int layers = lift > 0.0 ? Math.max(1, (int) Math.ceil(lift / (2.0 * radius))) : 0;
        for (int layer = 0; layer <= layers; layer++) {
            Vec3d from = layers == 0 ? start : start.add(liftVec.scale((double) layer / layers));
            addSegment(boxes, from, movement, up, offsets, radius, reach, frame);
        }
        return boxes;
    }

    private static void addSegment(
            List<Box3d> boxes, Vec3d from, Vec3d delta, Vec3d up, double[] offsets,
            double radius, double reach, FrameTransform frame
    ) {
        int steps = Math.max(1, (int) Math.ceil(delta.length() / (2.0 * radius)));
        for (int i = 0; i < steps; i++) {
            Vec3d a = from.add(delta.scale((double) i / steps));
            Vec3d b = from.add(delta.scale((double) (i + 1) / steps));
            for (double offset : offsets) {
                Vec3d la = frame.worldToLocalPoint(a.add(up.scale(offset)));
                Vec3d lb = frame.worldToLocalPoint(b.add(up.scale(offset)));
                boxes.add(new Box3d(
                        Math.min(la.x(), lb.x()) - reach,
                        Math.min(la.y(), lb.y()) - reach,
                        Math.min(la.z(), lb.z()) - reach,
                        Math.max(la.x(), lb.x()) + reach,
                        Math.max(la.y(), lb.y()) + reach,
                        Math.max(la.z(), lb.z()) + reach));
            }
        }
    }
}
