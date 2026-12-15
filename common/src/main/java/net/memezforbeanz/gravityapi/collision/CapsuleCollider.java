package net.memezforbeanz.gravityapi.collision;

import java.util.List;
import org.jetbrains.annotations.Nullable;

/**
 * Pure-Java rotation-invariant capsule collision engine for arbitrary-angle gravity.
 * <p>
 * Entities are represented as 1..3 spheres stacked along their gravity-frame {@code up} vector.
 * Because spheres are invariant under rotation, world terrain and arbitrarily tilted/scaled
 * Valkyrien Skies ships resolve together in one unified obstacle list without axis-aligned
 * bounding box limitations.
 * <p>
 * Adapted for VS Gravity in December 2026 under GPL-3.0.
 */
public final class CapsuleCollider {
    public static final double SKIN = 1.0E-4;
    public static final double GROUND_NORMAL_DOT = 0.55;
    private static final int MAX_DEPENETRATION_ITERATIONS = 12;
    private static final int MAX_SUBSTEPS = 256;
    private static final double SUPPORT_ALIGN_MIN = 0.4;
    private static final double REST_TOLERANCE = 0.021;

    private static final Vec3d[] FACE_NORMALS = {
            new Vec3d(-1, 0, 0),
            new Vec3d(1, 0, 0),
            new Vec3d(0, -1, 0),
            new Vec3d(0, 1, 0),
            new Vec3d(0, 0, -1),
            new Vec3d(0, 0, 1)
    };

    private CapsuleCollider() {
    }

    private static final class ContactAccumulator {
        boolean touched = false;
        boolean grounded = false;
        boolean frameGrounded = false;
        double bestGroundDot = 0.0;
        double bestFrameDot = 0.0;
        @Nullable Vec3d groundNormal = null;
        @Nullable Vec3d frameGroundNormal = null;
        @Nullable Object groundShip = null;
    }

    /**
     * Sweep a capsule from {@code start} by world-space {@code movement} against {@code obstacles}.
     *
     * @param start            entity feet position in world space
     * @param movement         intended world-space displacement
     * @param frameUp          unit world-space up vector of the entity's current gravity frame
     * @param fieldUp          unit world-space up vector of the target gravity field (may equal {@code frameUp})
     * @param width            entity bounding box width
     * @param height           entity bounding box height
     * @param stepHeight       entity step-up height (e.g. 0.6 for players)
     * @param wasFrameGrounded whether the entity was grounded in its own frame on the previous tick
     * @param obstacles        unified list of world, ship, and solid-entity collision boxes
     */
    public static CapsuleSweepResult collide(
            Vec3d start,
            Vec3d movement,
            Vec3d frameUp,
            Vec3d fieldUp,
            double width,
            double height,
            double stepHeight,
            boolean wasFrameGrounded,
            List<CollisionObstacle> obstacles
    ) {
        if (obstacles.isEmpty()) {
            return CapsuleSweepResult.unobstructed(movement);
        }

        Vec3d up = frameUp.normalize();
        Vec3d gravUp = fieldUp.lengthSq() > 1.0E-12 ? fieldUp.normalize() : up;
        double radius = CapsuleGeometry.radius(width);
        double effHeight = CapsuleGeometry.effectiveHeight(height, radius);
        double[] offsets = CapsuleGeometry.sphereOffsets(effHeight, radius);

        ContactAccumulator state = new ContactAccumulator();
        Vec3d correction = sweep(start, movement, up, gravUp, radius, offsets, obstacles, state);

        if (!state.touched) {
            return CapsuleSweepResult.unobstructed(movement);
        }

        Vec3d achieved = movement.add(correction);

        // Step assist: retry blocked lateral walking as lift -> move -> settle along frameUp.
        // Strictly gated on wasFrameGrounded (never field-only wall contacts) and non-rising motion.
        double bodyScale = CapsuleGeometry.bodyScale(effHeight);
        double effectiveStep = stepHeight * bodyScale;
        if (wasFrameGrounded && effectiveStep > 1.0E-4 && movement.dot(up) < 0.05 * bodyScale) {
            Vec3d intendedTangent = movement.rejectFrom(up);
            double intendedLen = intendedTangent.length();
            if (intendedLen > 1.0E-5) {
                Vec3d achievedTangent = achieved.rejectFrom(up);
                double achievedAlong = achievedTangent.dot(intendedTangent) / intendedLen;
                if (achievedAlong < intendedLen * 0.9) {
                    ContactAccumulator stepState = new ContactAccumulator();
                    Vec3d liftVec = up.scale(effectiveStep);
                    Vec3d lifted = start.add(liftVec)
                            .add(sweep(start, liftVec, up, gravUp, radius, offsets, obstacles, stepState));

                    Vec3d movedUp = lifted.add(intendedTangent)
                            .add(sweep(lifted, intendedTangent, up, gravUp, radius, offsets, obstacles, stepState));

                    double downExtra = Math.max(0.0, -movement.dot(up));
                    Vec3d dropVec = up.scale(-(effectiveStep + downExtra + SKIN * 2.0));
                    Vec3d settled = movedUp.add(dropVec)
                            .add(sweep(movedUp, dropVec, up, gravUp, radius, offsets, obstacles, stepState));

                    Vec3d stepMovement = settled.sub(start);
                    Vec3d stepTangent = stepMovement.rejectFrom(up);
                    if (stepState.frameGrounded
                            && stepTangent.length() > achievedTangent.length() + 0.01 * bodyScale) {
                        achieved = stepMovement;
                        state.grounded = state.grounded || stepState.grounded;
                        state.frameGrounded = state.frameGrounded || stepState.frameGrounded;
                        if (state.groundShip == null && stepState.groundShip != null) {
                            state.groundShip = stepState.groundShip;
                        }
                        if (stepState.bestGroundDot > state.bestGroundDot) {
                            state.bestGroundDot = stepState.bestGroundDot;
                            state.groundNormal = stepState.groundNormal;
                        }
                        if (stepState.bestFrameDot > state.bestFrameDot) {
                            state.bestFrameDot = stepState.bestFrameDot;
                            state.frameGroundNormal = stepState.frameGroundNormal;
                        }
                    }
                }
            }
        }

        return new CapsuleSweepResult(
                achieved,
                state.grounded,
                state.frameGrounded,
                state.groundNormal,
                state.frameGroundNormal,
                state.groundShip
        );
    }

    /**
     * Test whether a capsule with the given dimensions fits at {@code feetPos} without penetrating
     * any obstacle beyond resting tolerance (used for pose transitions such as uncrouching).
     */
    public static boolean fits(
            Vec3d feetPos,
            Vec3d frameUp,
            double width,
            double height,
            List<CollisionObstacle> obstacles
    ) {
        if (obstacles.isEmpty()) {
            return true;
        }
        Vec3d up = frameUp.normalize();
        double radius = CapsuleGeometry.radius(width);
        double effHeight = CapsuleGeometry.effectiveHeight(height, radius);
        double[] offsets = CapsuleGeometry.sphereOffsets(effHeight, radius);
        double testRadius = Math.max(0.005, radius - REST_TOLERANCE);

        for (double offset : offsets) {
            Vec3d worldCenter = feetPos.add(up.scale(offset));
            FrameTransform lastTransform = null;
            Vec3d localCenter = worldCenter;
            double scale = 1.0;
            for (CollisionObstacle obstacle : obstacles) {
                if (obstacle.transform() != lastTransform) {
                    lastTransform = obstacle.transform();
                    localCenter = lastTransform != null ? lastTransform.worldToLocalPoint(worldCenter) : worldCenter;
                    scale = lastTransform != null ? lastTransform.worldToLocalScale() : 1.0;
                }
                double scaledRadius = testRadius * scale;
                Vec3d closest = obstacle.localBox().clampPoint(localCenter);
                double distSq = localCenter.sub(closest).lengthSq();
                if (distSq < scaledRadius * scaledRadius) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Whether the capsule at {@code to} penetrates, beyond resting tolerance, an obstacle it did not
     * already penetrate at {@code from}.
     */
    public static boolean overlapsAnythingNew(
            Vec3d from,
            Vec3d to,
            Vec3d frameUp,
            double width,
            double height,
            List<CollisionObstacle> obstacles
    ) {
        for (CollisionObstacle obstacle : obstacles) {
            List<CollisionObstacle> single = List.of(obstacle);
            if (!fits(to, frameUp, width, height, single) && fits(from, frameUp, width, height, single)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Returns true if any capsule sphere at {@code feetPos} penetrates {@code box} (world-space)
     * deeper than {@code minDepth}. Useful for filtering initially-overlapping entity obstacles.
     */
    public static boolean overlapsBox(
            Vec3d feetPos,
            Vec3d frameUp,
            double width,
            double height,
            Box3d worldBox,
            double minDepth
    ) {
        Vec3d up = frameUp.normalize();
        double radius = CapsuleGeometry.radius(width);
        double effHeight = CapsuleGeometry.effectiveHeight(height, radius);
        double[] offsets = CapsuleGeometry.sphereOffsets(effHeight, radius);
        double r = Math.max(0.0, radius - minDepth);
        double rSq = r * r;
        for (double offset : offsets) {
            Vec3d center = feetPos.add(up.scale(offset));
            Vec3d closest = worldBox.clampPoint(center);
            if (center.sub(closest).lengthSq() < rSq) {
                return true;
            }
        }
        return false;
    }

    /**
     * Strip sub-threshold tangential creep from a grounded, idle entity's world movement so a
     * sphere stack resting on a tilted surface stays still instead of creeping downhill.
     *
     * @param worldMovement intended world-space movement
     * @param surfaceNormal unit world-space normal of the stood-on surface
     * @param maxPinSpeed   tangential speed ceiling below which drift is zeroed (e.g. 0.15)
     * @return pinned movement (only the normal component remains when tangential speed is below ceiling)
     */
    public static Vec3d applyRestingPin(Vec3d worldMovement, Vec3d surfaceNormal, double maxPinSpeed) {
        Vec3d normal = surfaceNormal.normalize();
        Vec3d tangent = worldMovement.rejectFrom(normal);
        if (tangent.lengthSq() <= maxPinSpeed * maxPinSpeed) {
            return normal.scale(worldMovement.dot(normal));
        }
        return worldMovement;
    }

    private static Vec3d sweep(
            Vec3d start,
            Vec3d movement,
            Vec3d up,
            Vec3d gravUp,
            double radius,
            double[] offsets,
            List<CollisionObstacle> obstacles,
            ContactAccumulator state
    ) {
        Vec3d correction = depenetrate(start, up, gravUp, radius, offsets, obstacles, state).sub(start);

        double length = movement.length();
        if (length < 1.0E-7) {
            return correction;
        }

        int substeps = (int) Math.ceil(length / (radius * 0.5));
        if (substeps < 1) {
            substeps = 1;
        } else if (substeps > MAX_SUBSTEPS) {
            substeps = MAX_SUBSTEPS;
        }

        // Compute each substep from start + movement * (i/n) + correction so untouched axes
        // accumulate exactly zero floating-point drift.
        for (int i = 1; i <= substeps; i++) {
            double fraction = (double) i / (double) substeps;
            Vec3d target = start.add(movement.scale(fraction)).add(correction);
            Vec3d resolved = depenetrate(target, up, gravUp, radius, offsets, obstacles, state);
            Vec3d delta = resolved.sub(target);
            if (delta.x() != 0.0 || delta.y() != 0.0 || delta.z() != 0.0) {
                correction = correction.add(delta);
            }
        }
        return correction;
    }

    private static Vec3d depenetrate(
            Vec3d pos,
            Vec3d up,
            Vec3d gravUp,
            double radius,
            double[] offsets,
            List<CollisionObstacle> obstacles,
            ContactAccumulator state
    ) {
        for (int iter = 0; iter < MAX_DEPENETRATION_ITERATIONS; iter++) {
            double worstDepth = 0.0;
            Vec3d worstNormal = null;
            CollisionObstacle worstObstacle = null;
            Vec3d worstLocalCenter = null;

            for (double offset : offsets) {
                Vec3d worldCenter = pos.add(up.scale(offset));
                // Obstacles come grouped by ship: transform the sphere once per ship, not per box
                FrameTransform transform = null;
                Vec3d localCenter = worldCenter;
                double scale = 1.0;

                for (CollisionObstacle obstacle : obstacles) {
                    if (obstacle.transform() != transform) {
                        transform = obstacle.transform();
                        localCenter = transform != null ? transform.worldToLocalPoint(worldCenter) : worldCenter;
                        scale = transform != null ? transform.worldToLocalScale() : 1.0;
                    }
                    double scaledRadius = radius * scale;

                    Box3d box = obstacle.localBox();
                    Vec3d closest = box.clampPoint(localCenter);
                    Vec3d diff = localCenter.sub(closest);
                    double distSq = diff.lengthSq();

                    if (distSq >= scaledRadius * scaledRadius) {
                        continue;
                    }

                    if (distSq < 1.0E-12) {
                        if (box.contains(localCenter)) {
                            int faceIdx = nearestFaceIndex(localCenter, box);
                            double faceDist = faceDistance(localCenter, box, faceIdx);
                            double depth = radius + faceDist / scale;
                            if (depth > worstDepth) {
                                worstDepth = depth;
                                worstNormal = toWorldDirection(FACE_NORMALS[faceIdx], transform);
                                worstObstacle = obstacle;
                                worstLocalCenter = localCenter;
                            }
                        }
                        continue;
                    }

                    double dist = Math.sqrt(distSq);
                    double depth = (scaledRadius - dist) / scale;
                    if (depth > worstDepth) {
                        worstDepth = depth;
                        worstNormal = toWorldDirection(diff.scale(1.0 / dist), transform);
                        worstObstacle = obstacle;
                        worstLocalCenter = localCenter;
                    }
                }
            }

            if (worstNormal == null) {
                break;
            }

            state.touched = true;

            Vec3d pushDir = worstNormal;
            double pushLen = worstDepth + SKIN;
            double upDot = Math.max(worstNormal.dot(up), worstNormal.dot(gravUp));

            // Promote floor edge/corner contacts onto an exposed upward-facing support face so flat
            // tiled surfaces feel seamless without snagging on internal block seams.
            Vec3d promoted = findExposedSupportFace(
                    worstLocalCenter, worstObstacle.localBox(), worstObstacle.transform(),
                    up, gravUp, worstObstacle.exposedFaceMask()
            );
            if (promoted != null) {
                double promotedUpDot = Math.max(promoted.dot(up), promoted.dot(gravUp));
                double align = worstNormal.dot(promoted);
                if (promotedUpDot > GROUND_NORMAL_DOT && align > SUPPORT_ALIGN_MIN) {
                    pushDir = promoted;
                    pushLen = worstDepth / align + SKIN;
                    upDot = promotedUpDot;
                }
            }

            pos = pos.add(pushDir.scale(pushLen));

            if (upDot > GROUND_NORMAL_DOT) {
                state.grounded = true;
                if (worstObstacle.transform() != null && worstObstacle.transform().owner() != null) {
                    state.groundShip = worstObstacle.transform().owner();
                }
                if (upDot > state.bestGroundDot) {
                    state.bestGroundDot = upDot;
                    state.groundNormal = pushDir;
                }
            }

            double frameDot = pushDir.dot(up);
            if (frameDot > GROUND_NORMAL_DOT) {
                state.frameGrounded = true;
                if (frameDot > state.bestFrameDot) {
                    state.bestFrameDot = frameDot;
                    state.frameGroundNormal = pushDir;
                }
            }
        }
        return pos;
    }

    @Nullable
    private static Vec3d findExposedSupportFace(
            Vec3d localCenter,
            Box3d box,
            @Nullable FrameTransform transform,
            Vec3d up,
            Vec3d gravUp,
            int exposedMask
    ) {
        Vec3d best = null;
        double bestDot = 0.0;
        for (int i = 0; i < 6; i++) {
            if ((exposedMask & (1 << i)) == 0) {
                continue;
            }
            double beyond = switch (i) {
                case 0 -> box.minX() - localCenter.x();
                case 1 -> localCenter.x() - box.maxX();
                case 2 -> box.minY() - localCenter.y();
                case 3 -> localCenter.y() - box.maxY();
                case 4 -> box.minZ() - localCenter.z();
                default -> localCenter.z() - box.maxZ();
            };
            if (beyond <= 0.0) {
                continue;
            }
            Vec3d worldNormal = toWorldDirection(FACE_NORMALS[i], transform);
            double dot = Math.max(worldNormal.dot(up), worldNormal.dot(gravUp));
            if (dot > bestDot) {
                bestDot = dot;
                best = worldNormal;
            }
        }
        return best;
    }

    private static Vec3d toWorldDirection(Vec3d localDir, @Nullable FrameTransform transform) {
        if (transform == null) {
            return localDir;
        }
        return transform.localToWorldDirection(localDir).normalize();
    }

    private static int nearestFaceIndex(Vec3d p, Box3d box) {
        int best = 0;
        double bestDist = faceDistance(p, box, 0);
        for (int i = 1; i < 6; i++) {
            double d = faceDistance(p, box, i);
            if (d < bestDist) {
                bestDist = d;
                best = i;
            }
        }
        return best;
    }

    private static double faceDistance(Vec3d p, Box3d box, int face) {
        return switch (face) {
            case 0 -> p.x() - box.minX();
            case 1 -> box.maxX() - p.x();
            case 2 -> p.y() - box.minY();
            case 3 -> box.maxY() - p.y();
            case 4 -> p.z() - box.minZ();
            default -> box.maxZ() - p.z();
        };
    }
}
