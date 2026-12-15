package net.memezforbeanz.gravityapi.platform.forge;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraftforge.common.ForgeMod;

public final class PlatformHooksImpl {
    private static final UUID GRAVITY_STRENGTH_MODIFIER_ID =
            UUID.fromString("9c42e8b0-4f7a-4b18-9d26-81a5f2d7c301");

    public static float stepHeight(Entity entity) {
        return entity.getStepHeight();
    }

    public static BlockPathTypes blockPathType(BlockState state, BlockGetter level, BlockPos pos, Mob mob) {
        return state.getBlockPathType(level, pos, mob);
    }

    public static BlockPathTypes fluidPathType(FluidState state, BlockGetter level, BlockPos pos, Mob mob, boolean canFluidLog) {
        return state.getBlockPathType(level, pos, mob, canFluidLog);
    }

    public static boolean usesGravityAttribute() {
        return true;
    }

    public static void syncGravityStrengthAttribute(Entity entity, double strength) {
        if (!(entity instanceof LivingEntity living)) {
            return;
        }
        AttributeInstance attr = living.getAttribute(ForgeMod.ENTITY_GRAVITY.get());
        if (attr == null) {
            return;
        }
        double delta = strength - 1.0;
        AttributeModifier existing = attr.getModifier(GRAVITY_STRENGTH_MODIFIER_ID);
        if (Math.abs(delta) < 1.0E-5) {
            if (existing != null) {
                attr.removeModifier(GRAVITY_STRENGTH_MODIFIER_ID);
            }
            return;
        }
        if (existing != null && Math.abs(existing.getAmount() - delta) < 1.0E-5) {
            return;
        }
        if (existing != null) {
            attr.removeModifier(GRAVITY_STRENGTH_MODIFIER_ID);
        }
        attr.addTransientModifier(new AttributeModifier(
                GRAVITY_STRENGTH_MODIFIER_ID,
                "vsgravity_strength",
                delta,
                AttributeModifier.Operation.MULTIPLY_TOTAL
        ));
    }
}
