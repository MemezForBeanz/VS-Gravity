package net.memezforbeanz.gravityapi.mixin;

import net.memezforbeanz.gravityapi.capabilities.*;
import net.memezforbeanz.gravityapi.compat.vs2.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.phys.Vec3;
import net.memezforbeanz.gravityapi.util.VelocityFrames;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(Entity.class)
public abstract class GravityEntityMixin implements GravityEntity {
    @Unique private GravityCapabilityImpl gravityapi$gravity;
    @Unique private ShipGravityCapabilityImpl gravityapi$shipGravity;
    @Unique private boolean gravityapi$ready;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void gravityapi$ready(CallbackInfo ci) { gravityapi$ready = true; }

    public GravityCapabilityImpl gravityapi$gravity() {
        if (!gravityapi$ready) return null;
        if (gravityapi$gravity == null) {
            gravityapi$gravity = new GravityCapabilityImpl();
            gravityapi$gravity.setEntity((Entity) (Object) this);
        }
        return gravityapi$gravity;
    }
    public ShipGravityCapabilityImpl gravityapi$shipGravity() {
        if (!gravityapi$ready || !VS2Integration.isVS2Loaded()) return null;
        if (gravityapi$shipGravity == null) {
            gravityapi$shipGravity = new ShipGravityCapabilityImpl();
            gravityapi$shipGravity.setEntity((Entity) (Object) this);
        }
        return gravityapi$shipGravity;
    }
    @Inject(method = "saveWithoutId", at = @At("RETURN"))
    private void gravityapi$save(CompoundTag tag, CallbackInfoReturnable<CompoundTag> cir) {
        tag.put("gravityapi:gravity", gravityapi$gravity().serializeNBT());
        // Motion in world space even when saved mid-tick (dimension change copies the entity through NBT)
        Vec3 motion = VelocityFrames.worldVelocity((Entity) (Object) this);
        ListTag list = new ListTag();
        list.add(DoubleTag.valueOf(motion.x));
        list.add(DoubleTag.valueOf(motion.y));
        list.add(DoubleTag.valueOf(motion.z));
        tag.put("Motion", list);
        tag.putBoolean("gravityapi:worldVelocity", true);
        var ship = gravityapi$shipGravity();
        if (ship != null) tag.put("gravityapi:ship_gravity", ship.serializeNBT());
    }
    @Inject(method = "load", at = @At("RETURN"))
    private void gravityapi$load(CompoundTag tag, CallbackInfo ci) {
        CompoundTag gravity = gravityapi$data(tag, "gravityapi:gravity");
        if (gravity != null) gravityapi$gravity().deserializeNBT(gravity);
        CompoundTag ship = gravityapi$data(tag, "gravityapi:ship_gravity");
        if (ship != null && gravityapi$shipGravity() != null) gravityapi$shipGravity().deserializeNBT(ship);
        // Saves from before world-space velocity hold Motion in the gravity frame: convert once. Lossy for
        // motion saved in a tilted ship frame (only the cardinal direction was saved)
        Entity self = (Entity) (Object) this;
        Vec3 motion = self.getDeltaMovement();
        Vec3 world = tag.getBoolean("gravityapi:worldVelocity") ? motion : VelocityFrames.toWorld(self, motion);
        self.setDeltaMovement(VelocityFrames.inFieldFrame(self, world));
    }
    @Unique private static CompoundTag gravityapi$data(CompoundTag tag, String key) {
        if (tag.contains(key, 10)) return tag.getCompound(key);
        CompoundTag legacy = tag.getCompound("ForgeCaps");
        return legacy.contains(key, 10) ? legacy.getCompound(key) : null;
    }
}
