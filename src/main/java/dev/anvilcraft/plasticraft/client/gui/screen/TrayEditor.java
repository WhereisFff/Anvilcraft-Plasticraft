package dev.anvilcraft.plasticraft.client.gui.screen;

import dev.anvilcraft.plasticraft.client.gui.floating.FloatingScreens;
import dev.anvilcraft.plasticraft.entity.redstone.MoldedTrayComponentSupport;
import dev.anvilcraft.plasticraft.init.PlasticraftMenuTypes;
import dev.anvilcraft.plasticraft.mixin.PulseGeneratorScreenAccessor;
import dev.anvilcraft.plasticraft.molding.product.MoldedTrayComponentPlacement;
import dev.anvilcraft.plasticraft.network.InventoryTrayEdit;
import dev.dubhe.anvilcraft.block.entity.AdvancedComparatorBlockEntity;
import dev.dubhe.anvilcraft.block.entity.ItemDetectorBlockEntity;
import dev.dubhe.anvilcraft.block.entity.PulseGeneratorBlockEntity;
import dev.dubhe.anvilcraft.client.gui.screen.AdvancedComparatorScreen;
import dev.dubhe.anvilcraft.client.gui.screen.PulseGeneratorScreen;
import dev.dubhe.anvilcraft.inventory.AdvancedComparatorMenu;
import dev.dubhe.anvilcraft.inventory.PulseGeneratorMenu;
import dev.dubhe.anvilcraft.network.AdvancedComparatorUpdatePacket;
import dev.dubhe.anvilcraft.network.PulseGeneratorUpdatePacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Objects;

/** 每格保留独立的编辑状态，复用本体控件而不向当前容器发送本体菜单操作。 */
record TrayEditor(long source, int cell, boolean single) {
    static FloatingScreens.Panel create(long source, MoldedTrayComponentPlacement placement, boolean single, ScreenRectangle area) {
        var player = Objects.requireNonNull(Minecraft.getInstance().player);
        var inventory = player.getInventory();
        var editor = new TrayEditor(source, placement.cell().index(), single);
        var component = placement.component();
        Component title = component.state().getBlock().getName();
        var entity = MoldedTrayComponentSupport.inventoryComponent(component, player.level());
        if (entity instanceof ItemDetectorBlockEntity detector) {
            var screen = new TrayDetectorScreen(editor, detector, title);
            return new FloatingScreens.Panel(screen, 176, 77, area, editor.cell);
        }
        AbstractContainerScreen<?> screen;
        if (entity instanceof PulseGeneratorBlockEntity pulse) {
            screen = new Pulse(editor, pulse, inventory, title);
        } else if (entity instanceof AdvancedComparatorBlockEntity comparator) {
            screen = new Comparator(editor, comparator, inventory, title);
        } else {
            throw new IllegalArgumentException("Missing tray editor for " + component.state());
        }
        return new FloatingScreens.Panel(screen, screen.getXSize(), screen.getYSize(), area, editor.cell);
    }

    void send(InventoryTrayEdit.Change change) {
        if (Minecraft.getInstance().getConnection() != null) {
            PacketDistributor.sendToServer(new InventoryTrayEdit(this.source, this.cell, change));
        }
    }

    void removed() {
        if (this.single) {
            InventoryWindows.release(this.source);
        }
    }

    private static final class Pulse extends PulseGeneratorScreen {
        private final TrayEditor editor;
        private PulseGeneratorUpdatePacket last;

        private Pulse(TrayEditor editor, PulseGeneratorBlockEntity pulse, Inventory inventory, Component title) {
            super(new PulseGeneratorMenu(PlasticraftMenuTypes.TRAY_PULSE_GENERATOR.get(), -1, inventory, pulse), inventory, title);
            this.editor = editor;
            this.last = this.values();
        }

        private PulseGeneratorUpdatePacket values() {
            var screen = (PulseGeneratorScreenAccessor) (Object) this;
            return new PulseGeneratorUpdatePacket(screen.plasticraft$startMode(), screen.plasticraft$outputInvert(),
                screen.plasticraft$waitingTime(), screen.plasticraft$signalDuration());
        }

        @Override
        protected void containerTick() {
            var settings = this.values();
            if (!settings.equals(this.last)) {
                this.editor.send(new InventoryTrayEdit.Pulse(settings));
                this.last = settings;
            }
        }

        @Override
        public void onClose() {
            FloatingScreens.close(this);
        }

        @Override
        public void removed() {
            this.containerTick();
            this.editor.removed();
            super.removed();
        }
    }

    private static final class Comparator extends AdvancedComparatorScreen {
        private final TrayEditor editor;
        private AdvancedComparatorUpdatePacket last;
        private double dragX;
        private double dragY;
        private int dragButton = -1;

        private Comparator(TrayEditor editor, AdvancedComparatorBlockEntity comparator, Inventory inventory, Component title) {
            super(new AdvancedComparatorMenu(PlasticraftMenuTypes.TRAY_ADVANCED_COMPARATOR.get(), -1, inventory, comparator),
                inventory, title);
            this.editor = editor;
            this.last = this.values();
        }

        private AdvancedComparatorUpdatePacket values() {
            return new AdvancedComparatorUpdatePacket(this.menu.getCompareMode().index(), this.menu.isOutputInvert(),
                this.menu.isRedstoneControl(), this.menu.getHighLimit(), this.menu.getLowLimit(),
                this.menu.getHighOutput(), this.menu.getLowOutput());
        }

        @Override
        public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
            this.dragX = x;
            this.dragY = y;
            this.dragButton = button;
            return super.mouseDragged(x, y, button, dx, dy);
        }

        @Override
        public boolean mouseReleased(double x, double y, int button) {
            this.dragButton = -1;
            return super.mouseReleased(x, y, button);
        }

        @Override
        protected void containerTick() {
            var settings = this.values();
            if (!settings.equals(this.last)) {
                this.editor.send(new InventoryTrayEdit.Comparator(settings));
                this.last = settings;
            }
        }

        @Override
        public void onClose() {
            FloatingScreens.close(this);
        }

        @Override
        public void removed() {
            // 水平阈值在释放时才写入菜单，按住滑块关窗也必须保存最后的位置。
            if (this.dragButton >= 0) {
                this.mouseReleased(this.dragX, this.dragY, this.dragButton);
            }
            this.containerTick();
            this.editor.removed();
            super.removed();
        }
    }
}
