package dev.anvilcraft.plasticraft.event;

import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.button.ButtonCap;
import dev.anvilcraft.plasticraft.button.ButtonCaps;
import dev.anvilcraft.plasticraft.init.PlasticraftDataComponents;
import dev.dubhe.anvilcraft.block.entity.BigRedButtonBlockEntity;
import dev.dubhe.anvilcraft.init.block.ModBlocks;
import net.minecraft.core.component.DataComponents;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.TriState;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.ModifyDefaultComponentsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

@EventBusSubscriber(modid = AnvilcraftPlasticraft.MOD_ID)
public final class ButtonCapInteractions {
    private ButtonCapInteractions() {
    }

    @SubscribeEvent
    public static void buttonModel(ModifyDefaultComponentsEvent event) {
        event.modify(ModBlocks.BIG_RED_BUTTON, (builder, context, item) ->
            builder.set(DataComponents.ITEM_MODEL, AnvilcraftPlasticraft.of("big_red_button")));
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void stamp(PlayerInteractEvent.LeftClickBlock event) {
        var player = event.getEntity();
        var level = event.getLevel();
        var pos = event.getPos();
        var cap = ButtonCap.forHammer(event.getItemStack());
        if (cap == null || player.isShiftKeyDown() || !(level.getBlockEntity(pos) instanceof BigRedButtonBlockEntity button)) {
            return;
        }
        boolean start = event.getAction() == PlayerInteractEvent.LeftClickBlock.Action.START;
        if (!ButtonCaps.isBare(button.components())
            && (start || button.components().get(PlasticraftDataComponents.BUTTON_CAP.get()) != cap)) {
            return;
        }
        event.setCanceled(true);
        if (start && !level.isClientSide() && !player.isSpectator() && player.mayBuild() && level.mayInteract(player, pos)
            && player.isWithinBlockInteractionRange(pos, 0) && level.getWorldBorder().isWithinBounds(pos)
            && player.pick(player.blockInteractionRange(), 1, false) instanceof BlockHitResult hit
            && hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(pos)) {
            ButtonCaps.set(button, cap, null, null);
            level.playSound(null, pos, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.6f, 1.2f);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void useBase(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getEntity().isShiftKeyDown() && event.getItemStack().getItem() instanceof BlockItem
            && event.getLevel().getBlockEntity(event.getPos()) instanceof BigRedButtonBlockEntity button
            && ButtonCaps.isBare(button.components())) {
            event.setUseItem(TriState.FALSE);
        }
    }
}
