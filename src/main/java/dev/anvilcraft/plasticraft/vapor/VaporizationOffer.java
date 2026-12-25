package dev.anvilcraft.plasticraft.vapor;

import net.neoforged.neoforge.fluids.FluidStack;

import java.util.List;
import java.util.Objects;

/** 一次气化事务的顶层原料、气体及必须同时入锅的液体副产物。 */
public record VaporizationOffer(FluidStack input, VaporStack output, List<FluidStack> liquids) {
    public VaporizationOffer(FluidStack input, VaporStack output) {
        this(input, output, List.of());
    }

    public VaporizationOffer {
        Objects.requireNonNull(input, "input");
        Objects.requireNonNull(output, "output");
        if (input.isEmpty() || input.getAmount() <= 0) {
            throw new IllegalArgumentException("Vaporization input must not be empty");
        }
        if ((output.isEmpty() && liquids.isEmpty()) || liquids.stream().anyMatch(FluidStack::isEmpty)) {
            throw new IllegalArgumentException("Vaporization output must not be empty");
        }
        input = input.copy();
        liquids = liquids.isEmpty() ? List.of() : liquids.stream().map(FluidStack::copy).toList();
    }

    @Override
    public List<FluidStack> liquids() {
        return this.liquids.isEmpty() ? List.of() : this.liquids.stream().map(FluidStack::copy).toList();
    }

    @Override
    public FluidStack input() {
        return this.input.copy();
    }
}
