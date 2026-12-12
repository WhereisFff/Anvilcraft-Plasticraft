package dev.anvilcraft.plasticraft.molding.product;

import dev.anvilcraft.plasticraft.molding.product.storage.MoldedPlasticStorageHandle;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductTypes;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * 无菜单储罐与塑料炼药锅使用的有序共享容量多流体能力。
 *
 * <p>列表索引 0 是最底层、末尾是最顶层：{@link #fill} 追加新层、{@link #drain} 自顶向下消耗，
 * 与 AnvilCraft 大型炼药锅的分层顺序一致。储罐不限层数，炼药锅按
 * {@link PlasticCauldronLayout} 限制层数与单层容量。
 */
public final class MoldedPlasticFluidHandler implements IFluidHandlerItem {
    private final MoldedPlasticStorageHandle handle;
    private final Supplier<ItemStack> container;
    private final IFluidHandler bottomAccess = new LayeredAccess(true, 0);
    private final IFluidHandler topAccess = new LayeredAccess(false, Integer.MAX_VALUE);

    public MoldedPlasticFluidHandler(ItemStack stack) {
        this.handle = new MoldedPlasticStorageHandle(stack);
        this.container = () -> stack;
    }

    public MoldedPlasticFluidHandler(
        Supplier<Optional<MoldedPlasticData>> data,
        Consumer<MoldedPlasticData> update
    ) {
        this(data, update, () -> ItemStack.EMPTY);
    }

    public MoldedPlasticFluidHandler(
        Supplier<Optional<MoldedPlasticData>> data,
        Consumer<MoldedPlasticData> update,
        Supplier<ItemStack> container
    ) {
        this(new MoldedPlasticStorageHandle(data, update), container);
    }

    public MoldedPlasticFluidHandler(MoldedPlasticStorageHandle handle, Supplier<ItemStack> container) {
        this.handle = handle;
        this.container = container;
    }

    @Override
    public ItemStack getContainer() {
        return this.container.get();
    }

    @Override
    public int getTanks() {
        return this.handle.data()
            .filter(value -> MoldingProductTypes.holdsFluids(value.finalType()))
            .map(value -> {
                PlasticCauldronLayout layout = PlasticCauldronLayout.of(value.finalType());
                if (layout != null) {
                    return layout.fluidLayers();
                }
                List<FluidStack> fluids = this.handle.fluids();
                boolean hasRoom = fluids.size() < MoldedPlasticContents.MAX_STORED_FLUIDS
                    && fluids.stream().mapToLong(FluidStack::getAmount).sum() < value.capacity() * 1000L;
                return Math.max(1, fluids.size() + (hasRoom ? 1 : 0));
            })
            .orElse(0);
    }

    /** 原始层序的最底层流体，对齐本体大型炼药锅的 index 0 语义。 */
    public FluidStack getBottomFluid() {
        List<FluidStack> fluids = this.handle.fluids();
        return fluids.isEmpty() ? FluidStack.EMPTY : fluids.getFirst();
    }

    /** 只作用于最底层的句柄，对齐大型炼药锅 {@code bottomAccess()} 的扣量方向。 */
    public IFluidHandler bottomAccess() {
        return this.bottomAccess;
    }

    public IFluidHandler topAccess() {
        return this.topAccess;
    }

    public IFluidHandler sideAccess(int accessibleAmount) {
        return new LayeredAccess(false, Math.max(1, accessibleAmount));
    }

    public List<FluidStack> copyFluids() {
        return this.handle.fluids();
    }

    public void setFluids(List<FluidStack> fluids) {
        this.handle.data().ifPresent(data -> {
            List<FluidStack> compact = fluids.stream().filter(fluid -> !fluid.isEmpty()).toList();
            // 提交前走制品本身的容量校验，不能让模拟器截断超量流体后静默丢弃。
            data.withContents(new MoldedPlasticContents(List.of(), compact, data.contents().trayComponents()));
            this.handle.setFluids(compact);
        });
    }

    @Override
    public FluidStack getFluidInTank(int tank) {
        List<FluidStack> fluids = this.handle.fluids();
        return tank >= 0 && tank < fluids.size() ? fluids.get(tank) : FluidStack.EMPTY;
    }

    @Override
    public int getTankCapacity(int tank) {
        return tank >= 0 && tank < this.getTanks()
            ? this.handle.data()
                .filter(value -> MoldingProductTypes.holdsFluids(value.finalType()))
                .map(MoldedPlasticFluidHandler::layerCapacity)
                .orElse(0)
            : 0;
    }

    @Override
    public boolean isFluidValid(int tank, FluidStack stack) {
        int tanks = this.getTanks();
        if (stack == null || stack.isEmpty() || tank < 0 || tank >= tanks) {
            return false;
        }
        var fluids = this.handle.fluids();
        return fluids.size() < tanks || fluids.stream().anyMatch(stored -> FluidStack.isSameFluidSameComponents(stored, stack));
    }

    public void discardFluids() {
        this.handle.setFluids(List.of());
    }

    @Override
    public int fill(FluidStack resource, FluidAction action) {
        return this.fillInternal(resource, action, false);
    }

    /**
     * 按容器形态分别实现储罐和炼药锅的填充语义。炼药锅的普通入口从顶部追加，
     * {@code bottomAccess()} 则把新层放到底部；储罐继续使用整个容器的总容量。
     */
    private int fillInternal(FluidStack resource, FluidAction action, boolean atBottom) {
        if (resource == null || resource.isEmpty()) return 0;
        Optional<MoldedPlasticData> current = this.handle.data();
        if (current.isEmpty() || !MoldingProductTypes.holdsFluids(current.orElseThrow().finalType())) return 0;
        MoldedPlasticData value = current.orElseThrow();
        PlasticCauldronLayout layout = PlasticCauldronLayout.of(value.finalType());
        List<FluidStack> fluids = new ArrayList<>(this.handle.fluids());
        int match = -1;
        for (int index = 0; index < fluids.size(); index++) {
            if (FluidStack.isSameFluidSameComponents(fluids.get(index), resource)) {
                match = index;
                break;
            }
        }
        int accepted;
        if (layout == null) {
            if (match < 0 && fluids.size() >= MoldedPlasticContents.MAX_STORED_FLUIDS) {
                return 0;
            }
            // 储罐保持原有的共享总容量；每种流体可以占一个有序层。
            int totalCapacity = Math.multiplyExact(value.capacity(), 1000);
            long total = fluids.stream().mapToLong(FluidStack::getAmount).sum();
            accepted = (int) Math.min((long) resource.getAmount(), (long) totalCapacity - total);
        } else {
            // 炼药锅每层独立限额，空层数量达到布局上限后拒绝新流体。
            if (match < 0 && fluids.size() >= layout.fluidLayers()) return 0;
            int stored = match < 0 ? 0 : fluids.get(match).getAmount();
            accepted = Math.min(resource.getAmount(), layerCapacity(value) - stored);
        }
        if (accepted <= 0) return 0;
        if (action.execute()) {
            FluidStack filled = match < 0
                ? resource.copyWithAmount(accepted)
                : fluids.get(match).copyWithAmount(fluids.get(match).getAmount() + accepted);
            if (match >= 0) fluids.remove(match);
            if (atBottom) {
                fluids.addFirst(filled);
            } else if (match >= 0) {
                fluids.add(match, filled);
            } else {
                fluids.add(filled);
            }
            this.handle.setFluids(fluids);
        }
        return accepted;
    }

    @Override
    public FluidStack drain(FluidStack resource, FluidAction action) {
        return this.topAccess.drain(resource, action);
    }

    @Override
    public FluidStack drain(int amount, FluidAction action) {
        return this.topAccess.drain(amount, action);
    }

    private FluidStack drainLayer(List<FluidStack> fluids, int index, int amount, FluidAction action) {
        FluidStack stored = fluids.get(index);
        int count = Math.min(amount, stored.getAmount());
        if (action.execute()) {
            List<FluidStack> remaining = new ArrayList<>(fluids);
            if (count == stored.getAmount()) {
                remaining.remove(index);
            } else {
                remaining.set(index, stored.copyWithAmount(stored.getAmount() - count));
            }
            this.handle.setFluids(remaining);
        }
        return stored.copyWithAmount(count);
    }

    private static int layerCapacity(MoldedPlasticData data) {
        PlasticCauldronLayout layout = PlasticCauldronLayout.of(data.finalType());
        return layout == null
            ? Math.multiplyExact(data.capacity(), 1000)
            : layout.fluidLayerCapacity(data.capacity());
    }

    /** 点击高度限定可见的最高层，底部接口反向遍历，所有视图直接读取同一份内容。 */
    private final class LayeredAccess implements IFluidHandler {
        private final boolean bottom;
        private final int height;

        private LayeredAccess(boolean bottom, int height) {
            this.bottom = bottom;
            this.height = height;
        }

        private int firstLayer(List<FluidStack> fluids) {
            if (this.bottom) {
                return 0;
            }
            if (this.height != Integer.MAX_VALUE) {
                long total = 0;
                for (int layer = 0; layer < fluids.size(); layer++) {
                    total += fluids.get(layer).getAmount();
                    if (total >= this.height) {
                        return layer;
                    }
                }
            }
            return fluids.size() - 1;
        }

        @Override
        public int getTanks() {
            return MoldedPlasticFluidHandler.this.getTanks();
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            var fluids = MoldedPlasticFluidHandler.this.handle.fluids();
            int index = this.bottom ? tank : this.firstLayer(fluids) - tank;
            return tank >= 0 && index >= 0 && index < fluids.size() ? fluids.get(index) : FluidStack.EMPTY;
        }

        @Override
        public int getTankCapacity(int tank) {
            return MoldedPlasticFluidHandler.this.getTankCapacity(tank);
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return MoldedPlasticFluidHandler.this.isFluidValid(tank, stack);
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return MoldedPlasticFluidHandler.this.fillInternal(resource, action, this.bottom);
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            if (resource.isEmpty()) {
                return FluidStack.EMPTY;
            }
            var fluids = MoldedPlasticFluidHandler.this.handle.fluids();
            for (int index = this.firstLayer(fluids); index >= 0 && index < fluids.size(); index += this.bottom ? 1 : -1) {
                if (FluidStack.isSameFluidSameComponents(fluids.get(index), resource)) {
                    return MoldedPlasticFluidHandler.this.drainLayer(fluids, index, resource.getAmount(), action);
                }
            }
            return FluidStack.EMPTY;
        }

        @Override
        public FluidStack drain(int amount, FluidAction action) {
            var fluids = MoldedPlasticFluidHandler.this.handle.fluids();
            if (amount <= 0 || fluids.isEmpty()) {
                return FluidStack.EMPTY;
            }
            return MoldedPlasticFluidHandler.this.drainLayer(fluids, this.firstLayer(fluids), amount, action);
        }
    }
}
