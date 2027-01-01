package dev.anvilcraft.plasticraft.item;

import dev.anvilcraft.plasticraft.entity.HardenedResinCrateEntity;
import dev.anvilcraft.plasticraft.entity.PlasticEntityOrientation;
import dev.anvilcraft.plasticraft.entity.UniversalPlasticEntity;
import dev.anvilcraft.plasticraft.init.entity.PlasticraftEntities;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** 空箱可堆叠，首次打开浮窗或存入物品时才分配独立仓储。 */
public final class HardenedResinCrateItem extends UniversalPlasticBlockItem {
    public HardenedResinCrateItem(Block block, Properties properties) {
        super(block, properties, PlasticraftEntities.HARDENED_RESIN_CRATE, block::defaultBlockState);
    }

    @Override
    protected String materialKey() {
        return "hardened_resin";
    }

    @Override
    protected UniversalPlasticEntity createEntity(EntityType<? extends UniversalPlasticEntity> type, Level level, Vec3 position,
                                                  BlockState state, ItemStack stack, PlasticEntityOrientation orientation) {
        return new HardenedResinCrateEntity(type, level, position, state, stack, orientation);
    }
}
