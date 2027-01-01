package dev.anvilcraft.plasticraft.item;

import dev.anvilcraft.plasticraft.entity.PlasticEntityOrientation;
import dev.anvilcraft.plasticraft.entity.UniversalPlasticEntity;
import dev.anvilcraft.plasticraft.init.PlasticraftDataComponents;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticItemHandler;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticNames;
import dev.anvilcraft.plasticraft.molding.product.storage.CrateTerminals;
import dev.dubhe.anvilcraft.rpc.StorageServerStub;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.function.Supplier;

/** 把熔体颜色写入显示方块状态，并直接放置对应的可移动塑料实体。 */
public class UniversalPlasticBlockItem extends AbstractPlasticEntityItem<UniversalPlasticEntity>
    implements CreativeColorVariantItem {
    public UniversalPlasticBlockItem(
        Block block,
        Properties properties,
        Supplier<? extends EntityType<? extends UniversalPlasticEntity>> entityType,
        Supplier<BlockState> displayState
    ) {
        super(block, properties, entityType, displayState);
    }

    @Override
    protected BlockState prepareDisplayState(ItemStack stack, BlockState state) {
        if (!state.hasProperty(DyeableMaterial.COLOR) || !this.supportsDyeing()) return state;
        return state.setValue(
            DyeableMaterial.COLOR,
            MoldedPlasticData.get(stack)
                .map(data -> PlasticMeltColor.get(data.material()))
                .orElseGet(() -> PlasticMeltColor.get(stack))
        );
    }

    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, Entity entity, @Nullable EquipmentSlot slot) {
        super.inventoryTick(stack, level, entity, slot);
        if (!level.isClientSide()) {
            new MoldedPlasticItemHandler(() -> MoldedPlasticData.get(stack), data -> MoldedPlasticData.set(stack, data))
                .refreshCrate();
        }
    }

    @Override
    public Component getName(ItemStack stack) {
        return MoldedPlasticData.get(stack)
            .map(data -> MoldedPlasticNames.create(stack, data))
            .orElseGet(() -> super.getName(stack));
    }

    @Override
    public int getMaxStackSize(ItemStack stack) {
        if (stack.has(PlasticraftDataComponents.CHUTE_CONTENTS.get())) {
            return 1;
        }
        return MoldedPlasticData.get(stack)
            .filter(data -> data.hasStoredContents() || !data.contents().isEmpty())
            .isPresent()
            ? 1
            : super.getMaxStackSize(stack);
    }

    @Override
    protected String materialKey() {
        return "universal_plastic";
    }

    @Override
    protected UniversalPlasticEntity createEntity(
        EntityType<? extends UniversalPlasticEntity> entityType,
        Level level,
        Vec3 position,
        BlockState displayState,
        ItemStack dropStack,
        PlasticEntityOrientation orientation
    ) {
        return new UniversalPlasticEntity(entityType, level, position, displayState, dropStack, orientation);
    }

    @Override
    public boolean overrideStackedOnOther(ItemStack stack, Slot slot, ClickAction action, Player player) {
        var target = CrateTerminals.id(stack);
        if (target == null || action != ClickAction.SECONDARY || !slot.isActive() || !slot.allowModification(player)) {
            return super.overrideStackedOnOther(stack, slot, action, player);
        }
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return true;
        }
        if (slot.hasItem()) {
            ItemStack remaining = slot.getItem().copy();
            remaining.shrink(StorageServerStub.insertIntoTerminal(serverPlayer, target, remaining, remaining.getCount()));
            slot.set(remaining);
        } else {
            ItemStack extracted = StorageServerStub.extractFromTerminal(serverPlayer, target, 64, slot);
            if (extracted.isEmpty()) {
                return false;
            }
            slot.set(extracted);
        }
        return true;
    }
}
