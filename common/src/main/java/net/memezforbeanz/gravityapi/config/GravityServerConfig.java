package net.memezforbeanz.gravityapi.config;

import org.apache.commons.lang3.tuple.Pair;

import net.minecraftforge.common.ForgeConfigSpec;

/** Server-authoritative options. SERVER configs are synced to clients (Forge, or Forge Config API Port on Fabric), so both sides agree. */
public class GravityServerConfig
{
	public static final ForgeConfigSpec CONFIG_SPEC;

	public static ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> vacuumDimensions;
    public static ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> forcedAirDimensions;
    public static ForgeConfigSpec.DoubleValue vacuumAirControlCap;

    public static java.util.List<? extends String> vacuumDimensions() {
        try { return vacuumDimensions.get(); } catch (IllegalStateException e) { return java.util.List.of(); }
    }
    public static java.util.List<? extends String> forcedAirDimensions() {
        try { return forcedAirDimensions.get(); } catch (IllegalStateException e) { return java.util.List.of(); }
    }
    public static double vacuumAirControlCap() {
        try { return vacuumAirControlCap.get(); } catch (IllegalStateException e) { return 0.3; }
    }
    public static ForgeConfigSpec.BooleanValue omniPlacement;
	public static ForgeConfigSpec.BooleanValue rotationLayer;

	static
	{
		Pair<GravityServerConfig, ForgeConfigSpec> pair = new ForgeConfigSpec.Builder().configure(GravityServerConfig::new);
		CONFIG_SPEC = pair.getRight();
	}

	public GravityServerConfig(ForgeConfigSpec.Builder config)
	{
		vacuumDimensions = config.comment("Airless dimension ids; verified oxygen rooms still provide air.").defineList("vacuumDimensions", java.util.List.<String>of(), value -> value instanceof String id && net.minecraft.resources.ResourceLocation.tryParse(id) != null);
        forcedAirDimensions = config.comment("Dimension ids forced to have air; takes precedence over vacuum dimensions and mod dimension policy.").defineList("forcedAirDimensions", java.util.List.<String>of(), value -> value instanceof String id && net.minecraft.resources.ResourceLocation.tryParse(id) != null);
        vacuumAirControlCap = config.comment("Maximum speed along airborne movement input in vacuum, in blocks per tick. Existing momentum is never clamped.").defineInRange("vacuumAirControlCap", 0.3, 0.0, 100.0);
        rotationLayer = config.comment("allow new full cube-frame block rotations; existing rotations remain active").define("rotationLayer", true);
		omniPlacement = config.comment("orient supported blocks in the logical player gravity frame").define("omniPlacement", true);
	}

	public static boolean rotationLayer() {
		try { return rotationLayer.get(); } catch (IllegalStateException notLoaded) { return true; }
	}

	public static boolean omniPlacement()
	{
		try {
			return omniPlacement.get();
		} catch (IllegalStateException notLoaded) {
			return true;
		}
	}
}
