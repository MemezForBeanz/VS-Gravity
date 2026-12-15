package net.memezforbeanz.gravityapi.collision;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pure-Java regression tests for {@link CapsuleCollider} and {@link CapsuleGeometry}.
 * Runs without booting Minecraft.
 */
class CapsuleColliderTest {
    private static final double PLAYER_W = 0.6;
    private static final double PLAYER_H = 1.8;
    private static final double PLAYER_STEP = 0.6;

    /** Rigid rotation about the Z axis by {@code angleRad} with optional uniform scale. */
    private static FrameTransform rotatedZShip(Object owner, double angleRad, double shipScale) {
        double cos = Math.cos(angleRad);
        double sin = Math.sin(angleRad);
        double worldToLocal = 1.0 / shipScale;
        return new FrameTransform() {
            @Override
            public Vec3d worldToLocalPoint(Vec3d w) {
                double lx = (w.x() * cos + w.y() * sin) * worldToLocal;
                double ly = (-w.x() * sin + w.y() * cos) * worldToLocal;
                return new Vec3d(lx, ly, w.z() * worldToLocal);
            }

            @Override
            public Vec3d localToWorldDirection(Vec3d l) {
                double wx = l.x() * cos - l.y() * sin;
                double wy = l.x() * sin + l.y() * cos;
                return new Vec3d(wx, wy, l.z()).normalize();
            }

            @Override
            public double worldToLocalScale() {
                return worldToLocal;
            }

            @Override
            public Object owner() {
                return owner;
            }
        };
    }

    @Test
    void unobstructedMotionIsBitExact() {
        List<CollisionObstacle> obstacles = List.of(
                CollisionObstacle.worldSolid(new Box3d(-5, -2, -5, 5, -1, 5))
        );
        Vec3d move = new Vec3d(0.137, -0.0784000015258789, -0.091);
        CapsuleSweepResult res = CapsuleCollider.collide(
                new Vec3d(0, 5, 0), move, Vec3d.UP, Vec3d.UP,
                PLAYER_W, PLAYER_H, PLAYER_STEP, false, obstacles
        );
        assertFalse(res.grounded());
        assertEquals(move.x(), res.movement().x());
        assertEquals(move.y(), res.movement().y());
        assertEquals(move.z(), res.movement().z());
    }

    @Test
    void untouchedVerticalAxisStaysBitExactWhileBrushingWall() {
        // Vertical wall at x = 1..2; player brushes +X while jumping upward (+Y)
        List<CollisionObstacle> obstacles = List.of(
                CollisionObstacle.world(new Box3d(1, 0, -2, 2, 4, 2), CollisionObstacle.FACE_NEG_X)
        );
        Vec3d move = new Vec3d(0.2, 0.42, 0.0);
        CapsuleSweepResult res = CapsuleCollider.collide(
                new Vec3d(0.65, 1.0, 0.0), move, Vec3d.UP, Vec3d.UP,
                PLAYER_W, PLAYER_H, PLAYER_STEP, false, obstacles
        );
        assertFalse(res.grounded());
        assertTrue(res.movement().x() < move.x(), "Wall should block +X motion");
        assertEquals(move.y(), res.movement().y(), "Untouched jump Y must stay bit-exact");
    }

    @Test
    void tiledFloorWalkPromotesExposedFaceWithoutSeamSnag() {
        // Two adjacent floor blocks at y = [0,1] meeting at x = 0; only +Y is exposed
        List<CollisionObstacle> floor = List.of(
                CollisionObstacle.world(new Box3d(-1, 0, -1, 0, 1, 1), CollisionObstacle.FACE_POS_Y),
                CollisionObstacle.world(new Box3d(0, 0, -1, 1, 1, 1), CollisionObstacle.FACE_POS_Y)
        );
        Vec3d pos = new Vec3d(-0.5, 1.0, 0.0);
        for (int tick = 0; tick < 10; tick++) {
            CapsuleSweepResult res = CapsuleCollider.collide(
                    pos, new Vec3d(0.1, -0.08, 0.0), Vec3d.UP, Vec3d.UP,
                    PLAYER_W, PLAYER_H, PLAYER_STEP, true, floor
            );
            assertTrue(res.grounded());
            assertTrue(res.frameGrounded());
            assertEquals(0.1, res.movement().x(), 1.0E-4, "Should glide smoothly across floor seam");
            pos = pos.add(res.movement());
            assertTrue(pos.y() >= 1.0 - 1.0E-3 && pos.y() <= 1.0 + 0.01, "Feet should stay flat on y=1");
        }
    }

    @Test
    void stackedWallDoesNotHoistJumpingPlayerOnInternalSeams() {
        // Stack of 4 blocks forming a vertical wall at x=[1,2]; only -X is exposed (internal Y seams covered)
        List<CollisionObstacle> wall = new ArrayList<>();
        for (int y = 0; y < 4; y++) {
            wall.add(CollisionObstacle.world(new Box3d(1, y, -1, 2, y + 1, 1), CollisionObstacle.FACE_NEG_X));
        }
        Vec3d pos = new Vec3d(0.68, 0.5, 0.0);
        CapsuleSweepResult res = CapsuleCollider.collide(
                pos, new Vec3d(0.15, -0.08, 0.0), Vec3d.UP, Vec3d.UP,
                PLAYER_W, PLAYER_H, PLAYER_STEP, false, wall
        );
        assertFalse(res.grounded(), "Internal wall seam must never register as ground");
        assertEquals(-0.08, res.movement().y(), 1.0E-6, "Falling along a vertical wall must not be slowed");
    }

    @Test
    void tilted45DegreeShipDeckLandingAndStepUp() {
        Object shipToken = "ship-45";
        double angle = Math.toRadians(45.0);
        FrameTransform ship = rotatedZShip(shipToken, angle, 1.0);
        Vec3d shipUp = ship.localToWorldDirection(Vec3d.UP);
        Vec3d shipForward = ship.localToWorldDirection(new Vec3d(1, 0, 0));

        // Ship floor y=[0,1], plus a half-slab step at x=[1,2], y=[1,1.5]
        List<CollisionObstacle> obstacles = List.of(
                new CollisionObstacle(new Box3d(-2, 0, -2, 2, 1, 2), ship, CollisionObstacle.FACE_POS_Y),
                new CollisionObstacle(new Box3d(1, 1, -2, 2, 1.5, 2), ship, CollisionObstacle.ALL_FACES_EXPOSED)
        );

        // Start standing on the tilted deck just before the slab (local x=0.68, y=1.0)
        Vec3d localStart = new Vec3d(0.68, 1.0, 0.0);
        double cos = Math.cos(angle), sin = Math.sin(angle);
        Vec3d worldStart = new Vec3d(
                localStart.x() * cos - localStart.y() * sin,
                localStart.x() * sin + localStart.y() * cos,
                0.0
        );

        // Walk forward along the tilted ship deck into the 0.5-block slab while gravity pulls along -shipUp
        Vec3d move = shipForward.scale(0.25).add(shipUp.scale(-0.08));
        CapsuleSweepResult res = CapsuleCollider.collide(
                worldStart, move, shipUp, shipUp,
                PLAYER_W, PLAYER_H, PLAYER_STEP, true, obstacles
        );
        assertTrue(res.grounded(), "Must stay grounded after stepping onto tilted slab");
        assertEquals(shipToken, res.groundShip(), "Must report the ship stood on");
        Vec3d endLocal = ship.worldToLocalPoint(worldStart.add(res.movement()));
        assertTrue(endLocal.y() >= 1.48, "Should have stepped up onto y=1.5 slab, got localY=" + endLocal.y());
        assertTrue(endLocal.x() > 0.85, "Should have progressed forward onto slab, got localX=" + endLocal.x());
    }

    @Test
    void upsideDownCeilingStanding() {
        List<CollisionObstacle> ceiling = List.of(
                CollisionObstacle.world(new Box3d(-2, 4, -2, 2, 5, 2), CollisionObstacle.FACE_NEG_Y)
        );
        // Standing upside down at y=4, feet at y=4, head extending downward toward y=2.2
        Vec3d start = new Vec3d(0, 4.0, 0);
        CapsuleSweepResult res = CapsuleCollider.collide(
                start, new Vec3d(0.12, 0.08, 0.0), Vec3d.DOWN, Vec3d.DOWN,
                PLAYER_W, PLAYER_H, PLAYER_STEP, true, ceiling
        );
        assertTrue(res.grounded());
        assertTrue(res.frameGrounded());
        assertEquals(0.12, res.movement().x(), 1.0E-4);
        assertTrue(start.y() + res.movement().y() <= 4.0 + 1.0E-3);
    }

    @Test
    void stepAssistDoesNotEscalateOnFieldOnlyWallContact() {
        // Entity frameUp is world UP, but target fieldUp is pulling into a wall (-X normal).
        // Even if the wall registers as field-grounded, frameGrounded is false so step assist must NOT launch upward.
        List<CollisionObstacle> wall = List.of(
                CollisionObstacle.world(new Box3d(1, 0, -2, 2, 0.5, 2), CollisionObstacle.ALL_FACES_EXPOSED)
        );
        Vec3d fieldUp = new Vec3d(-1, 0, 0);
        CapsuleSweepResult res = CapsuleCollider.collide(
                new Vec3d(0.65, 0.0, 0.0),
                new Vec3d(0.2, 0.0, 0.0),
                Vec3d.UP, fieldUp,
                PLAYER_W, PLAYER_H, PLAYER_STEP,
                false, // not frame-grounded
                wall
        );
        assertTrue(res.grounded(), "Field-endorsed wall counts as grounded for landing detection");
        assertFalse(res.frameGrounded(), "Wall must NOT count as frame-grounded");
        assertEquals(0.0, res.movement().y(), 1.0E-6, "Must not step-escalate when not frame-grounded");
    }

    @Test
    void scaledShipDoesNotTunnelThroughThinPanel() {
        // 1/16-scale ship with a thin 0.1-block shipyard plating panel (0.00625 world blocks thick)
        Object tinyShip = "tiny-ship";
        double shipScale = 1.0 / 16.0;
        FrameTransform ship = rotatedZShip(tinyShip, 0.0, shipScale);
        List<CollisionObstacle> panel = List.of(
                new CollisionObstacle(new Box3d(-4, 0, -4, 4, 0.1, 4), ship, CollisionObstacle.FACE_POS_Y)
        );

        // 1/16-scale player falling fast toward the panel
        double tinyW = PLAYER_W * shipScale;
        double tinyH = PLAYER_H * shipScale;
        double panelTopWorldY = 0.1 * shipScale;
        Vec3d start = new Vec3d(0, panelTopWorldY + 0.05, 0);
        CapsuleSweepResult res = CapsuleCollider.collide(
                start, new Vec3d(0, -0.15, 0), Vec3d.UP, Vec3d.UP,
                tinyW, tinyH, PLAYER_STEP * shipScale, false, panel
        );
        assertTrue(res.grounded(), "Scaled player must collide with thin scaled panel instead of tunneling");
        assertEquals(tinyShip, res.groundShip());
        assertTrue(start.y() + res.movement().y() >= panelTopWorldY - 1.0E-4);
    }

    @Test
    void simultaneousTiltedShipAndWorldFloorCorner() {
        Object shipToken = "angled-wall-ship";
        FrameTransform ship = rotatedZShip(shipToken, Math.toRadians(30.0), 1.0);
        List<CollisionObstacle> obstacles = List.of(
                CollisionObstacle.world(new Box3d(-4, -1, -4, 4, 0, 4), CollisionObstacle.FACE_POS_Y),
                new CollisionObstacle(new Box3d(1, -1, -2, 2, 3, 2), ship, CollisionObstacle.ALL_FACES_EXPOSED)
        );
        Vec3d start = new Vec3d(0.5, 0.05, 0.0);
        CapsuleSweepResult res = CapsuleCollider.collide(
                start, new Vec3d(0.4, -0.08, 0.0), Vec3d.UP, Vec3d.UP,
                PLAYER_W, PLAYER_H, PLAYER_STEP, true, obstacles
        );
        assertTrue(res.grounded());
        Vec3d end = start.add(res.movement());
        assertTrue(end.y() >= -1.0E-3, "Must remain above world floor");
        // Verify final capsule fits cleanly without penetrating either obstacle
        assertTrue(CapsuleCollider.fits(end, Vec3d.UP, PLAYER_W, PLAYER_H, obstacles));
    }

    @Test
    void poseFitsRespectsRotatedHeadroom() {
        // Low ceiling 1.5 blocks above a wall when gravity pulls toward -X (so up is +X)
        List<CollisionObstacle> ceiling = List.of(
                CollisionObstacle.world(new Box3d(1.5, -2, -2, 2.5, 2, 2), CollisionObstacle.FACE_NEG_X)
        );
        Vec3d up = new Vec3d(1, 0, 0);
        // Crouching height (1.5) fits; standing height (1.8) does not
        assertTrue(CapsuleCollider.fits(new Vec3d(0, 0, 0), up, PLAYER_W, 1.45, ceiling));
        assertFalse(CapsuleCollider.fits(new Vec3d(0, 0, 0), up, PLAYER_W, PLAYER_H, ceiling));
    }

    @Test
    void worldEnvelopeMatchesVanillaAtAllCardinals() {
        Box3d down = CapsuleGeometry.worldEnvelope(Vec3d.ZERO, Vec3d.UP, PLAYER_W, PLAYER_H);
        assertEquals(-0.3, down.minX(), 1.0E-9);
        assertEquals(0.0, down.minY(), 1.0E-9);
        assertEquals(0.3, down.maxX(), 1.0E-9);
        assertEquals(1.8, down.maxY(), 1.0E-9);

        // Wide spider-like entity (width=1.4, height=0.9) never extends below feet
        Box3d spider = CapsuleGeometry.worldEnvelope(Vec3d.ZERO, new Vec3d(1, 0, 0), 1.4, 0.9);
        assertEquals(0.0, spider.minX(), 1.0E-9);
        assertEquals(0.9, spider.maxX(), 1.0E-9);
        assertEquals(-0.7, spider.minY(), 1.0E-9);
        assertEquals(0.7, spider.maxY(), 1.0E-9);
    }

    @Test
    void restingPinCancelsSmallTangentialCreepButAllowsKnockback() {
        Vec3d normal = new Vec3d(0, Math.cos(Math.toRadians(30)), Math.sin(Math.toRadians(30))).normalize();
        // Pure small downward gravity pull on a 30° slope -> pinned strictly along normal
        Vec3d gravityCreep = new Vec3d(0, -0.08, 0);
        Vec3d pinned = CapsuleCollider.applyRestingPin(gravityCreep, normal, 0.15);
        assertEquals(0.0, pinned.rejectFrom(normal).length(), 1.0E-9);

        // Strong knockback above 0.15 -> preserved
        Vec3d knockback = new Vec3d(0.4, -0.08, 0.0);
        Vec3d kept = CapsuleCollider.applyRestingPin(knockback, normal, 0.15);
        assertEquals(knockback, kept);
    }
}
