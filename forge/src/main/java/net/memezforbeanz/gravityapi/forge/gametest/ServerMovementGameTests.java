package net.memezforbeanz.gravityapi.forge.gametest;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.UUID;
import java.util.function.Consumer;
import net.memezforbeanz.gravityapi.GravityAPI;
import net.memezforbeanz.gravityapi.api.RotationParameters;
import net.memezforbeanz.gravityapi.api.GravityChangerAPI;
import net.memezforbeanz.gravityapi.api.GravityDirection;
import net.memezforbeanz.gravityapi.capabilities.GravityCapabilityImpl;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Real movement packets through the server's handler, for players under tilted gravity. Run with
 * {@code ./gradlew :forge:runGameTest -PwithoutVS2}; left out of the published jar.
 */
@GameTestHolder(GravityAPI.MODID)
@PrefixGameTestTemplate(false)
public final class ServerMovementGameTests {
    private static final String EMPTY = "gametest_empty";
    private static final Vec3 LEANING = new Vec3(-1, -1, 0);
    private static final Vec3 LEANING_OTHER_WAY = new Vec3(0.5, -1, 0.4);

    private ServerMovementGameTests() {
    }

    /** The client's frame and the server's differ: the replayed movement must not turn by the difference. */
    @GameTest(template = EMPTY)
    public static void replayUsesOneFrame(GameTestHelper helper) {
        withPlayer(helper, player -> {
            setOwnGravity(player, LEANING);
            reportClientFrame(player, LEANING_OTHER_WAY);
            Vec3 start = helper.absoluteVec(new Vec3(5.5, 5, 5.5));
            Vec3 delta = new Vec3(0.3, 0.1, -0.2);
            player.absMoveTo(start.x, start.y, start.z);
            sendMove(player, start.add(delta));
            assertClose(delta, player.replayed, "replayed movement");
            assertClose(start.add(delta), player.position(), "position after the packet");
        });
    }

    /** The replay's frame ends with the packet: afterwards the server's own gravity is back. */
    @GameTest(template = EMPTY)
    public static void replayFrameEndsWithThePacket(GameTestHelper helper) {
        withPlayer(helper, player -> {
            setOwnGravity(player, LEANING);
            reportClientFrame(player, LEANING_OTHER_WAY);
            Vec3 start = helper.absoluteVec(new Vec3(5.5, 5, 5.5));
            player.absMoveTo(start.x, start.y, start.z);
            sendMove(player, start.add(0.1, 0, 0));
            assertClose(LEANING.normalize(), GravityChangerAPI.getGravityDirectionVec(player).getVector(), "own gravity");
        });
    }

    /** A tilted capsule's bounding box reaches into a block its body clears: the move must stand. */
    @GameTest(template = EMPTY)
    public static void moveBesideASlopeIsAccepted(GameTestHelper helper) {
        withPlayer(helper, player -> {
            setOwnGravity(player, LEANING);
            BlockPos block = new BlockPos(6, 4, 5);
            helper.setBlock(block, Blocks.STONE);
            Vec3 corner = Vec3.atLowerCornerOf(helper.absolutePos(block));
            Vec3 end = corner.add(-1.1, 0.9, 0.5);
            Vec3 start = end.add(0, 0.4, 0);
            player.absMoveTo(start.x, start.y, start.z);
            sendMove(player, end);
            if (!player.getBoundingBox().intersects(new net.minecraft.world.phys.AABB(helper.absolutePos(block)))) {
                helper.fail("The box must reach into the block, or this tests nothing");
            }
            assertClose(end, player.position(), "position beside the block");
        });
    }

    /** The relaxed check still stops a player from moving into a block. */
    @GameTest(template = EMPTY)
    public static void moveIntoABlockIsRejected(GameTestHelper helper) {
        withPlayer(helper, player -> {
            setOwnGravity(player, LEANING);
            BlockPos block = new BlockPos(6, 4, 5);
            helper.setBlock(block, Blocks.STONE);
            Vec3 end = Vec3.atCenterOf(helper.absolutePos(block));
            Vec3 start = end.add(0, 2, 0);
            player.absMoveTo(start.x, start.y, start.z);
            sendMove(player, end);
            assertClose(start, player.position(), "position after a rejected move");
        });
    }

    /** The server places a player's eyes where the client has them. */
    @GameTest(template = EMPTY)
    public static void eyesFollowTheClientFrame(GameTestHelper helper) {
        withPlayer(helper, player -> {
            setOwnGravity(player, LEANING);
            reportClientFrame(player, LEANING_OTHER_WAY);
            GravityDirection reported = GravityDirection.shipRelative(LEANING_OTHER_WAY);
            Vec3 eye = reported.vecPlayerToWorld(new Vec3(0, player.getEyeHeight(), 0));
            assertClose(player.position().add(eye), player.getEyePosition(), "eye position");
            assertClose(reported.vecPlayerToWorld(Vec3.directionFromRotation(player.getXRot(), player.getYRot())),
                    player.getLookAngle(), "look direction");
        });
    }

    /** With no altered gravity around, a client can't claim some to slip past the movement checks. */
    @GameTest(template = EMPTY)
    public static void implausibleClientFrameIsIgnored(GameTestHelper helper) {
        withPlayer(helper, player -> {
            reportClientFrame(player, LEANING);
            GravityCapabilityImpl gravity = GravityChangerAPI.getGravityComponent(player);
            gravity.beginMovementReplay();
            boolean relaxed = gravity.shouldRelaxMoveValidation();
            GravityDirection used = GravityChangerAPI.getAuthoritativeGravityDirection(player);
            gravity.endMovementReplay();
            if (relaxed || !used.equals(GravityDirection.DOWN)) {
                helper.fail("The server took the client's word for tilted gravity");
            }
        });
    }

    /** A malformed frame must not reach the collision checks, where NaN passes for "no overlap". */
    @GameTest(template = EMPTY)
    public static void malformedClientFrameIsDropped(GameTestHelper helper) {
        withPlayer(helper, player -> {
            setOwnGravity(player, LEANING);
            reportClientFrame(player, new Vec3(Double.NaN, -1, 0));
            assertClose(LEANING.normalize(),
                    GravityChangerAPI.getAuthoritativeGravityDirection(player).getVector(), "frame after a NaN report");
        });
    }

    /** Standing on a 1.5-tall wall under slightly tilted gravity: no sinking in and popping out. */
    @GameTest(template = EMPTY)
    public static void standsStillOnAWallTop(GameTestHelper helper) {
        withPlayer(helper, player -> {
            setOwnGravity(player, new Vec3(-0.0875, -1, 0));
            BlockPos block = new BlockPos(6, 4, 5);
            helper.setBlock(block, Blocks.COBBLESTONE_WALL);
            Vec3 top = Vec3.atLowerCornerOf(helper.absolutePos(block)).add(0.5, 1.5, 0.5);
            player.absMoveTo(top.x, top.y + 0.01, top.z);
            for (int tick = 0; tick < 20; tick++) {
                player.move(MoverType.SELF, new Vec3(0, -0.0784, 0));
                if (Math.abs(player.getY() - top.y) > 0.03) {
                    helper.fail("Feet at " + (player.getY() - top.y) + " from the wall's top on move " + tick);
                }
            }
        });
    }

    private static void setOwnGravity(ServerPlayer player, Vec3 down) {
        GravityCapabilityImpl gravity = GravityChangerAPI.getGravityComponent(player);
        gravity.applyGravityDirectionEffect(GravityDirection.shipRelative(down), RotationParameters.getDefault(), 100);
        gravity.settleNow();
        assertClose(down.normalize(), gravity.getCurrentGravityDirection().getVector(), "gravity set up for the test");
    }

    private static void reportClientFrame(ServerPlayer player, Vec3 down) {
        GravityChangerAPI.getGravityComponent(player).getFrameState()
                .recordClientFrame(GravityDirection.shipRelative(down), player.level().getGameTime());
    }

    private static void sendMove(ServerPlayer player, Vec3 to) {
        player.connection.resetPosition();
        player.connection.handleMovePlayer(new ServerboundMovePlayerPacket.Pos(to.x, to.y, to.z, false));
    }

    private static void assertClose(Vec3 expected, Vec3 actual, String what) {
        // Negated so that NaN fails
        if (actual == null || !(expected.distanceTo(actual) <= 1.0E-3)) {
            throw new net.minecraft.gametest.framework.GameTestAssertException(
                    "Wrong " + what + ": expected " + expected + ", got " + actual);
        }
    }

    private static void withPlayer(GameTestHelper helper, Consumer<MoveRecordingPlayer> test) {
        ServerLevel level = helper.getLevel();
        MoveRecordingPlayer player = new MoveRecordingPlayer(level);
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        new ServerGamePacketListenerImpl(level.getServer(), connection, player);
        Vec3 spawn = helper.absoluteVec(new Vec3(5.5, 5, 5.5));
        player.absMoveTo(spawn.x, spawn.y, spawn.z);
        level.addNewPlayer(player);
        try {
            player.setGameMode(GameType.SURVIVAL);
            player.tickCount = 1; // the handler's first-tick reset has run
            test.accept(player);
        } finally {
            level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
        }
        helper.succeed();
    }

    /** Notes the world movement the server's replay made, before the handler moves the player to the packet's position. */
    private static final class MoveRecordingPlayer extends ServerPlayer {
        private Vec3 replayed = null;

        private MoveRecordingPlayer(ServerLevel level) {
            super(level.getServer(), level, new GameProfile(UUID.randomUUID(), "gravity-test"));
        }

        @Override
        public void move(MoverType type, Vec3 movement) {
            Vec3 before = this.position();
            super.move(type, movement);
            this.replayed = this.position().subtract(before);
        }
    }
}
