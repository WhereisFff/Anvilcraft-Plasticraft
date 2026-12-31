package dev.anvilcraft.plasticraft.button;

import dev.dubhe.anvilcraft.block.entity.BigRedButtonBlockEntity;
import net.minecraft.world.entity.player.Player;

/** 按钮实体记录的展示用电网状态和当前长按者。 */
public interface ButtonDisplayPower {
    static ButtonDisplayPower get(BigRedButtonBlockEntity button) {
        return (ButtonDisplayPower) button;
    }

    static void tick(BigRedButtonBlockEntity button) {
        get(button).tickPower();
    }

    void tickPower();

    void refreshPower();

    boolean isDisplayPowered();

    boolean isHeldBy(Player player);

    void releaseHolders();
}
