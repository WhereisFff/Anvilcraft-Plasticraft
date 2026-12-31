package dev.anvilcraft.plasticraft.molding.machine;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import dev.anvilcraft.plasticraft.item.PlasticMeltColor;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.bake.MoldingVolumeMask;
import net.minecraft.world.item.DyeColor;
import net.neoforged.neoforge.fluids.FluidInstance;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** 按槽底到槽顶保存各色熔体。事务、加工快照和存档共享不可变的层序。 */
public final class MeltLayers {
    public static final int STAGING_CAPACITY = 16 * FluidInstance.BUCKET_VOLUME;
    public static final int COLORS = DyeColor.values().length;
    public static final int MAX_BANDS = MoldingVolumeMask.CELL_COUNT / 4;
    public static final MeltLayers EMPTY = new MeltLayers(List.of());
    public static final Codec<MeltLayers> CODEC = FluidStack.CODEC.listOf(0, COLORS).comapFlatMap(
        fluids -> decode(fluids, false, STAGING_CAPACITY), layers -> layers.fluids
    );
    // 锁定值在抽空后仍然生效，每种颜色都可以曾经单独占满整槽。
    public static final Codec<MeltLayers> LIMITS_CODEC = FluidStack.CODEC.listOf(0, COLORS).comapFlatMap(
        fluids -> decode(fluids, false, COLORS * STAGING_CAPACITY), layers -> layers.fluids
    );
    public static final Codec<MeltLayers> BATCH_CODEC = FluidStack.CODEC.listOf(0, MAX_BANDS).comapFlatMap(
        fluids -> decode(fluids, true, MAX_BANDS), layers -> layers.fluids
    );

    private final List<FluidStack> fluids;
    private final int amount;

    private MeltLayers(List<FluidStack> fluids) {
        this.fluids = List.copyOf(fluids);
        int total = 0;
        for (FluidStack fluid : fluids) {
            total += fluid.getAmount();
        }
        this.amount = total;
    }

    private static DataResult<MeltLayers> decode(List<FluidStack> fluids, boolean ordered, int capacity) {
        MeltLayers palette = EMPTY;
        long total = 0;
        for (FluidStack fluid : fluids) {
            total += fluid.getAmount();
            boolean repeated = palette.indexOf(PlasticMeltColor.get(fluid)) >= 0;
            if (total > capacity || !palette.accepts(fluid) || !ordered && (repeated || fluid.getAmount() > STAGING_CAPACITY)) {
                return DataResult.error(() -> "Invalid molding melt layers");
            }
            if (!repeated) {
                palette = palette.add(fluid, fluid.getAmount());
            }
        }
        return fluids.isEmpty() ? DataResult.success(EMPTY) : DataResult.success(new MeltLayers(fluids));
    }

    public int size() {
        return this.fluids.size();
    }

    public int amount() {
        return this.amount;
    }

    public boolean isEmpty() {
        return this.fluids.isEmpty();
    }

    public FluidStack get(int index) {
        return index < 0 || index >= this.size() ? FluidStack.EMPTY : this.fluids.get(index).copy();
    }

    public int amountAt(int index) {
        return index < 0 || index >= this.size() ? 0 : this.fluids.get(index).getAmount();
    }

    public DyeColor color(int index) {
        return PlasticMeltColor.get(this.fluids.get(index));
    }

    public int indexOf(DyeColor color) {
        for (int i = 0; i < this.size(); i++) {
            if (this.color(i) == color) {
                return i;
            }
        }
        return -1;
    }

    public int amount(DyeColor color) {
        int total = 0;
        for (int i = 0; i < this.size(); i++) {
            if (this.color(i) == color) {
                total += this.amountAt(i);
            }
        }
        return total;
    }

    public boolean accepts(FluidStack fluid) {
        if (!PlasticMaterial.isMelt(fluid) || !this.isEmpty() && this.fluids.getFirst().getFluid() != fluid.getFluid()) {
            return false;
        }
        int index = this.indexOf(PlasticMeltColor.get(fluid));
        return index < 0 || FluidStack.isSameFluidSameComponents(this.fluids.get(index), fluid);
    }

    /** 暂存槽每色只占一层，批次仅能合并连续泵入的同色熔体。 */
    public MeltLayers append(FluidStack fluid, int amount) {
        int last = this.size() - 1;
        return this.insert(fluid, amount, last >= 0 && this.color(last) == PlasticMeltColor.get(fluid) ? last : -1);
    }

    public MeltLayers add(FluidStack fluid, int amount) {
        return this.insert(fluid, amount, this.indexOf(PlasticMeltColor.get(fluid)));
    }

    private MeltLayers insert(FluidStack fluid, int amount, int index) {
        if (amount <= 0 || amount > Integer.MAX_VALUE - this.amount || !this.accepts(fluid)) {
            throw new IllegalArgumentException("Invalid melt addition");
        }
        List<FluidStack> next = new ArrayList<>(this.fluids);
        if (index < 0) {
            next.add(fluid.copyWithAmount(amount));
        } else {
            next.set(index, fluid.copyWithAmount(this.amountAt(index) + amount));
        }
        return new MeltLayers(next);
    }

    public MeltLayers remove(int index, int amount) {
        int remaining = this.amountAt(index) - amount;
        if (amount <= 0 || remaining < 0) {
            throw new IllegalArgumentException("Invalid melt withdrawal");
        }
        if (this.amount == amount) {
            return EMPTY;
        }
        List<FluidStack> next = new ArrayList<>(this.fluids);
        if (remaining == 0) {
            next.remove(index);
        } else {
            next.set(index, this.fluids.get(index).copyWithAmount(remaining));
        }
        return new MeltLayers(next);
    }

    public MeltLayers first(int amount) {
        if (amount >= this.amount) {
            return this;
        }
        List<FluidStack> selected = new ArrayList<>();
        for (FluidStack fluid : this.fluids) {
            if (amount <= 0) {
                break;
            }
            selected.add(amount >= fluid.getAmount() ? fluid : fluid.copyWithAmount(amount));
            amount -= fluid.getAmount();
        }
        return new MeltLayers(selected);
    }

    @Override
    public int hashCode() {
        int result = this.amount;
        for (FluidStack fluid : this.fluids) {
            result = 31 * result + FluidStack.hashFluidAndComponents(fluid);
            result = 31 * result + fluid.getAmount();
        }
        return result;
    }

    @Override
    public boolean equals(@Nullable Object value) {
        if (!(value instanceof MeltLayers other)) {
            return false;
        }
        if (this == other) {
            return true;
        }
        if (this.amount != other.amount || this.size() != other.size()) {
            return false;
        }
        for (int i = 0; i < this.size(); i++) {
            if (!FluidStack.matches(this.fluids.get(i), other.fluids.get(i))) {
                return false;
            }
        }
        return true;
    }

    public boolean matchesAt(int consumed, FluidStack fluid) {
        for (FluidStack layer : this.fluids) {
            if (consumed < layer.getAmount()) {
                return FluidStack.isSameFluidSameComponents(layer, fluid);
            }
            consumed -= layer.getAmount();
        }
        return false;
    }
}
