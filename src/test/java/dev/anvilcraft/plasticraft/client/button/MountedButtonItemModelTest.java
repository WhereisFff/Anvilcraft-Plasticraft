package dev.anvilcraft.plasticraft.client.button;

import dev.anvilcraft.plasticraft.client.renderer.StickerRenderTarget;
import net.minecraft.SharedConstants;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemDisplayContext;
import net.neoforged.neoforge.client.RenderTypeHelper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertSame;

class MountedButtonItemModelTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void buttonUsesBlockItemLightingInEveryItemDisplayContext() {
        var terrain = RenderType.cutout();
        var item = RenderTypeHelper.getEntityRenderType(terrain, true);
        for (var context : ItemDisplayContext.values()) {
            assertSame(item, BigRedButtonBlockEntityRenderer.modelLayer(StickerRenderTarget.forItem(context)), context::name);
        }
        assertSame(terrain, BigRedButtonBlockEntityRenderer.modelLayer(StickerRenderTarget.WORLD));
    }
}
