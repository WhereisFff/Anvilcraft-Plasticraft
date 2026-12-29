package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.anvilcraft.plasticraft.button.ButtonCaps;
import dev.anvilcraft.plasticraft.button.ButtonMount;
import dev.anvilcraft.plasticraft.button.MountedBottleCap;
import dev.anvilcraft.plasticraft.button.MountedButtonBlock;
import dev.anvilcraft.plasticraft.init.PlasticraftDataComponents;
import dev.dubhe.anvilcraft.block.entity.BigRedButtonBlockEntity;
import dev.dubhe.anvilcraft.block.BigRedButtonBlock;
import dev.dubhe.anvilcraft.init.item.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

@Mixin(BigRedButtonBlock.class)
abstract class ButtonBlockMixin extends BaseEntityBlock {
    protected ButtonBlockMixin(Properties properties) {
        super(properties);
    }

    @Override
    public boolean hasDynamicShape() {
        return true;
    }

    @ModifyReturnValue(method = "getShape", at = @At("RETURN"))
    private VoxelShape plasticraft$mountedShape(VoxelShape shape, BlockState state, BlockGetter level, BlockPos pos,
                                               CollisionContext context) {
        if (!(level.getBlockEntity(pos) instanceof BigRedButtonBlockEntity button) || ButtonCaps.plastic(button.components()) != null) {
            return shape;
        }
        var facing = state.getValue(BigRedButtonBlock.FACING);
        var mount = ButtonCaps.mount(level, pos);
        return mount == null ? ButtonMount.base(facing) : mount.withBase(facing, state.getValue(BigRedButtonBlock.PRESSED));
    }

    @Inject(method = "useWithoutItem", at = @At("HEAD"), cancellable = true)
    private void plasticraft$ignoreBase(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit,
                                        CallbackInfoReturnable<InteractionResult> cir) {
        if (!(level.getBlockEntity(pos) instanceof BigRedButtonBlockEntity button)) {
            return;
        }
        if (ButtonCaps.isBare(button.components())) {
            cir.setReturnValue(InteractionResult.PASS);
            return;
        }
        var mounted = MountedButtonBlock.get(button.components());
        if (!player.isShiftKeyDown() && mounted != null && mounted.canAdjustWithHammer(player) && ButtonCaps.isBaseHit(state, level, hit)) {
            cir.setReturnValue(InteractionResult.SUCCESS);
        }
    }

    @Inject(method = "useItemOn", at = @At("HEAD"), cancellable = true)
    private void plasticraft$installCap(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                       InteractionHand hand, BlockHitResult hit, CallbackInfoReturnable<ItemInteractionResult> cir) {
        if (!player.isShiftKeyDown() && !player.getMainHandItem().is(ModItems.BUILDING_ROD)
            && level.getBlockEntity(pos) instanceof BigRedButtonBlockEntity button && ButtonCaps.isBare(button.components())) {
            cir.setReturnValue(ButtonCaps.install(button, stack, level, player, hand, hit));
        }
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.getBlockEntity(pos) instanceof BigRedButtonBlockEntity button) {
            MountedBottleCap.get(button).refresh();
            level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
        ItemStack stack = super.getCloneItemStack(level, pos, state);
        if (level.getBlockEntity(pos) instanceof BigRedButtonBlockEntity button) {
            stack.set(DataComponents.BASE_COLOR, button.components().get(DataComponents.BASE_COLOR));
            stack.set(PlasticraftDataComponents.BUTTON_CAP.get(), button.components().get(PlasticraftDataComponents.BUTTON_CAP.get()));
            stack.set(PlasticraftDataComponents.MOUNTED_BLOCK.get(), button.components().get(PlasticraftDataComponents.MOUNTED_BLOCK.get()));
            stack.set(PlasticraftDataComponents.PLASTIC_BUTTON_CAP.get(), button.components().get(PlasticraftDataComponents.PLASTIC_BUTTON_CAP.get()));
            stack.set(PlasticraftDataComponents.PLACEMENT_ORIENTATION.get(),
                button.components().get(PlasticraftDataComponents.PLACEMENT_ORIENTATION.get()));
        }
        return stack;
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        List<ItemStack> drops = super.getDrops(state, params);
        if (!(params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof BigRedButtonBlockEntity button)) {
            return drops;
        }
        List<ItemStack> result = new ArrayList<>(drops.size() + 1);
        var material = ButtonCaps.material(button.components());
        for (ItemStack drop : drops) {
            if (drop.is(this.asItem())) {
                drop.set(DataComponents.BASE_COLOR, button.components().get(DataComponents.BASE_COLOR));
                if (material == null && !ButtonCaps.isBare(button.components())) {
                    drop.set(PlasticraftDataComponents.BUTTON_CAP.get(), button.components().get(PlasticraftDataComponents.BUTTON_CAP.get()));
                }
                if (material != null) {
                    result.add(material.create());
                    material = null;
                }
            }
            result.add(drop);
        }
        return result;
    }
}
