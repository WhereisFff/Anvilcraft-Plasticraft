package dev.anvilcraft.plasticraft.molding.machine;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MoldingResourceFilterTest {
    @Test
    void selectableFiltersRoundTripThroughMenuActions() {
        var choices = Arrays.stream(MoldingResourceFilter.values())
            .filter(filter -> filter.selectable(MoldingFormingMode.CASTING)).toList();
        assertEquals(List.of(MoldingResourceFilter.NONE, MoldingResourceFilter.CAPACITOR, MoldingResourceFilter.SUPER_CAPACITOR,
            MoldingResourceFilter.PLASTIC_MELT, MoldingResourceFilter.MULTIPHASE_TRANSCENDIUM,
            MoldingResourceFilter.SPACETIME_SUPERCOMPUTER), choices);
        for (var filter : MoldingResourceFilter.values()) {
            assertEquals(choices.contains(filter), filter.selectable(MoldingFormingMode.IMPRINTING));
            assertEquals(choices.contains(filter) || filter == MoldingResourceFilter.SPACE_OVERCOMPRESSOR,
                filter.selectable(MoldingFormingMode.PRINTING));
            assertEquals(filter, MoldingResourceFilter.fromProtocolId(filter.protocolId()));
        }
    }
}
