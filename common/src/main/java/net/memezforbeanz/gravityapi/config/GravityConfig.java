package net.memezforbeanz.gravityapi.config;

import org.apache.commons.lang3.tuple.Pair;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.ForgeConfigSpec.ConfigValue;

public class GravityConfig 
{
	public static final GravityConfig CONFIG;
	public static final ForgeConfigSpec CONFIG_SPEC;
	
    public static ConfigValue<Integer> rotationTime;
    public static ForgeConfigSpec.BooleanValue worldVelocity;
    
    public static ForgeConfigSpec.DoubleValue gravityStrengthMultiplier;

	public static ForgeConfigSpec.BooleanValue resetGravityOnRespawn;
	public static ForgeConfigSpec.BooleanValue voidDamageAboveWorld;
	public static ForgeConfigSpec.BooleanValue voidDamageOnHorizontalFallTooFar;
	public static ForgeConfigSpec.BooleanValue autoJumpOnGravityPlateInnerCorner;
	public static ForgeConfigSpec.BooleanValue adjustPositionAfterChangingGravity;
	public static ForgeConfigSpec.DoubleValue maxGravityChangeAngle;
	public static ForgeConfigSpec.BooleanValue smoothArbitraryGravity;
	public static ForgeConfigSpec.DoubleValue maxTerrainStandAngle;
	public static ForgeConfigSpec.IntValue effectLingerTicks;
	public static ForgeConfigSpec.BooleanValue debugShipCollision;
	public static ForgeConfigSpec.BooleanValue fieldFreeFall;
	public static ForgeConfigSpec.DoubleValue fieldTiltSeconds;
	public static ForgeConfigSpec.BooleanValue capsuleCollision;

    static 
    {
    	Pair<GravityConfig, ForgeConfigSpec> pair = new ForgeConfigSpec.Builder().configure(GravityConfig::new);
    	CONFIG = pair.getLeft();
    	CONFIG_SPEC = pair.getRight();
    }
	
    public GravityConfig(ForgeConfigSpec.Builder config) 
    {
    	config.push("Gravity Settings");
    	GravityConfig.rotationTime = config.comment("animation rotation time").defineInRange("rotationTime", 500, 0, Integer.MAX_VALUE);
    	GravityConfig.gravityStrengthMultiplier = config.comment("gravity strength multiplier").defineInRange("gravityStrengthMultiplier", 1.0F, 0.0F, Float.MAX_VALUE);
    	GravityConfig.worldVelocity = config.comment("world velocity").define("worldVelocity", false);
    	GravityConfig.resetGravityOnRespawn = config.comment("reset gravity on respawn").define("resetGravityOnRespawn", true);
    	GravityConfig.voidDamageAboveWorld = config.comment("void damage when above world").define("voidDamageAboveWorld", true);
    	GravityConfig.voidDamageOnHorizontalFallTooFar = config.comment("void damage when horizontally fall too far").define("voidDamageOnHorizontalFallTooFar", true);
    	GravityConfig.autoJumpOnGravityPlateInnerCorner = config.comment("auto jump on gravity plate inner corner").define("autoJumpOnGravityPlateInnerCorner", true);
    	GravityConfig.adjustPositionAfterChangingGravity = config.comment("adjust position after gravity change").define("adjustPositionAfterChangingGravity", true);
    	GravityConfig.maxGravityChangeAngle = config.comment("maximum angle change (in degrees) allowed per tick for gravity direction. Set to 180 for no limit.").defineInRange("maxGravityChangeAngle", 90.0, 0.0, 180.0);
    	GravityConfig.smoothArbitraryGravity = config.comment("enable smooth arbitrary gravity for VS ships (allows non-cardinal directions)").define("smoothArbitraryGravity", true);
    	GravityConfig.maxTerrainStandAngle = config.comment("maximum angle (degrees) between arbitrary gravity and world up at which entities still stand on terrain; steeper surfaces are slid off").defineInRange("maxTerrainStandAngle", 60.0, 0.0, 90.0);
    	GravityConfig.effectLingerTicks = config.comment("how many ticks a gravity effect (generator field, plate, anchor) is held after it stops being applied. Smooths flicker at field boundaries; 0 disables.").defineInRange("effectLingerTicks", 5, 0, 40);
    	GravityConfig.debugShipCollision = config.comment("log every ship-gravity collision step for players to latest.log (tag VSGravityCollision). Diagnostics only: very verbose; can be toggled while the game runs.").define("debugShipCollision", false);
    	GravityConfig.fieldFreeFall = config.comment("Mario Galaxy style fields: away from any surface, an entity keeps its gravity frame and falls along the field's pull, its view slowly tilting toward the face it will land on. Off: fields flip gravity straight away").define("fieldFreeFall", true);
    	GravityConfig.fieldTiltSeconds = config.comment("seconds a field free fall takes to tilt the view 90 degrees toward its landing face").defineInRange("fieldTiltSeconds", 1.5, 0.05, 60.0);
    	GravityConfig.capsuleCollision = config.comment("use the rotation-invariant capsule collider for all non-DOWN gravity (unifies cardinal, arbitrary, and VS2 ship collision)").define("capsuleCollision", true);
        config.pop();
    }
}
