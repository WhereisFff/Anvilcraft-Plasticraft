package dev.anvilcraft.plasticraft.client.event;

import dev.anvilcraft.lib.v2.wheel.api.WheelActionContext;
import dev.anvilcraft.lib.v2.wheel.api.WheelEntry;
import dev.anvilcraft.lib.v2.wheel.api.WheelMenuBuilder;
import dev.anvilcraft.lib.v2.wheel.api.WheelOpenMode;
import dev.anvilcraft.lib.v2.wheel.client.gui.component.WheelWidget;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class PlasticPlacementWheelTest {
    @Test
    void onlyTheFirstPageOffersUnlockAtTheTop() {
        var rotations = WheelMenuBuilder.create().slotsPerPage(4);
        var choices = new ArrayList<String>();
        for (var face : Direction.values()) {
            for (int turn = 0; turn < 4; turn++) {
                String id = face.getName() + turn;
                rotations.action(id, Component.literal(id), context -> choices.add(id));
            }
        }
        var reset = WheelEntry.action("unlock", Component.literal("解除固定"), context -> choices.add("unlock"));
        var original = rotations.build();
        var menu = PlasticPlacementWheel.withUnlock(original, reset);
        var widget = new WheelWidget(0, 0, 320, 240, 30, 90, PlasticPlacementWheel.sections(menu, 0), menu.deadZone());
        widget.setPageLayers(menu.pageCount(), 0, page -> PlasticPlacementWheel.sections(menu, page));
        assertEquals(original.pageCount(), menu.pageCount());
        for (int page = 0; page < menu.pageCount(); page++) {
            int count = page == 0 ? 5 : 4;
            assertEquals(count, widget.getSectionSize());
            for (int slot = 0; slot < count; slot++) {
                double angle = Math.TAU * slot / count;
                widget.checkMousePos(160 - 70 * Math.sin(angle), 120 - 70 * Math.cos(angle));
                int selected = widget.getCurrentSectionIndex();
                var entry = menu.page(page).slot(selected);
                var expected = page == 0 && slot == 0 ? reset : original.page(page).slot(page == 0 ? slot - 1 : slot);
                Objects.requireNonNull(entry.action()).trigger(new WheelActionContext(page, selected, entry.id(), WheelOpenMode.HOLD));
                assertEquals(expected.id(), choices.getLast());
            }
            widget.turnPage(1);
        }
        widget.checkMousePos(160, 50);
        assertSame(reset, menu.page(0).slot(widget.getCurrentSectionIndex()));
    }
}
