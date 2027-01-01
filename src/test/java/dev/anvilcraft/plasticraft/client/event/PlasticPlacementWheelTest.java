package dev.anvilcraft.plasticraft.client.event;

import dev.anvilcraft.lib.v2.wheel.api.WheelActionContext;
import dev.anvilcraft.lib.v2.wheel.api.WheelEntry;
import dev.anvilcraft.lib.v2.wheel.api.WheelOpenMode;
import dev.anvilcraft.lib.v2.wheel.client.gui.component.WheelWidget;
import dev.anvilcraft.plasticraft.entity.PlasticEntityOrientation;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class PlasticPlacementWheelTest {
    @Test
    void hammerFocusSelectsTheMatchingActionOnEveryFace() {
        var choices = new ArrayList<PlasticEntityOrientation>();
        var focus = new PlasticOrientationWheel.Focus(2);
        var menu = PlasticOrientationWheel.menu(orientation -> null, choices::add).focusSelection(focus).build();
        var faces = EnumSet.noneOf(Direction.class);
        for (int page = 0; page < menu.pageCount(); page++) {
            Direction face = PlasticOrientationWheel.ORIENTATIONS.get(page * menu.slotsPerPage()).attachmentFace();
            faces.add(face);
            int index = focus.select(face, -1);
            assertEquals(new PlasticEntityOrientation(face, 2), PlasticOrientationWheel.ORIENTATIONS.get(index));
            for (int step = 0; step < 4; step++) {
                int slot = index % menu.slotsPerPage();
                var entry = menu.page(page).slot(slot);
                Objects.requireNonNull(entry.action()).trigger(new WheelActionContext(page, slot, entry.id(), WheelOpenMode.HOLD));
                var selected = choices.getLast();
                assertEquals(new PlasticEntityOrientation(face, step + 2), selected);
                assertEquals(PlasticOrientationWheel.ORIENTATIONS.get(index), selected);
                assertEquals(new PlasticEntityOrientation(face.getOpposite(), selected.quarterTurn()),
                    PlasticOrientationWheel.ORIENTATIONS.get(focus.select(face.getOpposite(), index)));
                int next = focus.cycleVariant(index, 1);
                assertEquals(index, focus.cycleVariant(next, -1));
                index = next;
            }
            assertEquals(focus.select(face, -1), index);
        }
        assertEquals(EnumSet.allOf(Direction.class), faces);
        assertEquals(choices.size(), menu.rootEntries().size());
    }

    @Test
    void onlyTheFirstPageOffersUnlockAtTheTop() {
        var choices = new ArrayList<String>();
        var original = PlasticOrientationWheel.menu(orientation -> null,
            orientation -> choices.add(orientation.attachmentFace().getName() + "_" + orientation.quarterTurn())).build();
        var reset = WheelEntry.action("unlock", Component.literal("解除固定"), context -> choices.add("unlock"));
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
