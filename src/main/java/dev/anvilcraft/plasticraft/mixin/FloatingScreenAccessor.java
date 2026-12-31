package dev.anvilcraft.plasticraft.mixin;

import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.concurrent.Executor;

/** 原版执行器只处理顶层界面的回调，浮窗打开期间改由所属窗口判断任务是否仍然有效。 */
@Mixin(Screen.class)
public interface FloatingScreenAccessor {
    @Accessor("screenExecutor")
    Executor plasticraft$executor();

    @Mutable
    @Accessor("screenExecutor")
    void plasticraft$executor(Executor executor);
}
