package net.memezforbeanz.gravityapi.collision;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Ship frames, the swept ship query, and the server's "colliding with anything new" check. */
class ShipCollisionQueryTest {
    private static final double W = 0.6;
    private static final double H = 1.8;

    /** A ship turned about a tilted axis, at {@code scale}, with a shipyard far from its world position. */
    private static AffineFrame ship(double angle, double scale, Object owner) {
        // Rodrigues rotation about (1, 2, 2) / 3
        double x = 1.0 / 3, y = 2.0 / 3, z = 2.0 / 3;
        double c = Math.cos(angle), s = Math.sin(angle), t = 1 - c;
        double[][] r = {
                {t * x * x + c, t * x * y - s * z, t * x * z + s * y},
                {t * x * y + s * z, t * y * y + c, t * y * z - s * x},
                {t * x * z - s * y, t * y * z + s * x, t * z * z + c},
        };
        double[] world = {120.0, 70.0, -45.0};
        double[] yard = {-28_000_000.0, 128.0, 12_000_000.0};
        double[] toWorld = new double[12];
        double[] toLocal = new double[12];
        for (int i = 0; i < 3; i++) {
            toWorld[i * 4 + 3] = world[i];
            toLocal[i * 4 + 3] = yard[i];
            for (int j = 0; j < 3; j++) {
                toWorld[i * 4 + j] = r[i][j] * scale;
                toLocal[i * 4 + j] = r[j][i] / scale;
                toWorld[i * 4 + 3] -= r[i][j] * scale * yard[j];
                toLocal[i * 4 + 3] -= r[j][i] / scale * world[j];
            }
        }
        return AffineFrame.of(toLocal, toWorld, owner);
    }

    @Test
    void affineFrameReadsScaleOwnerAndDirections() {
        Object owner = new Object();
        AffineFrame frame = ship(0.7, 1.0 / 16.0, owner);
        assertEquals(16.0, frame.worldToLocalScale(), 1.0E-9);
        assertSame(owner, frame.owner());
        Vec3d a = frame.worldToLocalPoint(new Vec3d(120, 70, -45));
        Vec3d b = frame.worldToLocalPoint(new Vec3d(120, 71, -45));
        assertEquals(-28_000_000.0, a.x(), 1.0E-6);
        assertEquals(16.0, b.sub(a).length(), 1.0E-6);
        Vec3d back = frame.localToWorldDirection(b.sub(a).normalize());
        assertEquals(1.0, back.dot(Vec3d.UP), 1.0E-9);
    }

    @Test
    void unusableMatricesAreRejectedInsteadOfCollidingInWorldSpace() {
        double[] identity = {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0};
        double[] nan = identity.clone();
        nan[3] = Double.NaN;
        assertNotNull(AffineFrame.of(identity, identity, null));
        assertNull(AffineFrame.of(nan, identity, null));
        assertNull(AffineFrame.of(identity, nan, null));
        assertNull(AffineFrame.of(new double[12], identity, null));
    }

    @Test
    void sphereIsTransformedOncePerShipNotPerBox() {
        AffineFrame frame = ship(0.4, 1.0, "ship");
        int[] transforms = {0};
        FrameTransform counting = new FrameTransform() {
            @Override
            public Vec3d worldToLocalPoint(Vec3d p) {
                transforms[0]++;
                return frame.worldToLocalPoint(p);
            }

            @Override
            public Vec3d localToWorldDirection(Vec3d d) {
                return frame.localToWorldDirection(d);
            }
        };
        List<CollisionObstacle> boxes = new ArrayList<>();
        for (int i = 0; i < 500; i++) {
            boxes.add(new CollisionObstacle(new Box3d(i, 0, 0, i + 1, 1, 1), counting, 0x3F));
        }
        CapsuleCollider.collide(new Vec3d(0, 0, 0), new Vec3d(0.1, 0, 0), Vec3d.UP, Vec3d.UP,
                W, H, 0.6, false, boxes);
        // 3 spheres, at the start and after the move's single substep
        assertEquals(6, transforms[0]);
    }

    /**
     * Every point any sphere reaches, at any height of the step-up, lies in a query box: for full
     * size, 1/16 and 1/64 ships, slow and fast moves, and players shrunk to the ship.
     */
    @Test
    void sweptQueryCoversTheWholePathIncludingStepHeight() {
        Random random = new Random(42);
        double[][] cases = {{1, 1, 0.2}, {1.0 / 16, 1, 0.2}, {1.0 / 16, 1, 4.0}, {1.0 / 16, 1.0 / 16, 0.5}, {1.0 / 64, 1, 1.0}};
        for (double[] c : cases) {
            AffineFrame frame = ship(0.9, c[0], null);
            double width = W * c[1], height = H * c[1];
            double radius = CapsuleGeometry.radius(width);
            double effHeight = CapsuleGeometry.effectiveHeight(height, radius);
            double bodyScale = CapsuleGeometry.bodyScale(effHeight);
            double lift = 0.6 * bodyScale;
            double margin = Math.max(0.25, radius * 0.5) * bodyScale;
            for (int trial = 0; trial < 20; trial++) {
                Vec3d start = new Vec3d(120 + random.nextDouble(), 70 + random.nextDouble(), -45);
                Vec3d up = direction(random);
                Vec3d move = direction(random).scale(c[2]);
                List<Box3d> boxes = SweptCapsuleQuery.localBoxes(
                        start, move, up, radius, effHeight, lift, margin, frame);
                double[] offsets = CapsuleGeometry.sphereOffsets(effHeight, radius);
                for (int i = 0; i < 300; i++) {
                    Vec3d center = start.add(move.scale(random.nextDouble()))
                            .add(up.scale(offsets[random.nextInt(offsets.length)] + lift * random.nextDouble()));
                    Vec3d local = frame.worldToLocalPoint(center.add(direction(random).scale(radius)));
                    assertTrue(boxes.stream().anyMatch(b -> b.contains(local)),
                            "Uncovered point at ship scale " + c[0] + ", move " + c[2]);
                }
            }
        }
    }

    @Test
    void fastMoveOnSmallScaleShipStillLands() {
        // The reported failure: a full-size player on a 1/16 ship, moving over a block a tick
        AffineFrame frame = ship(0.0, 1.0 / 16.0, "tiny");
        Vec3d floor = frame.worldToLocalPoint(new Vec3d(120, 70, -45));
        Vec3d start = new Vec3d(120, 71, -45);
        Vec3d move = new Vec3d(0.9, -1.5, 0);
        double radius = CapsuleGeometry.radius(W);
        List<Box3d> boxes = SweptCapsuleQuery.localBoxes(start, move, Vec3d.UP, radius, H, 0.6, 0.25, frame);
        List<CollisionObstacle> floorBlocks = new ArrayList<>();
        for (int dx = -40; dx <= 40; dx++) {
            for (int dz = -40; dz <= 40; dz++) {
                double x = Math.floor(floor.x()) + dx, z = Math.floor(floor.z()) + dz;
                Box3d block = new Box3d(x, floor.y() - 1, z, x + 1, floor.y(), z + 1);
                if (boxes.stream().anyMatch(block::intersects)) {
                    floorBlocks.add(new CollisionObstacle(block, frame, CollisionObstacle.FACE_POS_Y));
                }
            }
        }
        CapsuleSweepResult result = CapsuleCollider.collide(start, move, Vec3d.UP, Vec3d.UP, W, H, 0.6, false, floorBlocks);
        assertTrue(result.grounded());
        assertEquals(-1.0, result.movement().y(), 1.0E-2);
    }

    @Test
    void standingBesideASlopeIsNotANewCollision() {
        // Up leans 45 degrees; the world-aligned envelope reaches into a block the capsule clears
        Vec3d up = new Vec3d(1, 1, 0).normalize();
        Vec3d from = new Vec3d(0, 0, 0);
        Vec3d to = new Vec3d(0.1, 0, 0);
        Box3d beside = new Box3d(1.1, -0.9, -0.5, 2.1, 0.1, 0.5);
        assertTrue(CapsuleGeometry.worldEnvelope(to, up, W, H).intersects(beside), "The vanilla check would reject this");
        assertFalse(CapsuleCollider.overlapsAnythingNew(from, to, up, W, H, List.of(CollisionObstacle.worldSolid(beside))));
    }

    @Test
    void movingIntoABlockIsANewCollisionButStartingInOneIsNot() {
        List<CollisionObstacle> wall = List.of(CollisionObstacle.worldSolid(new Box3d(1, 0, -1, 2, 3, 1)));
        assertTrue(CapsuleCollider.overlapsAnythingNew(
                new Vec3d(0.5, 0, 0), new Vec3d(1.2, 0, 0), Vec3d.UP, W, H, wall));
        assertFalse(CapsuleCollider.overlapsAnythingNew(
                new Vec3d(1.3, 0, 0), new Vec3d(1.2, 0, 0), Vec3d.UP, W, H, wall));
    }

    private static Vec3d direction(Random random) {
        return new Vec3d(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).normalize();
    }
}
