package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.anvilcraft.lib.v2.wheel.api.WheelMenuModel;
import dev.anvilcraft.lib.v2.wheel.client.gui.component.WheelWidget;
import dev.anvilcraft.lib.v2.wheel.client.gui.screen.WheelScreen;
import dev.anvilcraft.plasticraft.client.event.ButtonWheels;
import dev.anvilcraft.plasticraft.client.event.PlasticHammerInteractionHandler;
import dev.dubhe.anvilcraft.AnvilCraft;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

/** 塑料实体与按钮的方向轮盘沿用铁砧锤的尺寸设置。 */
@Mixin(value = WheelScreen.class, remap = false)
abstract class HammerWheelModelMixin {
    @Shadow
    @Final
    private WheelMenuModel model;

    // 砧库在新版中将控件构造从 rebuildWheelWidget 提取到 createWheelWidget。
    @WrapOperation(method = {"rebuildWheelWidget", "createWheelWidget"}, at = @At(value = "NEW",
        target = "(IIIIFFLjava/util/List;I)Ldev/anvilcraft/lib/v2/wheel/client/gui/component/WheelWidget;"))
    private WheelWidget plasticraft$scaleHammerWheel(
        int x, int y, int width, int height, float inner, float outer, List<WheelWidget.RawSection> sections,
        int deadZone, Operation<WheelWidget> original
    ) {
        if (PlasticHammerInteractionHandler.isHammerWheelModel(this.model) || ButtonWheels.isHammerWheelModel(this.model)) {
            float availableRadius = Math.min(width * 0.38f, height * 0.405f);
            float scale = Math.min(AnvilCraft.CLIENT_CONFIG.ui.anvilHammerWheelScale, availableRadius / 122);
            return new WheelWidget(x, y, width, height, 43 * scale, 122 * scale, scale, 0, sections, Math.round(15 * scale));
        }
        return original.call(x, y, width, height, inner, outer, sections, deadZone);
    }
}
