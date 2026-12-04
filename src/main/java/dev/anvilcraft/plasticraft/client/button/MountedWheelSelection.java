package dev.anvilcraft.plasticraft.client.button;

import dev.anvilcraft.lib.v2.wheel.api.WheelFocusSelection;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** 安装物以按钮顶面为局部上方，聚焦时将世界方向还原到模型坐标。 */
public record MountedWheelSelection(Direction facing, WheelFocusSelection states) implements WheelFocusSelection {
    @Override
    public int select(Direction direction, int currentIndex) {
        return this.states.select(BigRedButtonBlockEntityRenderer.localDirection(this.facing, direction), currentIndex);
    }

    @Override
    public int cycleVariant(int currentIndex, int step) {
        return this.states.cycleVariant(currentIndex, step);
    }

    @Override
    public @Nullable Component variantLabel(int currentIndex) {
        return this.states.variantLabel(currentIndex);
    }
}
