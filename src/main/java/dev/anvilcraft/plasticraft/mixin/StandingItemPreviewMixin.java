package dev.anvilcraft.plasticraft.mixin;

import dev.anvilcraft.plasticraft.client.event.PlasticraftPlacementPreviewRenderer.Cell;
import dev.anvilcraft.plasticraft.client.event.PlasticraftPlacementPreviewRenderer.SurfacePlacement;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.StandingAndWallBlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;

/** 预览和实际放置均由物品选择立式或壁挂变体，同时保留悬挂告示牌的附着条件。 */
@Mixin(StandingAndWallBlockItem.class)
abstract class StandingItemPreviewMixin extends BlockItem implements SurfacePlacement {
    protected StandingItemPreviewMixin(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public @Nullable Cell plasticraft$previewOnSurface(UseOnContext use) {
        BlockPlaceContext clicked = new BlockPlaceContext(use);
        if (!clicked.canPlace() || !this.getBlock().isEnabled(use.getLevel().enabledFeatures())) {
            return null;
        }
        BlockPlaceContext placement = this.updatePlacementContext(clicked);
        if (placement == null) {
            return null;
        }
        BlockState state = this.getPlacementState(placement);
        return state == null ? null : new Cell(placement.getClickedPos(), state);
    }
}
