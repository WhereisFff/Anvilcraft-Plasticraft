package dev.anvilcraft.plasticraft.client.button;

import dev.dubhe.anvilcraft.block.entity.BigRedButtonBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jspecify.annotations.Nullable;

/** 为铁砧锤轮盘当前绘制的按钮图标提供预览方块实体。 */
public final class ButtonWheelIconPreview {
    private static @Nullable BigRedButtonBlockEntity current;

    private ButtonWheelIconPreview() {
    }

    public static void with(BigRedButtonBlockEntity preview, Runnable render) {
        var previous = current;
        current = preview;
        try {
            render.run();
        } finally {
            current = previous;
        }
    }

    public static @Nullable BlockEntity resolve(BlockPos pos, @Nullable BlockEntity original) {
        var preview = current;
        return preview != null && pos.equals(preview.getBlockPos()) ? preview : original;
    }
}
