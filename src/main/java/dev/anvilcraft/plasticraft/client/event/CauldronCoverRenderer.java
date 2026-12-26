package dev.anvilcraft.plasticraft.client.event;

import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.entity.CauldronCover;
import net.minecraft.client.Minecraft;
import net.minecraft.util.context.ContextKey;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ExtractLevelRenderStateEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;

/** 原版隐身仍显示第一人称手持物，藏进锅里时一并隐藏。 */
@EventBusSubscriber(modid = AnvilcraftPlasticraft.MOD_ID, value = Dist.CLIENT)
public final class CauldronCoverRenderer {
    private static final ContextKey<Boolean> HIDDEN = new ContextKey<>(AnvilcraftPlasticraft.of("cauldron_cover"));

    private CauldronCoverRenderer() {
    }

    @SubscribeEvent
    public static void extract(ExtractLevelRenderStateEvent event) {
        var player = Minecraft.getInstance().player;
        if (player != null && CauldronCover.isHidden(player)) {
            event.getRenderState().playerRenderState.setRenderData(HIDDEN, true);
        }
    }

    @SubscribeEvent
    public static void hideHands(RenderHandEvent event) {
        if (Boolean.TRUE.equals(event.getPlayerState().getRenderData(HIDDEN))) {
            event.setCanceled(true);
        }
    }
}
