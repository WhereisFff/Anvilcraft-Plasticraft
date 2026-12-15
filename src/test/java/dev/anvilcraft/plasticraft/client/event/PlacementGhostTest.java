package dev.anvilcraft.plasticraft.client.event;

import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.TextureAtlas;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlacementGhostTest {
    @Test
    void nestedItemsAndShieldGlintCanJoinEveryTransparencyPass() {
        for (var original : List.of(
            RenderTypes.entityCutoutCull(TextureAtlas.LOCATION_BLOCKS), RenderTypes.patternedShieldGlint(),
            RenderTypes.itemCutoutGlintSpecial(TextureAtlas.LOCATION_ITEMS), RenderTypes.entityTranslucent(TextureAtlas.LOCATION_BLOCKS)
        )) {
            var ghost = PlacementGhost.translucent(original);
            assertTrue(ghost.hasBlending());
            for (var stage : OitStage.values()) {
                var pipeline = ghost.state.pipelineProvider.apply(stage);
                assertNotNull(pipeline, () -> original + " 缺少 " + stage + " 管线");
                var depth = pipeline.getDepthStencilState();
                assertNotNull(depth);
                assertFalse(depth.writeDepth(), "预览不得遮挡其他半透明物体");
            }
        }
    }
}
