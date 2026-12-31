package dev.anvilcraft.plasticraft.button;

import dev.anvilcraft.plasticraft.entity.PlasticEntityOrientation;
import dev.anvilcraft.plasticraft.init.PlasticraftDataComponents;
import dev.anvilcraft.plasticraft.init.PlasticraftTriggers;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductTypes;
import dev.dubhe.anvilcraft.block.entity.BigRedButtonBlockEntity;
import dev.dubhe.anvilcraft.block.multipart.SimpleMultiPartBlock;
import dev.dubhe.anvilcraft.block.utility.redstone.BigRedButtonBlock;
import dev.dubhe.anvilcraft.init.block.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.sounds.BlockSoundSet;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jspecify.annotations.Nullable;

/** 方块实体与手持按钮共用帽型、安装物和颜色组件。 */
public final class ButtonCaps {
    private ButtonCaps() {
    }

    public static @Nullable ItemStackTemplate plastic(DataComponentGetter data) {
        return data.get(PlasticraftDataComponents.PLASTIC_BUTTON_CAP.get());
    }

    public static boolean isBare(DataComponentGetter data) {
        return data.get(PlasticraftDataComponents.BUTTON_CAP.get()) == ButtonCap.BASE
            && MountedButtonBlock.get(data) == null && plastic(data) == null;
    }

    public static @Nullable ItemStackTemplate material(DataComponentGetter data) {
        var plastic = plastic(data);
        var mounted = MountedButtonBlock.get(data);
        return plastic != null ? plastic : mounted == null ? null : mounted.material();
    }

    public static ItemStack switchBase(ItemStack stack) {
        if (!stack.is(ModBlocks.BIG_RED_BUTTON.asItem())) {
            return ItemStack.EMPTY;
        }
        if (isBare(stack)) {
            stack.remove(PlasticraftDataComponents.BUTTON_CAP.get());
            return ItemStack.EMPTY;
        }
        final var material = material(stack);
        stack.set(PlasticraftDataComponents.BUTTON_CAP.get(), ButtonCap.BASE);
        stack.remove(PlasticraftDataComponents.MOUNTED_BLOCK.get());
        stack.remove(PlasticraftDataComponents.PLASTIC_BUTTON_CAP.get());
        stack.remove(PlasticraftDataComponents.PLACEMENT_ORIENTATION.get());
        return material == null ? ItemStack.EMPTY : material.create().copyWithCount(stack.getCount());
    }

    public static void set(BigRedButtonBlockEntity button, @Nullable ButtonCap cap, @Nullable MountedButtonBlock mounted,
                           @Nullable ItemStackTemplate plastic) {
        set(button, cap, mounted, plastic, null);
    }

    private static void set(BigRedButtonBlockEntity button, @Nullable ButtonCap cap, @Nullable MountedButtonBlock mounted,
                            @Nullable ItemStackTemplate plastic, @Nullable PlasticEntityOrientation orientation) {
        // 安装方向属于按钮，拆下时保留瓶盖物品自身的朝向和其他组件。
        button.setComponents(DataComponentMap.builder().addAll(button.components())
            .set(PlasticraftDataComponents.BUTTON_CAP.get(), cap)
            .set(PlasticraftDataComponents.MOUNTED_BLOCK.get(), mounted)
            .set(PlasticraftDataComponents.PLASTIC_BUTTON_CAP.get(), plastic)
            .set(PlasticraftDataComponents.PLACEMENT_ORIENTATION.get(), orientation).build());
        button.setChanged();
        MountedBottleCap.get(button).refresh();
        Level level = button.getLevel();
        if (level != null) {
            if (isBare(button.components()) && button.getBlockState().getValue(BigRedButtonBlock.PRESSED)) {
                ButtonDisplayPower.get(button).releaseHolders();
            }
            if (!level.isClientSide() && isBare(button.components()) && button.getBlockState().getValue(BigRedButtonBlock.PRESSED)) {
                button.checkPressed();
            }
            ButtonDisplayPower.get(button).refreshPower();
            var state = button.getBlockState();
            level.sendBlockUpdated(button.getBlockPos(), state, state, Block.UPDATE_CLIENTS);
        }
    }

    public static InteractionResult install(BigRedButtonBlockEntity button, ItemStack stack, Level level,
                                            Player player, InteractionHand hand, BlockHitResult hit) {
        boolean cap = MoldedPlasticData.get(stack).filter(data -> MoldingProductTypes.BOTTLE_CAP_ID.equals(data.finalType())).isPresent();
        if (!cap && !(stack.getItem() instanceof BlockItem)) {
            return InteractionResult.PASS;
        }
        BlockPos pos = button.getBlockPos();
        if (!player.mayBuild() || !level.mayInteract(player, pos) || !stack.getItem().isEnabled(level.enabledFeatures())) {
            return InteractionResult.FAIL;
        }
        if (!level.isClientSide()) {
            var material = ItemStackTemplate.fromNonEmptyStack(stack).withCount(1);
            BlockSoundSet sound;
            if (cap) {
                var face = button.getBlockState().getValue(BigRedButtonBlock.FACING);
                set(button, ButtonCap.BASE, null, material, PlasticEntityOrientation.forPlacement(face, player));
                if (player instanceof ServerPlayer serverPlayer) {
                    PlasticraftTriggers.INSTALL_BOTTLE_CAP.get().trigger(serverPlayer);
                }
                sound = button.getBlockState().getSounds(level, pos, player);
            } else {
                Block block = ((BlockItem) stack.getItem()).getBlock();
                BlockPlaceContext context = new BlockPlaceContext(level, player, hand, stack, hit);
                BlockState placement = block instanceof SimpleMultiPartBlock<?> multipart
                    ? multipart.getPlacementState(context) : block.getStateForPlacement(context);
                BlockState mounted = stack.getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY)
                    .apply(placement == null ? block.defaultBlockState() : placement);
                set(button, ButtonCap.BASE, new MountedButtonBlock(mounted, material), null);
                sound = mounted.getSounds(level, pos, player);
            }
            stack.consume(1, player);
            sound.placeSound().ifPresent(event ->
                level.playSound(null, pos, event, SoundSource.BLOCKS, sound.volume(), sound.pitch()));
        }
        return InteractionResult.SUCCESS;
    }

    public static @Nullable ButtonMount mount(BlockGetter level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof BigRedButtonBlockEntity button) {
            var mounted = MountedButtonBlock.get(button.components());
            if (mounted != null) {
                mounted = mounted.withGridPower(ButtonDisplayPower.get(button).isDisplayPowered());
                // 嵌套按钮的临时几何视图只查询方块状态，避免递归展开安装物的物品组件。
                return level instanceof LevelReader reader ? ButtonMount.forMounted(mounted, reader.registryAccess())
                    : ButtonMount.forBlock(mounted.state());
            }
            if (isBare(button.components()) || plastic(button.components()) != null) {
                return null;
            }
            ButtonCap cap = button.components().get(PlasticraftDataComponents.BUTTON_CAP.get());
            if (cap != null && cap.isHammerCap()) {
                return ButtonMount.forHammer();
            }
        }
        return ButtonMount.COLOR;
    }

    public static boolean isBaseHit(BlockState state, BlockGetter level, BlockHitResult hit) {
        BlockPos pos = hit.getBlockPos();
        Vec3 local = hit.getLocation().subtract(Vec3.atLowerCornerOf(pos));
        Vec3 inside = local.relative(hit.getDirection().getOpposite(), 1E-5);
        Direction facing = state.getValue(BigRedButtonBlock.FACING);
        if (!ButtonMount.base(facing).bounds().inflate(1E-7).contains(inside)) {
            return false;
        }
        ButtonMount mount = mount(level, pos);
        if (mount == null) {
            return true;
        }
        for (AABB box : mount.outline(facing, state.getValue(BigRedButtonBlock.PRESSED)).toAabbs()) {
            if (box.inflate(1E-7).contains(inside)) {
                return false;
            }
        }
        return true;
    }

    public static @Nullable BlockHitResult clipCap(BlockState state, BlockGetter level, BlockPos pos, Vec3 from, Vec3 to) {
        if (level.getBlockEntity(pos) instanceof BigRedButtonBlockEntity button && plastic(button.components()) != null) {
            return MountedBottleCap.get(button).clip(from, to);
        }
        ButtonMount mount = mount(level, pos);
        return mount == null ? null : mount.outline(state.getValue(BigRedButtonBlock.FACING),
            state.getValue(BigRedButtonBlock.PRESSED)).clip(from, to, pos);
    }

    public static @Nullable BlockHitResult visibleHit(Player player, BigRedButtonBlockEntity button, Vec3 location, boolean followCap) {
        Vec3 eye = player.getEyePosition();
        double reach = player.blockInteractionRange() + 1;
        double distance = eye.distanceTo(location);
        if (!Double.isFinite(distance) || distance < 1E-6 || distance > reach) {
            return null;
        }
        Vec3 direction = location.subtract(eye).scale(1 / distance);
        // 按下后帽面会移动，续按沿上次的命中方向重新寻找当前帽面。
        Vec3 end = eye.add(direction.scale(followCap ? reach : distance + 1E-4));
        var level = player.level();
        var pos = button.getBlockPos();
        BlockHitResult hit = plastic(button.components()) != null ? MountedBottleCap.get(button).clip(eye, end)
            : button.getBlockState().getShape(level, pos, CollisionContext.of(player)).clip(eye, end, pos);
        if (hit == null) {
            return null;
        }
        var obstruction = level.clip(new ClipContext(eye, hit.getLocation(), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        if (obstruction.getType() == HitResult.Type.BLOCK && !obstruction.getBlockPos().equals(pos)
            && eye.distanceToSqr(obstruction.getLocation()) < eye.distanceToSqr(hit.getLocation()) - 1E-6) {
            return null;
        }
        return hit;
    }
}
