package dev.anvilcraft.plasticraft.client.event;

import dev.anvilcraft.lib.v2.wheel.api.WheelMenuModel;
import dev.anvilcraft.lib.v2.wheel.api.WheelOpenMode;
import dev.anvilcraft.lib.v2.wheel.client.gui.component.WheelWidget;
import dev.anvilcraft.lib.v2.wheel.client.gui.screen.WheelScreen;
import dev.dubhe.anvilcraft.AnvilCraft;

import java.util.List;

/** 锤轮盘沿用本体的尺寸设置，世界预览由塑料实体和按钮各自绘制。 */
final class PlasticHammerScreen extends WheelScreen {
    private final int initialIndex;

    PlasticHammerScreen(WheelMenuModel model, int initialIndex) {
        super(model, WheelOpenMode.HOLD);
        this.initialIndex = initialIndex;
    }

    @Override
    protected int initialEntryIndex() {
        return this.initialIndex;
    }

    @Override
    protected WheelWidget createWheelWidget(List<WheelWidget.RawSection> sections) {
        float radius = Math.min(this.width * 0.38f, this.height * 0.405f);
        float scale = Math.min(AnvilCraft.CLIENT_CONFIG.ui.anvilHammerWheelScale, radius / 122);
        return new WheelWidget(0, 0, this.width, this.height, 43 * scale, 122 * scale, scale, sections, Math.round(15 * scale));
    }
}
