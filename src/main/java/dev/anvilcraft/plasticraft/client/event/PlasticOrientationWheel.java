package dev.anvilcraft.plasticraft.client.event;

import com.google.common.base.Suppliers;
import dev.anvilcraft.lib.v2.wheel.api.WheelFocusSelection;
import dev.anvilcraft.lib.v2.wheel.api.WheelMenuBuilder;
import dev.anvilcraft.plasticraft.client.renderer.PlasticOrientationIcon;
import dev.anvilcraft.plasticraft.entity.AbstractPlasticEntity;
import dev.anvilcraft.plasticraft.entity.PlasticEntityOrientation;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.IntStream;

/** 放置和铁砧锤轮盘共用同一页序，页内按绕附着面旋转的角度排列。 */
@NullMarked
final class PlasticOrientationWheel {
    private static final List<Direction> FACES = List.of(
        Direction.UP, Direction.DOWN, Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST
    );
    private static final int TURNS = 4;
    static final List<PlasticEntityOrientation> ORIENTATIONS = FACES.stream()
        .flatMap(face -> IntStream.range(0, TURNS).mapToObj(turn -> new PlasticEntityOrientation(face, turn)))
        .toList();

    private PlasticOrientationWheel() {
    }

    static WheelMenuBuilder menu(
        Function<PlasticEntityOrientation, @Nullable AbstractPlasticEntity> preview,
        Consumer<PlasticEntityOrientation> select
    ) {
        var builder = WheelMenuBuilder.create().slotsPerPage(TURNS);
        for (var orientation : ORIENTATIONS) {
            String face = orientation.attachmentFace().getName();
            int turn = orientation.quarterTurn();
            var icon = Suppliers.memoize(() -> preview.apply(orientation));
            var label = Component.translatable("screen.anvilcraftplasticraft.placement_orientation",
                Component.translatable("screen.anvilcraftplasticraft.hammer_direction." + face), turn * 90);
            builder.action(face + "_" + turn, label,
                (graphics, pose, width, height) -> {
                    var entity = icon.get();
                    if (entity != null) {
                        PlasticOrientationIcon.renderWheel(graphics, Math.min(width, height), entity, orientation);
                    }
                },
                context -> select.accept(orientation));
        }
        return builder;
    }

    /** 聚焦时指针选择附着面，滚轮只调整该面内的角度。 */
    record Focus(int initialTurn) implements WheelFocusSelection {
        @Override
        public int select(Direction direction, int currentIndex) {
            int turn = currentIndex < 0 ? this.initialTurn : currentIndex % TURNS;
            return FACES.indexOf(direction) * TURNS + turn;
        }

        @Override
        public int cycleVariant(int currentIndex, int step) {
            int turn = currentIndex % TURNS;
            return currentIndex - turn + Math.floorMod(turn + step, TURNS);
        }

        @Override
        public Component variantLabel(int currentIndex) {
            return Component.translatable("screen.anvilcraftplasticraft.molding.numeric.rotation");
        }
    }
}
