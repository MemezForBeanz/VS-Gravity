package net.memezforbeanz.gravityapi.mixin.rotation.rail;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.memezforbeanz.gravityapi.api.GravityChangerAPI;
import net.memezforbeanz.gravityapi.placement.CubeRotation;
import net.memezforbeanz.gravityapi.rotation.CartFrame;
import net.memezforbeanz.gravityapi.rotation.RailFrame;
import net.memezforbeanz.gravityapi.rotation.RotationLookup;
import net.memezforbeanz.gravityapi.util.VelocityFrames;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Minecarts ride rails on walls and ceilings: vanilla's track code in the rail's frame (CartFrame). */
@Mixin(AbstractMinecart.class)
public abstract class RotationMinecartMixin extends Entity {
    @Shadow private boolean onRails;
    @Shadow protected abstract void moveAlongTrack(BlockPos pos, BlockState state);
    @Shadow public abstract void activateMinecart(int x, int y, int z, boolean powered);

    private RotationMinecartMixin(EntityType<?> type, Level level) { super(type, level); }

    // ---- rail discovery in tick ----

    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/vehicle/AbstractMinecart;moveAlongTrack(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)V"))
    private void gravityapi$track(AbstractMinecart cart, BlockPos rail, BlockState state, Operation<Void> original) {
        CubeRotation r = RotationLookup.get(level(), rail);
        net.memezforbeanz.gravityapi.util.CartDebug.log(this, "track", "rail={} rot={} cell={} pos={}", rail, r, blockPosition(), position());
        if (r == null) {
            // An ordinary rail owns its cart too: its own grid's down, whatever field it is in
            gravityapi$carryMomentum(GRID);
            gravityapi$attach(Direction.DOWN);
            gravityapi$fieldPull(Direction.DOWN);
            original.call(cart, rail, state);
            return;
        }
        BlockPos cell = blockPosition();
        if (CartFrame.rides(cell, rail, r)) { gravityapi$framed(rail, r, state, () -> original.call(cart, rail, state)); return; }
        BlockPos other = CartFrame.rotatedRail(level(), cell, position());
        if (other != null) {
            BlockState otherState = level().getBlockState(other);
            gravityapi$framed(other, RotationLookup.get(level(), other), otherState, () -> original.call(cart, other, otherState));
        } else gravityapi$derail();
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/vehicle/AbstractMinecart;comeOffTrack()V"))
    private void gravityapi$offTrack(AbstractMinecart cart, Operation<Void> original) {
        // On a rail but told not to use it (Forge canUseRail): respect that.
        if (onRails) { original.call(cart); return; }
        BlockPos rail = CartFrame.rotatedRail(level(), blockPosition(), position());
        if (rail == null) {
            // Off every rail: default behaviour once the rail gravity's short hold runs out (it bridges the small gaps
            // where differently oriented rails meet)
            original.call(cart);
            return;
        }
        BlockState state = level().getBlockState(rail);
        onRails = true;
        gravityapi$framed(rail, RotationLookup.get(level(), rail), state, () -> moveAlongTrack(rail, state));
        if (state.is(Blocks.ACTIVATOR_RAIL)) {
            activateMinecart(rail.getX(), rail.getY(), rail.getZ(), state.getValue(PoweredRailBlock.POWERED));
        }
    }

    private void gravityapi$derail() {
        onRails = false;
        ((AbstractMinecartInvoker) this).gravityapi$comeOffTrack();
    }

    private void gravityapi$framed(BlockPos rail, CubeRotation r, BlockState state, Runnable track) {
        // The cart (and so its rider) stands on the rail's surface: rendering, camera and off-track falls follow.
        gravityapi$carryMomentum(r);
        gravityapi$attach(r.apply(Direction.DOWN));
        gravityapi$fieldPull(r.apply(Direction.DOWN));
        CartFrame.run((AbstractMinecart) (Object) this, rail, r, state, track);
    }

    @org.spongepowered.asm.mixin.Unique private static final CubeRotation GRID = CubeRotation.of(net.minecraft.world.level.block.Rotation.NONE);
    @org.spongepowered.asm.mixin.Unique private CubeRotation gravityapi$lastRail;
    @org.spongepowered.asm.mixin.Unique private int gravityapi$lastRailTick = -100;

    /**
     * Crossing from one plane's rail to another's (round the edge of a planetoid face), the cart's momentum turns
     * with the track: what ran along the old rail runs along the new one, instead of hitting it side-on.
     */
    private void gravityapi$carryMomentum(CubeRotation rail) {
        if (level().isClientSide) return;
        if (gravityapi$lastRail != null && tickCount - gravityapi$lastRailTick <= 4) {
            // Turn about the hinge between the two surfaces (old up to new up), whatever yaw each rail was placed with
            Direction oldUp = gravityapi$lastRail.apply(Direction.UP), newUp = rail.apply(Direction.UP);
            if (oldUp.getAxis() != newUp.getAxis()) {
                Vec3 grid = VelocityFrames.fromFieldFrame(this, getDeltaMovement());
                org.joml.Vector3d turned = new org.joml.Quaterniond()
                        .rotationTo(oldUp.getStepX(), oldUp.getStepY(), oldUp.getStepZ(), newUp.getStepX(), newUp.getStepY(), newUp.getStepZ())
                        .transform(new org.joml.Vector3d(grid.x, grid.y, grid.z));
                setDeltaMovement(VelocityFrames.inFieldFrame(this, new Vec3(turned.x, turned.y, turned.z)));
            }
        }
        gravityapi$lastRail = rail;
        gravityapi$lastRailTick = tickCount;
    }

    /**
     * On a rail, gravity only moves the cart: vanilla's step along the rail's own down (added in tick before the
     * track) is replaced by the surrounding field's pull, so a planetoid draws carts toward its core along the track.
     */
    private void gravityapi$fieldPull(Direction railDown) {
        if (level().isClientSide || isNoGravity() || !net.memezforbeanz.gravityapi.api.GravityFields.hasFields(level())) return;
        Vec3 world = position();
        Object ship = net.memezforbeanz.gravityapi.compat.vs2.VS2Helper.getShipAtBlock(level(), blockPosition());
        org.joml.Quaterniond shipToWorld = null;
        if (ship != null) {
            shipToWorld = net.memezforbeanz.gravityapi.compat.vs2.VS2Helper.getPlacementShipRotation(ship);
            Vec3 converted = net.memezforbeanz.gravityapi.compat.vs2.VS2Helper.shipToWorldPosition(level(), blockPosition(), position());
            if (shipToWorld == null || converted == null) return;
            world = converted;
        }
        Vec3 field = net.memezforbeanz.gravityapi.api.GravityFields.fieldAcceleration(level(), world);
        if (field == null || field.lengthSqr() < 1.0E-8) return;
        Vec3 pull = field.normalize();
        if (shipToWorld != null) {
            org.joml.Vector3d grid = new org.joml.Quaterniond(shipToWorld).conjugate().transform(new org.joml.Vector3d(pull.x, pull.y, pull.z));
            pull = new Vec3(grid.x, grid.y, grid.z);
        }
        double step = (isInWater() ? 0.005 : 0.04) * GravityChangerAPI.getGravityStrength(this);
        Vec3 replaced = pull.subtract(Vec3.atLowerCornerOf(railDown.getNormal())).scale(step);
        Vec3 grid = VelocityFrames.fromFieldFrame(this, getDeltaMovement()).add(replaced);
        setDeltaMovement(VelocityFrames.inFieldFrame(this, grid));
    }

    private void gravityapi$attach(Direction down) {
        if (level().isClientSide) return;
        GravityChangerAPI.getGravityComponent(this).applyRailGravity(down);
        // Attaching: take the rail's gravity now and without the flip, whose pivot would swing the cart off the track.
        var gravity = GravityChangerAPI.getGravityDirectionVec(this);
        if (GravityChangerAPI.getGravityDirection(this) != down || !gravity.isCardinal()) GravityChangerAPI.settleGravityNow(this);
    }

    /** Vanilla searches for an exit above the cart in its grid; under other gravity that is into the support. */
    @org.spongepowered.asm.mixin.injection.Inject(method = "getDismountLocationForPassenger", at = @At("HEAD"), cancellable = true)
    private void gravityapi$dismountOnCart(net.minecraft.world.entity.LivingEntity passenger,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Vec3> cir) {
        if (GravityChangerAPI.getGravityDirection(this) != Direction.DOWN) cir.setReturnValue(position());
    }

    // ---- yaw: heading from the displacement in the cart's own gravity plane ----

    @WrapOperation(method = "tick", at = @At(value = "FIELD", opcode = org.objectweb.asm.Opcodes.GETFIELD, target = "Lnet/minecraft/world/entity/vehicle/AbstractMinecart;xo:D"))
    private double gravityapi$localXo(AbstractMinecart cart, Operation<Double> original) {
        Vec3 local = gravityapi$localStep(original.call(cart), yo, zo);
        return local == null ? original.call(cart) : getX() + local.x;
    }

    @WrapOperation(method = "tick", at = @At(value = "FIELD", opcode = org.objectweb.asm.Opcodes.GETFIELD, target = "Lnet/minecraft/world/entity/vehicle/AbstractMinecart;zo:D"))
    private double gravityapi$localZo(AbstractMinecart cart, Operation<Double> original) {
        Vec3 local = gravityapi$localStep(xo, yo, original.call(cart));
        return local == null ? original.call(cart) : getZ() + local.z;
    }

    private Vec3 gravityapi$localStep(double x, double y, double z) {
        if (GravityChangerAPI.getGravityDirection(this) == Direction.DOWN) return null;
        return VelocityFrames.toLocal(this, new Vec3(x - getX(), y - getY(), z - getZ()));
    }

    // ---- moveAlongTrack / getPos / getPosOffs on virtual coordinates ----

    @WrapOperation(method = "moveAlongTrack", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/vehicle/AbstractMinecart;getX()D"))
    private double gravityapi$x(AbstractMinecart cart, Operation<Double> original) {
        return CartFrame.active(cart) ? CartFrame.virtualPosition(cart).x : original.call(cart);
    }

    @WrapOperation(method = "moveAlongTrack", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/vehicle/AbstractMinecart;getY()D"))
    private double gravityapi$y(AbstractMinecart cart, Operation<Double> original) {
        return CartFrame.active(cart) ? CartFrame.virtualPosition(cart).y : original.call(cart);
    }

    @WrapOperation(method = "moveAlongTrack", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/vehicle/AbstractMinecart;getZ()D"))
    private double gravityapi$z(AbstractMinecart cart, Operation<Double> original) {
        return CartFrame.active(cart) ? CartFrame.virtualPosition(cart).z : original.call(cart);
    }

    @WrapOperation(method = "moveAlongTrack", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/vehicle/AbstractMinecart;setPos(DDD)V"))
    private void gravityapi$setPos(AbstractMinecart cart, double x, double y, double z, Operation<Void> original) {
        if (!CartFrame.active(cart)) { original.call(cart, x, y, z); return; }
        Vec3 real = CartFrame.realPosition(cart, x, y, z);
        original.call(cart, real.x, real.y, real.z);
    }

    @WrapOperation(method = {"moveAlongTrack", "applyNaturalSlowdown"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/vehicle/AbstractMinecart;getDeltaMovement()Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 gravityapi$velocity(AbstractMinecart cart, Operation<Vec3> original) {
        Vec3 field = original.call(cart);
        return CartFrame.active(cart) ? CartFrame.toVirtual(cart, field) : field;
    }

    @WrapOperation(method = {"moveAlongTrack", "applyNaturalSlowdown"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/vehicle/AbstractMinecart;setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V"))
    private void gravityapi$setVelocity(AbstractMinecart cart, Vec3 velocity, Operation<Void> original) {
        original.call(cart, CartFrame.active(cart) ? CartFrame.fromVirtual(cart, velocity) : velocity);
    }

    @WrapOperation(method = "moveAlongTrack", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/vehicle/AbstractMinecart;setDeltaMovement(DDD)V"))
    private void gravityapi$setVelocityXyz(AbstractMinecart cart, double x, double y, double z, Operation<Void> original) {
        if (!CartFrame.active(cart)) { original.call(cart, x, y, z); return; }
        Vec3 field = CartFrame.fromVirtual(cart, new Vec3(x, y, z));
        original.call(cart, field.x, field.y, field.z);
    }

    // The rider's push: its velocity is world space outside its own physics.
    @WrapOperation(method = "moveAlongTrack", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getDeltaMovement()Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 gravityapi$passengerVelocity(Entity passenger, Operation<Vec3> original) {
        Vec3 world = original.call(passenger);
        AbstractMinecart cart = (AbstractMinecart) (Object) this;
        // A cart in a VS2 shipyard moves in the ship's grid; its world-space rider's push turns into it first
        if (passenger.level() == level() && net.memezforbeanz.gravityapi.compat.vs2.VS2Helper.getShipAtBlock(level(), blockPosition()) != null
                && net.memezforbeanz.gravityapi.compat.vs2.VS2Helper.getShipAtBlock(level(), passenger.blockPosition()) == null) {
            Vec3 grid = net.memezforbeanz.gravityapi.compat.vs2.VS2Helper.worldToShipDirectionFromBlock(level(), blockPosition(), world);
            if (grid != null) world = grid;
        }
        return CartFrame.active(cart) ? CartFrame.worldToVirtual(cart, world) : world;
    }

    @WrapOperation(method = "moveAlongTrack", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/vehicle/AbstractMinecart;isRedstoneConductor(Lnet/minecraft/core/BlockPos;)Z"))
    private boolean gravityapi$conductor(AbstractMinecart cart, BlockPos pos, Operation<Boolean> original) {
        return original.call(cart, RailFrame.real(pos));
    }

    // Vanilla moves here; Forge moves in moveMinecartOnRail (forge RotationMinecartForgeMixin).
    @WrapOperation(method = "moveAlongTrack", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/vehicle/AbstractMinecart;move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V"), require = 0)
    private void gravityapi$move(AbstractMinecart cart, MoverType type, Vec3 movement, Operation<Void> original) {
        original.call(cart, type, CartFrame.active(cart) ? CartFrame.fromVirtual(cart, movement) : movement);
    }

    @WrapOperation(method = {"getPos", "getPosOffs"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState gravityapi$railAt(Level level, BlockPos pos, Operation<BlockState> original) {
        BlockPos real = RailFrame.real(pos);
        return RailFrame.read(real, original.call(level, real));
    }
}
