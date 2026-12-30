package dev.anvilcraft.plasticraft.fluid;

import dev.anvilcraft.plasticraft.init.block.PlasticraftFluids;
import dev.anvilcraft.plasticraft.item.HighViscosityResinBucketItem;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.transfer.ItemAccessResourceHandler;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;

/** 桶只能一次转出全部余量，空桶交换随流体事务提交或回滚。 */
public final class ResinBucketWrapper extends ItemAccessResourceHandler<FluidResource> {
    public ResinBucketWrapper(ItemAccess access) {
        super(access, 1);
    }

    @Override
    protected FluidResource getResourceFrom(ItemResource container, int index) {
        return this.getAmountFrom(container, index) == 0 ? FluidResource.EMPTY
            : FluidResource.of(PlasticraftFluids.LIQUID_HIGH_VISCOSITY_RESIN.get());
    }

    @Override
    protected int getAmountFrom(ItemResource container, int index) {
        return HighViscosityResinBucketItem.amount(container.toStack());
    }

    @Override
    protected int getCapacity(int index, FluidResource resource) {
        return HighViscosityResinBucketItem.CAPACITY;
    }

    @Override
    protected ItemResource update(ItemResource container, int index, FluidResource resource, int amount) {
        return amount == 0 ? ItemResource.of(Items.BUCKET) : ItemResource.EMPTY;
    }
}
