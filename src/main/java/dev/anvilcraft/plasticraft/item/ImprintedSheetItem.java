package dev.anvilcraft.plasticraft.item;

import dev.anvilcraft.plasticraft.init.PlasticraftTriggers;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintPlacement;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintedSurfaces;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.gameevent.GameEvent;

import java.util.function.Consumer;

/** 贴纸依附既有碰撞面，墙纸额外提供平整的支撑面。 */
public final class ImprintedSheetItem extends Item {
    private final boolean wallpaper;

    public ImprintedSheetItem(Properties properties, boolean wallpaper) {
        super(properties);
        this.wallpaper = wallpaper;
    }

    public boolean wallpaper() {
        return this.wallpaper;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, display, tooltip, flag);
        String key = this.wallpaper ? "tooltip.anvilcraftplasticraft.plastic_wallpaper" : "tooltip.anvilcraftplasticraft.plastic_sticker";
        tooltip.accept(Component.translatable(key).withStyle(ChatFormatting.GRAY));
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        return this.useOn(context);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        var tiles = ImprintPlacement.plan(context);
        if (tiles.isEmpty()) {
            return InteractionResult.FAIL;
        }
        var level = context.getLevel();
        if (!level.isClientSide()) {
            ImprintedSurfaces.place(level, tiles);
            if (context.getPlayer() instanceof ServerPlayer player) {
                var trigger = this.wallpaper ? PlasticraftTriggers.APPLY_WALLPAPER : PlasticraftTriggers.APPLY_STICKER;
                trigger.get().trigger(player);
            }
            context.getItemInHand().consume(1, context.getPlayer());
            level.playSound(null, context.getClickedPos(), SoundEvents.ITEM_FRAME_PLACE, SoundSource.BLOCKS, 1, 1);
            level.gameEvent(context.getPlayer(), GameEvent.BLOCK_PLACE, context.getClickedPos());
        }
        return InteractionResult.SUCCESS;
    }
}
