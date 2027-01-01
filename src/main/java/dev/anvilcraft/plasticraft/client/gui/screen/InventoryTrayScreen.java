package dev.anvilcraft.plasticraft.client.gui.screen;

import dev.anvilcraft.plasticraft.client.gui.floating.FloatingScreens;
import dev.anvilcraft.plasticraft.entity.PlasticEntityOrientation;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import dev.anvilcraft.plasticraft.network.InventoryTrayEdit;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.ItemStack;

/** 支架预览持有本次编辑会话，单独关掉元件窗口后仍可再次打开。 */
final class InventoryTrayScreen extends InventoryModelScreen {
    private final long source;

    static boolean open(Screen parent, FloatingScreens.Anchor anchor, long source, ItemStack stack, MoldedPlasticData data) {
        var targets = data.contents().trayComponents().stream().filter(entry -> InventoryTrayEdit.supports(entry.component())).toList();
        if (targets.isEmpty()) {
            return false;
        }
        var preview = new InventoryTrayScreen(source, stack, data);
        if (!FloatingScreens.open(parent, preview, WIDTH, HEIGHT, anchor)) {
            return false;
        }
        preview.setPanels(targets.stream().map(entry -> TrayEditor.create(source, entry,
            preview.project(preview.componentBounds(data, entry).getCenter()))).toList(), 150);
        return true;
    }

    private InventoryTrayScreen(long source, ItemStack stack, MoldedPlasticData data) {
        super(stack, data, PlasticEntityOrientation.DEFAULT);
        this.source = source;
    }

    @Override
    public void removed() {
        InventoryWindows.release(this.source);
    }
}
