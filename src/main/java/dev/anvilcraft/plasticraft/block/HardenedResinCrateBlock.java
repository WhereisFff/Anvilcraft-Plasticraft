package dev.anvilcraft.plasticraft.block;

import dev.anvilcraft.plasticraft.entity.HardenedResinCrateEntity;
import dev.anvilcraft.plasticraft.entity.PlasticEntityOrientation;
import dev.anvilcraft.plasticraft.entity.UniversalPlasticEntity;
import dev.anvilcraft.plasticraft.init.entity.PlasticraftEntities;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** 树脂箱粘合到方块后仍使用原箱的仓储和固定外观。 */
public final class HardenedResinCrateBlock extends UniversalPlasticBlock {
    public HardenedResinCrateBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected boolean hasColorState() {
        return false;
    }

    @Override
    protected String materialKey() {
        return "hardened_resin";
    }

    @Override
    protected EntityType<? extends UniversalPlasticEntity> getPlasticEntityType() {
        return PlasticraftEntities.HARDENED_RESIN_CRATE.get();
    }

    @Override
    protected UniversalPlasticEntity createPlasticEntity(EntityType<? extends UniversalPlasticEntity> type, ServerLevel level,
                                                        Vec3 position, BlockState state, ItemStack stack,
                                                        PlasticEntityOrientation orientation) {
        return new HardenedResinCrateEntity(type, level, position, state, stack, orientation);
    }
}
