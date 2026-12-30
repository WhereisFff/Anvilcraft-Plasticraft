package dev.anvilcraft.plasticraft.block;

import dev.anvilcraft.plasticraft.init.block.PlasticraftBlocks;
import dev.anvilcraft.plasticraft.init.item.PlasticraftItems;
import dev.anvilcraft.plasticraft.item.HighViscosityResinBucketItem;
import dev.dubhe.anvilcraft.block.Layered4LevelCauldronBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.cauldron.CauldronInteraction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** 原版炼药锅中的液态高粘性树脂内容物。 */
public class HighViscosityResinCauldronBlock extends Layered4LevelCauldronBlock {
    private static final CauldronInteraction.InteractionMap INTERACTIONS = CauldronInteraction.newInteractionMap(
        "anvilcraftplasticraft_high_viscosity_resin"
    );

    public HighViscosityResinCauldronBlock(Properties properties) {
        super(properties, INTERACTIONS);
    }

    public static void registerInteractions() {
        INTERACTIONS.map().put(
            Items.BUCKET,
            (state, level, pos, player, hand, stack) -> CauldronInteraction.fillBucket(
                state,
                level,
                pos,
                player,
                hand,
                stack,
                PlasticraftItems.LIQUID_HIGH_VISCOSITY_RESIN_BUCKET.asStack(),
                PlasticraftBlocks.LIQUID_HIGH_VISCOSITY_RESIN_CAULDRON.get()::isFull,
                SoundEvents.BUCKET_FILL
            )
        );
        CauldronInteraction.EMPTY.map().put(
            PlasticraftItems.LIQUID_HIGH_VISCOSITY_RESIN_BUCKET.get(),
            (state, level, pos, player, hand, stack) -> {
                if (HighViscosityResinBucketItem.amount(stack) != HighViscosityResinBucketItem.CAPACITY) {
                    return ItemInteractionResult.FAIL;
                }
                return CauldronInteraction.emptyBucket(
                    level,
                    pos,
                    player,
                    hand,
                    stack,
                    PlasticraftBlocks.LIQUID_HIGH_VISCOSITY_RESIN_CAULDRON.get().fullFilled(),
                    SoundEvents.BUCKET_EMPTY
                );
            }
        );
    }

    public boolean containsEntity(BlockState state, BlockPos pos, Entity entity) {
        return this.isEntityInsideContent(state, pos, entity);
    }

    @Override
    public void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (!this.isEntityInsideContent(state, pos, entity)) return;
        HighViscosityResinFluidBlock.stickEntity(state, entity);
    }
}
