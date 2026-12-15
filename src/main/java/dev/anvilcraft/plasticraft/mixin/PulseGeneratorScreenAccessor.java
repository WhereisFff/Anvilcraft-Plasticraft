package dev.anvilcraft.plasticraft.mixin;

import dev.dubhe.anvilcraft.client.gui.screen.PulseGeneratorScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 本体脉冲发生器在关窗前只把按钮和滚轮改动保存在界面中，支架需要按格提交这些值。 */
@Mixin(PulseGeneratorScreen.class)
public interface PulseGeneratorScreenAccessor {
    @Accessor("pendingStartMode")
    byte plasticraft$startMode();

    @Accessor("pendingOutputInvert")
    boolean plasticraft$outputInvert();

    @Accessor("pendingWaitingTime")
    int plasticraft$waitingTime();

    @Accessor("pendingSignalDuration")
    int plasticraft$signalDuration();
}
