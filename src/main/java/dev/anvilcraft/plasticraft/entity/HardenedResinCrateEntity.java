package dev.anvilcraft.plasticraft.entity;

import dev.anvilcraft.plasticraft.init.block.PlasticraftBlocks;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** 树脂箱沿用塑料实体的碰撞、粘合和仓储，拾取与重载时保留固定材质。 */
public final class HardenedResinCrateEntity extends UniversalPlasticEntity {
    public HardenedResinCrateEntity(EntityType<? extends UniversalPlasticEntity> type, Level level) {
        super(type, level);
        this.setDisplayState(PlasticraftBlocks.HARDENED_RESIN_CRATE.get().defaultBlockState());
    }

    public HardenedResinCrateEntity(EntityType<? extends UniversalPlasticEntity> type, Level level, Vec3 position,
                                    BlockState state, ItemStack stack, PlasticEntityOrientation orientation) {
        super(type, level, position, state, stack, orientation);
    }

    @Override
    protected ItemStack createDefaultDropStack() {
        return PlasticraftBlocks.HARDENED_RESIN_CRATE.asStack();
    }

    @Override
    protected String materialKey() {
        return "hardened_resin";
    }
}
