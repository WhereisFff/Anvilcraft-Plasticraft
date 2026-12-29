package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.anvilcraft.plasticraft.client.gui.floating.FloatingScreens;
import dev.anvilcraft.plasticraft.client.gui.screen.HardenedResinAnvilScreen;
import dev.anvilcraft.plasticraft.client.gui.screen.PlasticCrateScreen;
import dev.anvilcraft.plasticraft.client.gui.screen.PlasticMoldingChamberScreen;
import dev.anvilcraft.plasticraft.init.PlasticraftMenuTypes;
import dev.dubhe.anvilcraft.client.gui.screen.AdvancedComparatorScreen;
import dev.dubhe.anvilcraft.client.gui.screen.ItemDetectorScreen;
import dev.dubhe.anvilcraft.client.gui.screen.PulseGeneratorScreen;
import net.minecraft.client.gui.screens.Screen;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "dev.ftb.mods.ftblibrary.api.client.FTBLibraryClientApi", remap = false)
abstract class FtbSidebarMixin {
    @ModifyReturnValue(method = "isSidebarScreenBlacklisted", at = @At("RETURN"), require = 0)
    private boolean plasticraft$hideSidebar(boolean blacklisted, @Nullable Screen screen) {
        if (blacklisted || screen instanceof PlasticMoldingChamberScreen || screen instanceof PlasticCrateScreen
            || screen instanceof HardenedResinAnvilScreen
            || screen != null && (FloatingScreens.isHost(screen) || FloatingScreens.contains(screen))) {
            return true;
        }
        // 托盘元件与独立方块共用界面，按菜单类型区分才能保留独立方块的侧栏。
        if (screen instanceof AdvancedComparatorScreen comparator) {
            return comparator.getMenu().getType() == PlasticraftMenuTypes.TRAY_ADVANCED_COMPARATOR.get();
        }
        if (screen instanceof ItemDetectorScreen detector) {
            return detector.getMenu().getType() == PlasticraftMenuTypes.TRAY_ITEM_DETECTOR.get();
        }
        return screen instanceof PulseGeneratorScreen pulse && pulse.getMenu().getType() == PlasticraftMenuTypes.TRAY_PULSE_GENERATOR.get();
    }
}
