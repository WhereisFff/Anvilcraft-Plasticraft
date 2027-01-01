package dev.anvilcraft.plasticraft.client;

import dev.anvilcraft.plasticraft.api.tooltip.PlasticItemTooltipManager;
import dev.anvilcraft.plasticraft.entity.collision.BuiltInPlasticEntityModels;
import dev.anvilcraft.plasticraft.inventory.InventoryWindowSession;
import dev.anvilcraft.plasticraft.item.AbstractPlasticEntityItem;
import dev.anvilcraft.plasticraft.item.PlasticItemData;
import dev.anvilcraft.plasticraft.item.PlasticMeltColor;
import dev.anvilcraft.plasticraft.item.ResinAnvilItem;
import dev.anvilcraft.plasticraft.item.UniversalPlasticBlockItem;
import dev.anvilcraft.plasticraft.item.UniversalPlasticGranuleItem;
import dev.anvilcraft.plasticraft.item.UniversalPlasticMeltBucketItem;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.blueprint.MoldingBlueprintDisk;
import dev.anvilcraft.plasticraft.molding.model.MoldingModelBounds;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;
import dev.anvilcraft.plasticraft.molding.product.ChuteContents;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductTypes;
import dev.dubhe.anvilcraft.init.item.ModComponents;
import dev.dubhe.anvilcraft.item.property.component.SavedEntity;
import dev.dubhe.anvilcraft.util.ResentmentUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import java.util.ArrayList;
import java.util.List;

/** 客户端物品工具提示追加器，避免公共物品提示注册表依赖客户端类。 */
public final class PlasticItemTooltipHandler {
    private PlasticItemTooltipHandler() {
    }

    public static void onItemTooltip(ItemTooltipEvent event) {
        addTooltip(event.getItemStack(), event.getContext(), event.getToolTip());
    }

    public static void addTooltip(ItemStack stack, Item.TooltipContext context, List<Component> tooltip) {
        Identifier itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
        boolean specializedMoldedProduct = MoldedPlasticData.get(stack)
            .map(data -> !MoldingProductTypes.NORMAL_ID.equals(data.finalType()))
            .orElse(false);
        boolean demonstrationModel = specializedMoldedProduct
            && PlasticItemData.isDemonstrationModel(stack);
        boolean shiftDown = Minecraft.getInstance().hasShiftDown();
        boolean canMagnetize = stack.getItem() instanceof AbstractPlasticEntityItem<?>;
        boolean hasShift = PlasticItemTooltipManager.getShiftMap().containsKey(itemId);
        boolean hasNormal = PlasticItemTooltipManager.getNormalMap().containsKey(itemId);
        boolean showShiftHint = canMagnetize || hasShift || demonstrationModel
            || MoldingBlueprintDisk.hasBlueprintData(stack);
        int dynamicTooltipIndex = 1;
        if (showShiftHint) {
            if (shiftDown) {
                if (canMagnetize) {
                    dynamicTooltipIndex += addTranslatedTooltip(tooltip, "tooltip.anvilcraftplasticraft.toggle_magnetization");
                }
                if (hasShift) {
                    dynamicTooltipIndex += addTranslatedTooltip(tooltip, PlasticItemTooltipManager.getTranslationKeyShift(itemId));
                }
                if (demonstrationModel) {
                    dynamicTooltipIndex += addTranslatedTooltip(tooltip, PlasticItemTooltipManager.DEMONSTRATION_TOOLTIP_KEY);
                }
            } else {
                if (hasNormal && !specializedMoldedProduct) {
                    dynamicTooltipIndex += addTranslatedTooltip(tooltip, PlasticItemTooltipManager.getTranslationKey(itemId));
                }
            }
        } else if (hasNormal && !specializedMoldedProduct) {
            dynamicTooltipIndex += addTranslatedTooltip(tooltip, PlasticItemTooltipManager.getTranslationKey(itemId));
        }
        addDynamicTooltip(stack, context, tooltip, dynamicTooltipIndex);
        if (showShiftHint && !shiftDown) {
            tooltip.add(
                Component.translatable(
                    "tooltip.anvilcraft.press_key",
                    Component.literal("[Shift]").withStyle(ChatFormatting.WHITE)
                ).withStyle(ChatFormatting.DARK_GRAY)
            );
        }
    }

    /** 动态提示只读取当前物品堆数据，不参与语言原文注册。 */
    private static void addDynamicTooltip(
        ItemStack stack,
        Item.TooltipContext context,
        List<Component> tooltip,
        int insertionIndex
    ) {
        List<Component> dynamicTooltip = new ArrayList<>();
        MoldingBlueprintDisk.read(stack).ifPresent(blueprint -> {
            MoldingModelBounds visibleBounds = MoldingModelBounds.visible(blueprint.model())
                .orElseGet(MoldingModelBounds::empty);
            MoldingVec3 size = visibleBounds.sizeBlocks();
            dynamicTooltip.add(Component.translatable(
                "item.anvilcraft.structure_disk.structure",
                blueprint.name()
            ));
            dynamicTooltip.add(Component.translatable(
                "item.anvilcraft.structure_disk.size",
                MoldingModelBounds.formatBlocks(size.x()),
                MoldingModelBounds.formatBlocks(size.y()),
                MoldingModelBounds.formatBlocks(size.z())
            ));
            boolean fitsChamber = MoldingModelBounds.all(blueprint.model())
                .map(MoldingModelBounds::fitsWorkspaceSize)
                .orElse(true);
            dynamicTooltip.add(Component.translatable(
                fitsChamber
                    ? "tooltip.anvilcraftplasticraft.molding.structure_disk.fit_chamber"
                    : "tooltip.anvilcraftplasticraft.molding.structure_disk.too_large_for_chamber"
            ).withStyle(fitsChamber ? ChatFormatting.GREEN : ChatFormatting.RED));
        });
        if (Minecraft.getInstance().hasShiftDown() && MoldingBlueprintDisk.hasBlueprintData(stack)) {
            dynamicTooltip.add(Component.translatable("tooltip.anvilcraft.item.disk.clear").withStyle(ChatFormatting.GRAY));
        }
        if (stack.getItem() instanceof AbstractPlasticEntityItem<?>) {
            if (PlasticItemData.isMagnetized(stack)) {
                dynamicTooltip.add(Component.translatable("tooltip.anvilcraftplasticraft.magnetized")
                    .withStyle(ChatFormatting.AQUA));
            }
        }
        if (stack.getItem() instanceof UniversalPlasticGranuleItem
            || stack.getItem() instanceof UniversalPlasticMeltBucketItem
            || stack.getItem() instanceof UniversalPlasticBlockItem
        ) {
            if (stack.getItem() instanceof UniversalPlasticBlockItem) {
                addMoldedProductTooltip(stack, dynamicTooltip);
                addPlasticSizeTooltip(stack, dynamicTooltip);
            }
            if (stack.getItem() instanceof UniversalPlasticGranuleItem) {
                dynamicTooltip.add(Component.translatable("tooltip.anvilcraftplasticraft.roll_granule").withStyle(ChatFormatting.GRAY));
            }
            if (!(stack.getItem() instanceof UniversalPlasticBlockItem)
                || PlasticMaterial.fromKey(PlasticItemData.getMaterial(stack)).map(PlasticMaterial::supportsDyeing).orElse(false)) {
                dynamicTooltip.add(Component.translatable(
                    "tooltip.anvilcraftplasticraft.color",
                    MoldedPlasticData.get(stack).filter(data -> data.finish().mixed()).isPresent()
                        ? Component.translatable("color.anvilcraftplasticraft.mixed")
                        : Component.translatable("color.minecraft." + PlasticMeltColor.get(stack).getName())
                ).withStyle(ChatFormatting.GRAY));
            }
        }
        if (stack.getItem() instanceof ResinAnvilItem) {
            addCapturedEntityTooltip(stack, context, dynamicTooltip);
        }
        tooltip.addAll(Math.min(insertionIndex, tooltip.size()), dynamicTooltip);
    }

    private static void addPlasticSizeTooltip(ItemStack stack, List<Component> tooltip) {
        AABB bounds = MoldedPlasticData.get(stack)
            .map(MoldedPlasticData::surfaceBounds)
            .orElseGet(() -> BuiltInPlasticEntityModels.UNIVERSAL_PLASTIC.geometry().localBounds());
        tooltip.add(Component.translatable(
            "tooltip.anvilcraftplasticraft.size",
            MoldingModelBounds.formatBlocks(bounds.getXsize()),
            MoldingModelBounds.formatBlocks(bounds.getYsize()),
            MoldingModelBounds.formatBlocks(bounds.getZsize())
        ).withStyle(ChatFormatting.GRAY));
    }

    private static void addMoldedProductTooltip(ItemStack stack, List<Component> tooltip) {
        MoldedPlasticData.get(stack).ifPresent(data -> {
            if (MoldingProductTypes.isCrate(data.finalType())) {
                tooltip.add(Component.translatable(
                    "tooltip.anvilcraftplasticraft.molded_crate",
                    data.capacity(),
                    moldedFeature(data, false)
                ).withStyle(ChatFormatting.GRAY));
            } else if (MoldingProductTypes.isTank(data.finalType())) {
                tooltip.add(Component.translatable(
                    "tooltip.anvilcraftplasticraft.molded_tank",
                    data.capacity(),
                    moldedFeature(data, false)
                ).withStyle(ChatFormatting.GRAY));
            } else if (MoldingProductTypes.isCauldron(data.finalType())) {
                String key = cauldronTooltipKey(data);
                tooltip.add((MoldingProductTypes.isLargeCauldron(data.finalType())
                    ? Component.translatable(key)
                    : Component.translatable(key, data.capacity(), moldedFeature(data, false))
                ).withStyle(ChatFormatting.GRAY));
            } else if (MoldingProductTypes.isChute(data.finalType())) {
                tooltip.add(Component.translatable("tooltip.anvilcraftplasticraft.molded_chute").withStyle(ChatFormatting.GRAY));
                String key = PlasticItemData.isMagnetized(stack) ? "chute_magnetic" : "chute_magnetize";
                tooltip.add(Component.translatable("tooltip.anvilcraftplasticraft." + key).withStyle(ChatFormatting.GRAY));
                long occupied = ChuteContents.get(stack).items().nonEmptyItemCopyStream().count();
                if (occupied > 0) {
                    tooltip.add(Component.translatable("tooltip.anvilcraftplasticraft.chute_buffer", occupied)
                        .withStyle(ChatFormatting.GRAY));
                }
            } else if (MoldingProductTypes.isAnvil(data.finalType())) {
                String key = data.hasGiantAnvilAbility()
                    ? "tooltip.anvilcraftplasticraft.molded_giant_anvil"
                    : "tooltip.anvilcraftplasticraft.molded_anvil";
                tooltip.add(Component.translatable(key, moldedFeature(data, true)).withStyle(ChatFormatting.GRAY));
            } else if (MoldingProductTypes.SEAT_ID.equals(data.finalType())) {
                tooltip.add(Component.translatable(
                    "tooltip.anvilcraftplasticraft.molded_seat"
                ).withStyle(ChatFormatting.GRAY));
            } else if (MoldingProductTypes.isTray(data.finalType())) {
                tooltip.add(Component.translatable(
                    "tooltip.anvilcraftplasticraft.molded_tray"
                ).withStyle(ChatFormatting.GRAY));
                tooltip.add(Component.translatable(
                    "tooltip.anvilcraftplasticraft.molded_tray_output"
                ).withStyle(ChatFormatting.GRAY));
            }
            if (InventoryWindowSession.canOpen(stack)) {
                String key = MoldingProductTypes.RESIN_CRATE_ID.equals(data.finalType()) ? "resin_crate_window"
                    : MoldingProductTypes.isCrate(data.finalType()) ? "crate_window" : "inventory_window";
                tooltip.add(Component.translatable("tooltip.anvilcraftplasticraft." + key).withStyle(ChatFormatting.GRAY));
            }
        });
    }

    private static Component moldedFeature(MoldedPlasticData data, boolean anvil) {
        PlasticMaterial material = PlasticMaterial.fromMelt(data.material()).orElse(null);
        String key = material == PlasticMaterial.ELASTIC
            ? "tooltip.anvilcraftplasticraft.molded_feature.elastic"
            : material == PlasticMaterial.HEAT_RESISTANT
            ? "tooltip.anvilcraftplasticraft.molded_feature.heat_resistant"
            : material == PlasticMaterial.CLEAR
                ? "tooltip.anvilcraftplasticraft.molded_feature.clear"
                : anvil && material == PlasticMaterial.ENGINEERING
                    ? "tooltip.anvilcraftplasticraft.molded_feature.engineering_anvil"
                    : null;
        return key == null ? Component.empty() : Component.translatable(key);
    }

    /** 锅的提示只随容量层数分流，所有成型塑料锅均可储存熔岩。 */
    private static String cauldronTooltipKey(MoldedPlasticData data) {
        return MoldingProductTypes.isLargeCauldron(data.finalType())
            ? "tooltip.anvilcraftplasticraft.molded_large_cauldron"
            : "tooltip.anvilcraftplasticraft.molded_cauldron";
    }

    private static void addCapturedEntityTooltip(
        ItemStack stack,
        Item.TooltipContext context,
        List<Component> tooltip
    ) {
        SavedEntity saved = stack.get(ModComponents.SAVED_ENTITY);
        if (saved == null || context.level() == null) {
            return;
        }
        Entity entity = saved.toEntity(context.level());
        if (entity == null) {
            return;
        }
        tooltip.add(Component.literal("- ").append(entity.getDisplayName()).withStyle(ChatFormatting.DARK_GRAY));
        if (saved.isMonster() && entity instanceof LivingEntity living) {
            tooltip.add(Component.translatable(
                "tooltip.anvilcraft.item.resin_block.resentment",
                ResentmentUtil.getResentment(living)
            ).withStyle(ChatFormatting.DARK_RED));
        }
    }

    private static int addTranslatedTooltip(List<Component> tooltip, String key) {
        String[] lines = I18n.get(key).split("\n");
        for (int index = lines.length - 1; index >= 0; index--) {
            tooltip.add(1, Component.literal(lines[index]).withStyle(ChatFormatting.GRAY));
        }
        return lines.length;
    }
}
