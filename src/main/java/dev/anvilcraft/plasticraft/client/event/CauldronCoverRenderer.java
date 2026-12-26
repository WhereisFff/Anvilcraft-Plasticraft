package dev.anvilcraft.plasticraft.client.event;

import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.entity.CauldronCover;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderHandEvent;

/** 原版隐身仍显示第一人称手持物，藏进锅里时一并隐藏。 */
@EventBusSubscriber(modid = AnvilcraftPlasticraft.MOD_ID, value = Dist.CLIENT)
public final class CauldronCoverRenderer {
    private CauldronCoverRenderer() {
    }

    @SubscribeEvent
    public static void hideHands(RenderHandEvent event) {
        var player = Minecraft.getInstance().player;
        if (player != null && CauldronCover.isHidden(player)) {
            event.setCanceled(true);
        }
    }
}
