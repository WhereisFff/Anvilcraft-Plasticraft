package dev.anvilcraft.plasticraft.api.tooltip;

import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import net.minecraft.resources.ResourceLocation;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** 集中声明 Plasticraft 静态物品工具提示，为客户端提示渲染与语言数据生成提供同一份数据源。 */
public final class PlasticItemTooltipManager {
    public static final String DEMONSTRATION_TOOLTIP_KEY =
        "tooltip.anvilcraftplasticraft.molded_demonstration.shift";
    private static final Map<ResourceLocation, String> NORMAL = new LinkedHashMap<>();
    private static final Map<ResourceLocation, String> SHIFT = new LinkedHashMap<>();
    private static boolean initialized;

    private PlasticItemTooltipManager() {
    }

    public static void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        register(
            AnvilcraftPlasticraft.of("liquid_high_viscosity_resin_bucket"),
            "Highly adhesive and non-volatile; it appears to need thousands of years to solidify",
            """
                Right-click an entity, then right-click a block or another entity to bond the two
                Hold Alt and right-click a bare spot to apply glue or a patch to remove it
                One patch can hold several blocks. Each bond or patch uses 50 mB (20 per bucket)
                Right-click a tank to transfer the remaining resin
                Only full buckets can fill a cauldron or pour into the world with Shift + right-click"""
        );
        register(
            AnvilcraftPlasticraft.of("condenser_tower"),
            "A stackable 3x3x3 module that condenses vapor above a large cauldron",
            """
                The first layer condenses up to 50 mB per tick
                Excess vapor escapes at the top or collects in a capped tower
                Each layer shares 64 B among liquids and another 64 B among vapors, with four output ports
                Oil is separated into high-heat fuel, plastic oil, and crude-oil essence across the first three layers
                A capped tower stops when a gas buffer is full and the next batch of condensate will not fit"""
        );
        registerNormal(
            AnvilcraftPlasticraft.of("plastic_3d_printing_component"),
            "Mount above the Plastic Molding Chamber. Use red, yellow and blue melt for full-color prints."
        );
        registerNormal(
            AnvilcraftPlasticraft.of("high_heat_fuel_bucket"),
            "Ignites high-temperature plasma jets; they burn fiercely but consume fuel quickly"
        );
        registerNormal(
            AnvilcraftPlasticraft.of("plastic_oil_bucket"),
            "Can be converted into different plastic melts in several ways"
        );
        registerNormal(
            AnvilcraftPlasticraft.of("crude_oil_acid_bucket"),
            "Contains mysterious power and can be converted into many forms"
        );
        registerNormal(
            AnvilcraftPlasticraft.of("universal_plastic"),
            "Ordinary plastic that blocks lasers and breaks when hit by a level 5 or stronger beam"
        );
        register(
            AnvilcraftPlasticraft.of("clear_plastic_melt_bucket"),
            "Transparent plastic melt for clear molded products",
            "Made from plastic oil with tempering glass or frost glass; frost glass runs at half speed and all 16 dye colours are supported"
        );
        registerNormal(
            AnvilcraftPlasticraft.of("clear_plastic_granule"),
            "Transparent plastic feedstock for molding"
        );
        register(
            AnvilcraftPlasticraft.of("clear_plastic"),
            "Clear plastic products that tint beacon beams like stained glass and do not conduct redstone",
            """
                Spectral Anvils can pass through it
                Lasers pass through it without dealing damage
                All 16 dye colours tint beacon beams like their stained-glass counterparts"""
        );
        register(
            AnvilcraftPlasticraft.of("elastic_plastic_melt_bucket"),
            "Resin-catalyzed melt for translucent, bouncy plastic products",
            """
                Resin and items crafted from it catalyze plastic oil over a cold block
                A hardened resin cauldron acts as its own catalyst; catalysts are not consumed
                Supports all 16 dye colours"""
        );
        registerNormal(
            AnvilcraftPlasticraft.of("elastic_plastic_granule"),
            "Used to mold elastic products. Bounces when dropped."
        );
        register(
            AnvilcraftPlasticraft.of("elastic_plastic"),
            "Smooth translucent plastic products that bounce without slowing surface walking",
            """
                Walking across the surface does not slow you down or trigger small bounces
                Rebounds lose some speed each time and cushion falling entities
                Sneak to suppress the landing bounce
                All molded shapes retain the material's elasticity"""
        );
        register(
            AnvilcraftPlasticraft.of("engineering_plastic_melt_bucket"),
            "Royal-steel-reinforced melt for molding engineering plastic products",
            """
                Convert universal plastic melt with any frost-metal item without external cooling
                Royal-steel items instead require a cold block directly below the melt"""
        );
        registerNormal(
            AnvilcraftPlasticraft.of("engineering_plastic_granule"),
            "Solid engineering plastic feedstock retaining its melt colour"
        );
        register(
            AnvilcraftPlasticraft.of("engineering_plastic"),
            "High-strength plastic that blocks lasers and whose molded demolition tools preserve broken blocks",
            """
                Molded anvils break targets above stonecutters with Silk Touch
                Lasers at level 5 or above destroy the engineering plastic they hit"""
        );
        register(
            AnvilcraftPlasticraft.of("heat_resistant_plastic_melt_bucket"),
            "Ember-metal-reinforced melt for fire-resistant plastic products",
            """
                Convert universal plastic melt with an item in the anvilcraftplasticraft:ember_metal_items tag
                The reaction needs heat directly below and preserves the melt colour
                Heat-resistant products are immune to fire"""
        );
        registerNormal(
            AnvilcraftPlasticraft.of("heat_resistant_plastic_granule"),
            "Solid heat-resistant plastic feedstock retaining its melt colour"
        );
        register(
            AnvilcraftPlasticraft.of("heat_resistant_plastic"),
            "Heat-resistant plastic that blocks lasers and is immune to fire and laser damage",
            """
                Molded anvils break targets above stonecutters with Smelting
                The anvil behaves like an Ember Anvil when it lands
                It blocks lasers without taking laser damage"""
        );
        register(
            AnvilcraftPlasticraft.of("hardend_resin_anvil"),
            "A hardened resin anvil that functions as a complete anvil",
            """
                Rename it for free; falling does not damage it
                Any actual bottom-face landing can process recipes, with no minimum drop
                Magnets can pull it when magnetized"""
        );
        register(
            AnvilcraftPlasticraft.of("hardend_resin_cauldron"),
            "A portable resin cauldron that catalyzes plastic oil into elastic melt over a cold block",
            "Carry it upside down on your head and sneak on the ground to hide from mobs"
        );
        register(
            AnvilcraftPlasticraft.of("high_viscosity_resin_block"),
            "A well-sealed resin block that is genuinely sticky",
            """
                Elastic and strongly sticks to adjacent blocks
                Captures creatures of any size; hostile creatures must be weakened
                Captures Wither Skulls
                Each resin-connected group counts as one block against a piston's push limit"""
        );
        register(
            AnvilcraftPlasticraft.of("resin_anvil_hammer"),
            "A lightweight anvil hammer made from an elastic resin anvil",
            """
                Attacks deal no damage but launch targets a long way; hitting a block launches you too
                Can be repaired with resin; repairs in a Hardened Resin Anvil cost no experience"""
        );
        register(
            AnvilcraftPlasticraft.of("resin_anvil"),
            "A resin block kneaded into an anvil shape, full of elasticity",
            """
                Its elasticity means it cannot repair equipment or enchantments
                Any actual bottom-face landing can process recipes, with no minimum drop
                Magnets can pull it when magnetized"""
        );
    }

    private static void registerNormal(ResourceLocation itemId, String description) {
        NORMAL.put(itemId, description);
    }

    private static void register(
        ResourceLocation itemId,
        String normalDescription,
        String shiftDescription
    ) {
        NORMAL.put(itemId, normalDescription);
        SHIFT.put(itemId, shiftDescription);
    }

    public static String getTranslationKey(ResourceLocation itemId) {
        return "tooltip.%s.item.%s".formatted(itemId.getNamespace(), itemId.getPath());
    }

    public static String getTranslationKeyShift(ResourceLocation itemId) {
        return getTranslationKey(itemId) + ".shift";
    }

    public static Map<ResourceLocation, String> getNormalMap() {
        return Collections.unmodifiableMap(NORMAL);
    }

    public static Map<ResourceLocation, String> getShiftMap() {
        return Collections.unmodifiableMap(SHIFT);
    }
}
