package dev.anvilcraft.plasticraft.molding.machine;

import dev.anvilcraft.plasticraft.block.entity.PlasticMoldingChamberBlockEntity;
import dev.anvilcraft.plasticraft.init.item.PlasticraftItems;
import dev.dubhe.anvilcraft.init.block.ModBlocks;
import dev.dubhe.anvilcraft.init.item.ModItems;
import dev.dubhe.anvilcraft.item.CapacitorItem;
import dev.dubhe.anvilcraft.item.SuperCapacitorItem;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.ItemStack;

/** 资源槽用同一过滤项校验手动投料和自动化输入。 */
public enum MoldingResourceFilter implements StringRepresentable {
    NONE("none", 0),
    CAPACITOR("capacitor", 1),
    SUPER_CAPACITOR("super_capacitor", 2),
    PLASTIC_MELT("plastic_melt", 3),
    MULTIPHASE_TRANSCENDIUM("multiphase_transcendium", 4),
    CREATIVE_GENERATOR("creative_generator", 5),
    SPACETIME_SUPERCOMPUTER("spacetime_supercomputer", 6),
    SPACE_OVERCOMPRESSOR("space_overcompressor", 7);

    private final String serializedName;
    private final int protocolId;

    MoldingResourceFilter(String serializedName, int protocolId) {
        this.serializedName = serializedName;
        this.protocolId = protocolId;
    }

    public boolean selectable(MoldingFormingMode mode) {
        return this != CREATIVE_GENERATOR && (this != SPACE_OVERCOMPRESSOR || mode == MoldingFormingMode.PRINTING);
    }

    public boolean accepts(ItemStack stack, MoldingFormingMode mode) {
        return (mode == MoldingFormingMode.PRINTING || !SPACE_OVERCOMPRESSOR.matches(stack)) && this.matches(stack);
    }

    public boolean matches(ItemStack stack) {
        return switch (this) {
            case NONE -> PlasticMoldingChamberBlockEntity.isResourceInput(stack);
            case CAPACITOR -> stack.getItem() instanceof CapacitorItem && !(stack.getItem() instanceof SuperCapacitorItem);
            case SUPER_CAPACITOR -> stack.getItem() instanceof SuperCapacitorItem;
            case PLASTIC_MELT -> PlasticMoldingChamberBlockEntity.isPlasticMeltContainer(stack);
            case MULTIPHASE_TRANSCENDIUM -> PlasticMoldingChamberBlockEntity.isMultiphaseTranscendium(stack);
            case CREATIVE_GENERATOR -> PlasticMoldingChamberBlockEntity.isCreativeGenerator(stack);
            case SPACETIME_SUPERCOMPUTER -> PlasticMoldingChamberBlockEntity.isSpacetimeSupercomputer(stack);
            case SPACE_OVERCOMPRESSOR -> stack.is(ModBlocks.SPACE_OVERCOMPRESSOR.asItem());
        };
    }

    public ItemStack displayStack() {
        return switch (this) {
            case NONE -> ItemStack.EMPTY;
            case CAPACITOR -> ModItems.CAPACITOR.get().getDefaultInstance();
            case SUPER_CAPACITOR -> ModItems.SUPER_CAPACITOR.get().getDefaultInstance();
            case PLASTIC_MELT -> PlasticraftItems.UNIVERSAL_PLASTIC_MELT_BUCKET.get().getDefaultInstance();
            case MULTIPHASE_TRANSCENDIUM -> ModItems.MULTIPHASE_TRANSCENDIUM.get().getDefaultInstance();
            case CREATIVE_GENERATOR -> new ItemStack(ModBlocks.CREATIVE_GENERATOR.get());
            case SPACETIME_SUPERCOMPUTER -> new ItemStack(ModBlocks.SPACETIME_SUPERCOMPUTER.get());
            case SPACE_OVERCOMPRESSOR -> ModBlocks.SPACE_OVERCOMPRESSOR.asStack();
        };
    }

    @Override
    public String getSerializedName() {
        return this.serializedName;
    }

    public int protocolId() {
        return this.protocolId;
    }

    public static MoldingResourceFilter fromProtocolId(int id) {
        for (MoldingResourceFilter filter : values()) {
            if (filter.protocolId == id) {
                return filter;
            }
        }
        throw new IllegalArgumentException("Unknown molding resource filter: " + id);
    }

    public static MoldingResourceFilter fromSerializedName(String name) {
        for (MoldingResourceFilter filter : values()) {
            if (filter.serializedName.equals(name)) {
                return filter;
            }
        }
        return NONE;
    }
}
