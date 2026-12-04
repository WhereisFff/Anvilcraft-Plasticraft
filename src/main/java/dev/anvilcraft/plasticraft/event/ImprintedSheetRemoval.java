package dev.anvilcraft.plasticraft.event;

import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintedSurfaces;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.gameevent.GameEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** 斧头优先揭下命中的整张印品，让底下的宿主保留自己的方块状态。 */
@EventBusSubscriber(modid = AnvilcraftPlasticraft.MOD_ID)
public final class ImprintedSheetRemoval {
    private ImprintedSheetRemoval() {
    }

    @SubscribeEvent
    public static void useAxe(PlayerInteractEvent.RightClickBlock event) {
        var axe = event.getItemStack();
        var player = event.getEntity();
        if (!axe.is(ItemTags.AXES) || player.isSpectator() || event.getUseItem() == TriState.FALSE) {
            return;
        }
        var level = event.getLevel();
        var hit = event.getHitVec();
        var tile = ImprintedSurfaces.tileAtHit(level, hit);
        if (tile == null) {
            return;
        }
        event.setCanceled(true);
        if (!player.mayUseItemAt(hit.getBlockPos(), hit.getDirection(), axe)
            || level instanceof ServerLevel && !ImprintedSurfaces.removeSheet(level, tile, player)) {
            event.setCancellationResult(InteractionResult.FAIL);
            return;
        }
        if (level instanceof ServerLevel) {
            axe.hurtAndBreak(1, player, LivingEntity.getSlotForHand(event.getHand()));
            level.playSound(null, hit.getBlockPos(), SoundEvents.AXE_SCRAPE, SoundSource.BLOCKS, 1, 1);
            level.gameEvent(player, GameEvent.BLOCK_CHANGE, hit.getBlockPos());
        }
        event.setCancellationResult(InteractionResult.SUCCESS);
    }
}
